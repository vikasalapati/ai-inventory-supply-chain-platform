package com.platform.inventory.auth;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.auth.AuthDto.AuthTokenResponse;
import com.platform.inventory.auth.AuthDto.LoginRequest;
import com.platform.inventory.auth.AuthDto.UserSummary;
import com.platform.inventory.common.error.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles login, rotating refresh tokens (with reuse/theft detection), and logout.
 */
@Service
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String COOKIE_PATH = "/api/v1/auth";

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthProperties authProperties;
    private final AuditService auditService;
    private final LoginRateLimiter loginRateLimiter;

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthProperties authProperties,
            AuditService auditService,
            LoginRateLimiter loginRateLimiter) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authProperties = authProperties;
        this.auditService = auditService;
        this.loginRateLimiter = loginRateLimiter;
    }

    public record IssuedSession(AuthTokenResponse response, ResponseCookie refreshCookie) {
    }

    @Transactional
    public IssuedSession login(LoginRequest request, String clientIp) {
        loginRateLimiter.checkAllowed(clientIp);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailWithRoles(email).orElse(null);

        if (user == null || !user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginRateLimiter.recordFailure(clientIp);
            auditService.recordSecurityEvent(
                    user != null ? user.getId() : null,
                    email,
                    "LOGIN_FAILED",
                    "USER",
                    user != null ? user.getId() : null,
                    null,
                    Map.of("reason", "Invalid credentials or inactive account")
            );
            // Deliberately generic error message prevents account enumeration.
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "invalid-credentials",
                    "Authentication Failed",
                    "Invalid email or password."
            );
        }

        loginRateLimiter.clear(clientIp);
        IssuedSession session = issueTokens(user);
        auditService.recordAs(
                user.getId(),
                user.getEmail(),
                "LOGIN_SUCCEEDED",
                "USER",
                user.getId(),
                null,
                Map.of("roles", session.response().user().roles())
        );
        return session;
    }

    // noRollbackFor ensures token revocation (expired tokens & reuse-detection kill-switch)
    // actually commits to PostgreSQL even though we return 401 by throwing ApiException.
    @Transactional(noRollbackFor = ApiException.class)
    public IssuedSession refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw unauthorized("Missing refresh token.");
        }
        String hash = sha256Hex(rawRefreshToken);
        RefreshToken stored = refreshTokenRepository.findByTokenHashWithUser(hash)
                .orElseThrow(() -> unauthorized("Invalid refresh token."));

        Instant now = Instant.now();
        User user = stored.getUser();

        // Reuse detection: if an already-revoked token is replayed, revoke ALL active sessions
        // for this user immediately so a stolen token cannot persist.
        if (stored.isRevoked()) {
            refreshTokenRepository.revokeAllActiveForUser(user.getId(), now);
            auditService.recordSecurityEvent(
                    user.getId(),
                    user.getEmail(),
                    "REFRESH_TOKEN_REUSE_DETECTED",
                    "USER",
                    user.getId(),
                    null,
                    Map.of("action", "Revoked all active refresh tokens")
            );
            throw unauthorized("Refresh token has been revoked. Please sign in again.");
        }

        if (stored.isExpired(now) || !user.isActive()) {
            stored.revoke(now);
            throw unauthorized("Refresh token expired or account inactive.");
        }

        // Rotate: revoke current token and issue a fresh pair.
        stored.revoke(now);
        return issueTokens(user);
    }

    @Transactional
    public ResponseCookie logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String hash = sha256Hex(rawRefreshToken);
            refreshTokenRepository.findByTokenHashWithUser(hash).ifPresent(stored -> {
                Instant now = Instant.now();
                if (!stored.isRevoked()) {
                    stored.revoke(now);
                }
                auditService.recordAs(
                        stored.getUser().getId(),
                        stored.getUser().getEmail(),
                        "LOGOUT",
                        "USER",
                        stored.getUser().getId(),
                        null,
                        null
                );
            });
        }
        return clearRefreshCookie();
    }

    @Transactional(readOnly = true)
    public UserSummary getCurrentUser(AuthPrincipal principal) {
        User user = userRepository.findByIdWithRoles(principal.userId())
                .orElseThrow(() -> unauthorized("User account no longer exists."));
        return UserSummary.from(user);
    }

    public ResponseCookie clearRefreshCookie() {
        return ResponseCookie.from(authProperties.cookieName(), "")
                .httpOnly(true)
                .secure(authProperties.cookieSecure())
                .sameSite("Strict")
                .path(COOKIE_PATH)
                .maxAge(0)
                .build();
    }

    private IssuedSession issueTokens(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = generateOpaqueToken();
        Duration refreshTtl = Duration.ofDays(authProperties.refreshTokenTtlDays());
        Instant expiresAt = Instant.now().plus(refreshTtl);

        refreshTokenRepository.save(new RefreshToken(user, sha256Hex(rawRefreshToken), expiresAt));

        ResponseCookie cookie = ResponseCookie.from(authProperties.cookieName(), rawRefreshToken)
                .httpOnly(true)
                .secure(authProperties.cookieSecure())
                .sameSite("Strict")
                .path(COOKIE_PATH)
                .maxAge(refreshTtl)
                .build();

        AuthTokenResponse response = new AuthTokenResponse(
                accessToken,
                jwtService.getAccessTokenTtlSeconds(),
                UserSummary.from(user)
        );
        return new IssuedSession(response, cookie);
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private ApiException unauthorized(String detail) {
        return new ApiException(HttpStatus.UNAUTHORIZED, "unauthorized", "Unauthorized", detail);
    }
}
