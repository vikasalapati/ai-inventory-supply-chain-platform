package com.platform.inventory.auth;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.auth.AuthDto.AuthConfigResponse;
import com.platform.inventory.auth.AuthDto.AuthTokenResponse;
import com.platform.inventory.auth.AuthDto.ChangePasswordRequest;
import com.platform.inventory.auth.AuthDto.ForgotPasswordRequest;
import com.platform.inventory.auth.AuthDto.ForgotPasswordResponse;
import com.platform.inventory.auth.AuthDto.LoginRequest;
import com.platform.inventory.auth.AuthDto.RegisterRequest;
import com.platform.inventory.auth.AuthDto.RegisterResponse;
import com.platform.inventory.auth.AuthDto.ResetPasswordRequest;
import com.platform.inventory.auth.AuthDto.UserSummary;
import com.platform.inventory.common.error.ApiException;
import com.platform.inventory.common.error.ConflictException;
import java.net.URLEncoder;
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
import java.util.Set;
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
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordResetEmailService passwordResetEmailService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthProperties authProperties;
    private final AuditService auditService;
    private final LoginRateLimiter loginRateLimiter;

    public AuthService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordResetEmailService passwordResetEmailService,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthProperties authProperties,
            AuditService auditService,
            LoginRateLimiter loginRateLimiter) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordResetEmailService = passwordResetEmailService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authProperties = authProperties;
        this.auditService = auditService;
        this.loginRateLimiter = loginRateLimiter;
    }

    public AuthConfigResponse getPublicConfig() {
        return new AuthConfigResponse(
                authProperties.selfSignupEnabled(),
                passwordResetEmailService.isEmailDeliveryConfigured()
        );
    }

    public record RegisterOutcome(RegisterResponse response, ResponseCookie refreshCookie) {
    }

    @Transactional
    public RegisterOutcome register(RegisterRequest request, String clientIp) {
        if (!authProperties.selfSignupEnabled()) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "self-signup-disabled",
                    "Registration Disabled",
                    "Self-service sign up is disabled. Ask an administrator to create your account."
            );
        }
        loginRateLimiter.checkAllowed(clientIp);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException(
                    "email-already-exists",
                    "Email Already Registered",
                    "An account with this email already exists. Please sign in or reset your password."
            );
        }

        String requested = (request.requestedRole() == null || request.requestedRole().isBlank())
                ? "ANALYST"
                : request.requestedRole().trim().toUpperCase(Locale.ROOT);
        Set<String> allowedRoles = Set.of("ANALYST", "PROCUREMENT", "WAREHOUSE_MANAGER", "ADMIN");
        if (!allowedRoles.contains(requested)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-role",
                    "Invalid Role",
                    "Selected role is not recognized."
            );
        }

        Role analystRole = roleRepository.findByName("ANALYST")
                .orElseThrow(() -> new IllegalStateException("Missing seeded role: ANALYST"));
        User user = new User(
                email,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                Set.of(analystRole)
        );

        // Elevated roles NEVER auto-activate: require existing ADMIN approval first.
        if (!"ANALYST".equals(requested)) {
            user.setActive(false);
            user.setRequestedRole(requested);
            user.setApprovalStatus("PENDING");
            User saved = userRepository.save(user);
            auditService.recordAs(
                    saved.getId(),
                    saved.getEmail(),
                    "ROLE_APPROVAL_REQUESTED",
                    "USER",
                    saved.getId(),
                    null,
                    Map.of("requestedRole", requested, "approvalStatus", "PENDING")
            );
            return new RegisterOutcome(
                    new RegisterResponse(
                            true,
                            "Your request for the %s role has been submitted. An existing Admin must approve your account before you can sign in.".formatted(requested),
                            null,
                            0,
                            UserSummary.from(saved)
                    ),
                    null
            );
        }

        User saved = userRepository.save(user);
        IssuedSession session = issueTokens(saved);
        auditService.recordAs(
                saved.getId(),
                saved.getEmail(),
                "USER_REGISTERED",
                "USER",
                saved.getId(),
                null,
                Map.of("roles", session.response().user().roles())
        );
        return new RegisterOutcome(
                new RegisterResponse(
                        false,
                        "Account created successfully.",
                        session.response().accessToken(),
                        session.response().expiresInSeconds(),
                        session.response().user()
                ),
                session.refreshCookie()
        );
    }

    @Transactional
    public ForgotPasswordResponse requestPasswordChangeEmail(AuthPrincipal principal, String fallbackBaseUrl) {
        User user = userRepository.findByIdWithRoles(principal.userId())
                .orElseThrow(() -> unauthorized("User account no longer exists."));
        boolean emailConfigured = passwordResetEmailService.isEmailDeliveryConfigured();
        Instant now = Instant.now();
        passwordResetTokenRepository.invalidateAllActiveForUser(user.getId(), now);

        String rawToken = generateOpaqueToken();
        Instant expiresAt = now.plus(Duration.ofMinutes(
                Math.max(5, authProperties.passwordResetTtlMinutes())
        ));
        passwordResetTokenRepository.save(
                new PasswordResetToken(user, sha256Hex(rawToken), expiresAt)
        );

        String baseUrl = resolvePublicBaseUrl(fallbackBaseUrl);
        String resetLink = baseUrl + "/login?resetToken="
                + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
        passwordResetEmailService.sendResetLink(user.getEmail(), user.getFullName(), resetLink);

        auditService.recordAs(
                user.getId(),
                user.getEmail(),
                "PASSWORD_CHANGE_EMAIL_REQUESTED",
                "USER",
                user.getId(),
                null,
                Map.of("emailDeliveryConfigured", emailConfigured)
        );

        String message = emailConfigured
                ? "We sent a single-use password reset link to %s. It expires in %d minutes.".formatted(
                        user.getEmail(), Math.max(5, authProperties.passwordResetTtlMinutes()))
                : "A password change token was generated for %s, but email delivery (RESEND_API_KEY) is not configured on this server yet.".formatted(
                        user.getEmail());
        return new ForgotPasswordResponse(message, emailConfigured);
    }

    @Transactional
    public ForgotPasswordResponse requestPasswordReset(
            ForgotPasswordRequest request,
            String clientIp,
            String fallbackBaseUrl) {
        loginRateLimiter.checkAllowed(clientIp);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        boolean emailConfigured = passwordResetEmailService.isEmailDeliveryConfigured();

        userRepository.findByEmailWithRoles(email)
                .filter(User::isActive)
                .ifPresent(user -> {
                    Instant now = Instant.now();
                    // Invalidate any previous unused tokens so only the latest link works.
                    passwordResetTokenRepository.invalidateAllActiveForUser(user.getId(), now);

                    String rawToken = generateOpaqueToken();
                    Instant expiresAt = now.plus(Duration.ofMinutes(
                            Math.max(5, authProperties.passwordResetTtlMinutes())
                    ));
                    passwordResetTokenRepository.save(
                            new PasswordResetToken(user, sha256Hex(rawToken), expiresAt)
                    );

                    String baseUrl = resolvePublicBaseUrl(fallbackBaseUrl);
                    String resetLink = baseUrl + "/login?resetToken="
                            + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
                    passwordResetEmailService.sendResetLink(user.getEmail(), user.getFullName(), resetLink);

                    auditService.recordAs(
                            user.getId(),
                            user.getEmail(),
                            "PASSWORD_RESET_REQUESTED",
                            "USER",
                            user.getId(),
                            null,
                            Map.of("emailDeliveryConfigured", emailConfigured)
                    );
                });

        // Always return the same generic message to prevent email enumeration.
        String message = emailConfigured
                ? "If an active account exists for that email, a password reset link has been sent."
                : "If an active account exists for that email, a reset token was generated. Email delivery is not configured yet—ask an Admin to reset your password or add RESEND_API_KEY.";
        return new ForgotPasswordResponse(message, emailConfigured);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void resetPassword(ResetPasswordRequest request, String clientIp) {
        loginRateLimiter.checkAllowed(clientIp);
        String hash = sha256Hex(request.token().trim());
        PasswordResetToken stored = passwordResetTokenRepository.findByTokenHashWithUser(hash)
                .orElse(null);
        Instant now = Instant.now();

        if (stored == null || stored.isUsed() || stored.isExpired(now) || !stored.getUser().isActive()) {
            loginRateLimiter.recordFailure(clientIp);
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-reset-token",
                    "Invalid or Expired Reset Link",
                    "This password reset link is invalid, expired, or has already been used."
            );
        }

        User user = stored.getUser();
        stored.markUsed(now);
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        // Kill all existing sessions immediately after a password reset.
        refreshTokenRepository.revokeAllActiveForUser(user.getId(), now);
        loginRateLimiter.clear(clientIp);

        auditService.recordAs(
                user.getId(),
                user.getEmail(),
                "PASSWORD_RESET_COMPLETED",
                "USER",
                user.getId(),
                null,
                Map.of("action", "Password updated and all active sessions revoked")
        );
    }

    @Transactional
    public IssuedSession changePassword(AuthPrincipal principal, ChangePasswordRequest request) {
        User user = userRepository.findByIdWithRoles(principal.userId())
                .orElseThrow(() -> unauthorized("User account no longer exists."));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            auditService.recordSecurityEvent(
                    user.getId(),
                    user.getEmail(),
                    "PASSWORD_CHANGE_FAILED",
                    "USER",
                    user.getId(),
                    null,
                    Map.of("reason", "Current password mismatch")
            );
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "invalid-current-password",
                    "Incorrect Password",
                    "Your current password is incorrect."
            );
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "same-password",
                    "Choose a Different Password",
                    "Your new password must be different from your current password."
            );
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        // Revoke all old refresh tokens (other devices) and issue a fresh session for this browser.
        refreshTokenRepository.revokeAllActiveForUser(user.getId(), Instant.now());
        IssuedSession session = issueTokens(user);
        auditService.recordAs(
                user.getId(),
                user.getEmail(),
                "PASSWORD_CHANGED",
                "USER",
                user.getId(),
                null,
                Map.of("action", "Password changed and previous sessions revoked")
        );
        return session;
    }

    private String resolvePublicBaseUrl(String fallbackBaseUrl) {
        String configured = authProperties.publicAppUrl();
        if (configured != null && !configured.isBlank()) {
            return configured.trim().replaceAll("/+$", "");
        }
        if (fallbackBaseUrl != null && !fallbackBaseUrl.isBlank()) {
            return fallbackBaseUrl.replaceAll("/+$", "");
        }
        return "http://localhost:5173";
    }

    public record IssuedSession(AuthTokenResponse response, ResponseCookie refreshCookie) {
    }

    @Transactional
    public IssuedSession login(LoginRequest request, String clientIp) {
        loginRateLimiter.checkAllowed(clientIp);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailWithRoles(email).orElse(null);

        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginRateLimiter.recordFailure(clientIp);
            auditService.recordSecurityEvent(
                    user != null ? user.getId() : null,
                    email,
                    "LOGIN_FAILED",
                    "USER",
                    user != null ? user.getId() : null,
                    null,
                    Map.of("reason", "Invalid credentials")
            );
            // Deliberately generic error message prevents account enumeration.
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "invalid-credentials",
                    "Authentication Failed",
                    "Invalid email or password."
            );
        }

        // Only reveal approval status AFTER verifying the password so strangers cannot enumerate accounts.
        if ("PENDING".equals(user.getApprovalStatus())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "account-pending-approval",
                    "Approval Pending",
                    "Your request for the %s role is waiting for approval from an existing Admin.".formatted(
                            user.getRequestedRole() != null ? user.getRequestedRole() : "requested"
                    )
            );
        }
        if ("REJECTED".equals(user.getApprovalStatus())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "account-request-rejected",
                    "Access Declined",
                    "Your account request was declined by an administrator."
            );
        }
        if (!user.isActive()) {
            loginRateLimiter.recordFailure(clientIp);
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
