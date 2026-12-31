package com.platform.inventory.auth;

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
import com.platform.inventory.auth.AuthService.IssuedSession;
import com.platform.inventory.auth.AuthService.RegisterOutcome;
import com.platform.inventory.common.error.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "JWT login, HttpOnly refresh token rotation, logout, and current user")
public class AuthController {

    private final AuthService authService;
    private final AuthProperties authProperties;

    public AuthController(AuthService authService, AuthProperties authProperties) {
        this.authService = authService;
        this.authProperties = authProperties;
    }

    @GetMapping("/config")
    @Operation(summary = "Expose non-sensitive public authentication capabilities")
    public AuthConfigResponse config() {
        return authService.getPublicConfig();
    }

    @PostMapping("/register")
    @Operation(summary = "Self-register (ANALYST activates immediately; elevated roles await ADMIN approval)")
    public ResponseEntity<RegisterResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest) {
        RegisterOutcome outcome = authService.register(request, httpRequest.getRemoteAddr());
        if (outcome.response().pendingApproval()) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(outcome.response());
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, outcome.refreshCookie().toString())
                .body(outcome.response());
    }

    @PostMapping("/request-password-change")
    @Operation(summary = "Email a single-use password reset link to the currently signed-in user")
    public ForgotPasswordResponse requestPasswordChange(
            @AuthenticationPrincipal AuthPrincipal principal,
            HttpServletRequest httpRequest) {
        return authService.requestPasswordChangeEmail(principal, buildBaseUrl(httpRequest));
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Request a single-use password reset link")
    public ForgotPasswordResponse forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest) {
        String baseUrl = buildBaseUrl(httpRequest);
        return authService.requestPasswordReset(request, httpRequest.getRemoteAddr(), baseUrl);
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Reset password using a single-use token and revoke all sessions")
    public ResponseEntity<Void> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletRequest httpRequest) {
        authService.resetPassword(request, httpRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/change-password")
    @Operation(summary = "Change password for the currently signed-in user")
    public ResponseEntity<AuthTokenResponse> changePassword(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request) {
        IssuedSession session = authService.changePassword(principal, request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, session.refreshCookie().toString())
                .body(session.response());
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate and receive access JWT + HttpOnly refresh cookie")
    public ResponseEntity<AuthTokenResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {
        // Behind an AWS ALB in Milestone 8, server.forward-headers-strategy=native ensures
        // getRemoteAddr() reflects the real client IP safely without trusting spoofed headers.
        IssuedSession session = authService.login(request, httpRequest.getRemoteAddr());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, session.refreshCookie().toString())
                .body(session.response());
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate HttpOnly refresh cookie and issue a fresh access JWT")
    public ResponseEntity<AuthTokenResponse> refresh(HttpServletRequest request) {
        requireCsrfHeader(request);
        String rawRefreshToken = readCookie(request, authProperties.cookieName());
        IssuedSession session = authService.refresh(rawRefreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, session.refreshCookie().toString())
                .body(session.response());
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke refresh token and clear refresh cookie")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        requireCsrfHeader(request);
        String rawRefreshToken = readCookie(request, authProperties.cookieName());
        ResponseCookie cleared = authService.logout(rawRefreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cleared.toString())
                .build();
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user profile and roles")
    public UserSummary me(@AuthenticationPrincipal AuthPrincipal principal) {
        return authService.getCurrentUser(principal);
    }

    /**
     * Defense-in-depth CSRF protection on cookie-authenticated endpoints:
     * HTML cross-site forms cannot attach custom headers.
     */
    private void requireCsrfHeader(HttpServletRequest request) {
        String value = request.getHeader(authProperties.csrfHeaderName());
        if (!authProperties.csrfHeaderValue().equals(value)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "csrf-check-failed",
                    "Forbidden",
                    "Missing or invalid request verification header."
            );
        }
    }

    private String buildBaseUrl(HttpServletRequest request) {
        int port = request.getServerPort();
        boolean standard = ("http".equalsIgnoreCase(request.getScheme()) && port == 80)
                || ("https".equalsIgnoreCase(request.getScheme()) && port == 443);
        return standard
                ? request.getScheme() + "://" + request.getServerName()
                : request.getScheme() + "://" + request.getServerName() + ":" + port;
    }

    private String readCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
