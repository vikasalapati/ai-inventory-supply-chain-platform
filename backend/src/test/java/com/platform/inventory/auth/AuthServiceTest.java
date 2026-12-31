package com.platform.inventory.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.auth.AuthDto.ChangePasswordRequest;
import com.platform.inventory.auth.AuthDto.ForgotPasswordRequest;
import com.platform.inventory.auth.AuthDto.ForgotPasswordResponse;
import com.platform.inventory.auth.AuthDto.RegisterRequest;
import com.platform.inventory.auth.AuthDto.ResetPasswordRequest;
import com.platform.inventory.common.error.ApiException;
import com.platform.inventory.common.error.ConflictException;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

    private UserRepository userRepository;
    private RoleRepository roleRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private PasswordResetTokenRepository passwordResetTokenRepository;
    private PasswordResetEmailService passwordResetEmailService;
    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuditService auditService;
    private LoginRateLimiter loginRateLimiter;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        roleRepository = mock(RoleRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        passwordResetTokenRepository = mock(PasswordResetTokenRepository.class);
        passwordResetEmailService = mock(PasswordResetEmailService.class);
        passwordEncoder = new BCryptPasswordEncoder(4);
        auditService = mock(AuditService.class);
        loginRateLimiter = mock(LoginRateLimiter.class);

        AuthProperties props = new AuthProperties(
                "test-secret-key-must-be-at-least-32-bytes-long!!",
                15,
                7,
                "chainpulse_refresh",
                true,
                "X-Requested-With",
                "ChainPulse",
                true,
                15,
                "https://chainpulse.test",
                "",
                "ChainPulse <onboarding@resend.dev>"
        );
        jwtService = new JwtService(props);
        authService = new AuthService(
                userRepository,
                roleRepository,
                refreshTokenRepository,
                passwordResetTokenRepository,
                passwordResetEmailService,
                passwordEncoder,
                jwtService,
                props,
                auditService,
                loginRateLimiter
        );
    }

    @Test
    void registerAnalystActivatesImmediatelyAndIssuesTokens() throws Exception {
        Role analyst = new Role("ANALYST", "Read-only");
        when(userRepository.existsByEmailIgnoreCase("friend@example.com")).thenReturn(false);
        when(roleRepository.findByName("ANALYST")).thenReturn(Optional.of(analyst));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            setId(u, UUID.randomUUID());
            return u;
        });

        AuthService.RegisterOutcome outcome = authService.register(
                new RegisterRequest("Friend User", "Friend@Example.com", "StrongPass#2026", "ANALYST"),
                "127.0.0.1"
        );

        assertThat(outcome.response().pendingApproval()).isFalse();
        assertThat(outcome.response().user().email()).isEqualTo("friend@example.com");
        assertThat(outcome.response().user().roles()).containsExactly("ANALYST");
        assertThat(outcome.response().user().active()).isTrue();
        assertThat(outcome.response().user().approvalStatus()).isEqualTo("APPROVED");
        assertThat(outcome.refreshCookie().toString()).contains("HttpOnly", "SameSite=Strict", "Secure");
    }

    @Test
    void registerAdminCreatesInactivePendingRequestWithoutTokens() throws Exception {
        Role analyst = new Role("ANALYST", "Read-only");
        when(userRepository.existsByEmailIgnoreCase("newadmin@example.com")).thenReturn(false);
        when(roleRepository.findByName("ANALYST")).thenReturn(Optional.of(analyst));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            setId(u, UUID.randomUUID());
            return u;
        });

        AuthService.RegisterOutcome outcome = authService.register(
                new RegisterRequest("New Admin", "newadmin@example.com", "StrongPass#2026", "ADMIN"),
                "127.0.0.1"
        );

        assertThat(outcome.response().pendingApproval()).isTrue();
        assertThat(outcome.response().accessToken()).isNull();
        assertThat(outcome.refreshCookie()).isNull();
        assertThat(outcome.response().user().active()).isFalse();
        assertThat(outcome.response().user().requestedRole()).isEqualTo("ADMIN");
        assertThat(outcome.response().user().approvalStatus()).isEqualTo("PENDING");
        assertThat(outcome.response().user().roles()).containsExactly("ANALYST");
    }

    @Test
    void registerRejectsDuplicateEmailWithConflict() {
        when(userRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("Dup User", "dup@example.com", "StrongPass#2026", "ANALYST"),
                "127.0.0.1"
        )).isInstanceOf(ConflictException.class);
    }

    @Test
    void requestPasswordChangeEmailSendsLinkToAuthenticatedUserOnly() throws Exception {
        User user = makeUser("carol@example.com", "CorrectPass#2026");
        when(userRepository.findByIdWithRoles(user.getId())).thenReturn(Optional.of(user));
        when(passwordResetEmailService.isEmailDeliveryConfigured()).thenReturn(true);
        AuthPrincipal principal = new AuthPrincipal(user.getId(), user.getEmail(), List.of("ANALYST"));

        ForgotPasswordResponse resp = authService.requestPasswordChangeEmail(principal, "https://fallback.test");

        assertThat(resp.emailDeliveryConfigured()).isTrue();
        assertThat(resp.message()).contains("carol@example.com");
        verify(passwordResetTokenRepository).invalidateAllActiveForUser(eq(user.getId()), any(Instant.class));
        verify(passwordResetEmailService).sendResetLink(eq("carol@example.com"), eq("Alice"), any(String.class));
    }

    @Test
    void forgotPasswordStoresSha256HashNotPlaintextAndReturnsGenericMessage() throws Exception {
        User user = makeUser("alice@example.com", "OldPass#2026");
        when(userRepository.findByEmailWithRoles("alice@example.com")).thenReturn(Optional.of(user));
        when(passwordResetEmailService.isEmailDeliveryConfigured()).thenReturn(true);

        ForgotPasswordResponse resp = authService.requestPasswordReset(
                new ForgotPasswordRequest("alice@example.com"),
                "127.0.0.1",
                "https://fallback.test"
        );

        assertThat(resp.emailDeliveryConfigured()).isTrue();
        assertThat(resp.message()).contains("If an active account exists");

        ArgumentCaptor<PasswordResetToken> tokenCaptor = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(passwordResetTokenRepository).invalidateAllActiveForUser(eq(user.getId()), any(Instant.class));
        verify(passwordResetTokenRepository).save(tokenCaptor.capture());
        assertThat(tokenCaptor.getValue().getTokenHash()).hasSize(64);

        ArgumentCaptor<String> linkCaptor = ArgumentCaptor.forClass(String.class);
        verify(passwordResetEmailService).sendResetLink(eq("alice@example.com"), eq("Alice"), linkCaptor.capture());
        assertThat(linkCaptor.getValue()).startsWith("https://chainpulse.test/login?resetToken=");
        assertThat(linkCaptor.getValue()).doesNotContain(tokenCaptor.getValue().getTokenHash());
    }

    @Test
    void resetPasswordUpdatesHashMarksUsedAndRevokesRefreshTokens() throws Exception {
        User user = makeUser("bob@example.com", "OldPass#2026");
        String rawToken = "opaque-reset-token-123";
        PasswordResetToken stored = new PasswordResetToken(
                user,
                AuthService.sha256Hex(rawToken),
                Instant.now().plusSeconds(600)
        );
        when(passwordResetTokenRepository.findByTokenHashWithUser(AuthService.sha256Hex(rawToken)))
                .thenReturn(Optional.of(stored));

        authService.resetPassword(new ResetPasswordRequest(rawToken, "BrandNewPass#2026"), "127.0.0.1");

        assertThat(stored.isUsed()).isTrue();
        assertThat(passwordEncoder.matches("BrandNewPass#2026", user.getPasswordHash())).isTrue();
        verify(refreshTokenRepository).revokeAllActiveForUser(eq(user.getId()), any(Instant.class));
    }

    @Test
    void resetPasswordRejectsUsedToken() throws Exception {
        User user = makeUser("bob@example.com", "OldPass#2026");
        String rawToken = "already-used";
        PasswordResetToken stored = new PasswordResetToken(
                user,
                AuthService.sha256Hex(rawToken),
                Instant.now().plusSeconds(600)
        );
        stored.markUsed(Instant.now());
        when(passwordResetTokenRepository.findByTokenHashWithUser(AuthService.sha256Hex(rawToken)))
                .thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> authService.resetPassword(
                new ResetPasswordRequest(rawToken, "BrandNewPass#2026"),
                "127.0.0.1"
        ))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(refreshTokenRepository, never()).revokeAllActiveForUser(any(), any());
    }

    @Test
    void changePasswordRejectsWrongCurrentPassword() throws Exception {
        User user = makeUser("carol@example.com", "CorrectPass#2026");
        when(userRepository.findByIdWithRoles(user.getId())).thenReturn(Optional.of(user));
        AuthPrincipal principal = new AuthPrincipal(user.getId(), user.getEmail(), List.of("ANALYST"));

        assertThatThrownBy(() -> authService.changePassword(
                principal,
                new ChangePasswordRequest("WrongPass#9999", "NewStrongPass#2026")
        ))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
        verify(refreshTokenRepository, never()).revokeAllActiveForUser(any(), any());
    }

    private User makeUser(String email, String rawPassword) throws Exception {
        Role role = new Role("ANALYST", "Read-only");
        User u = new User(email, passwordEncoder.encode(rawPassword), "Alice", Set.of(role));
        setId(u, UUID.randomUUID());
        return u;
    }

    private void setId(User user, UUID id) throws Exception {
        Field idField = User.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(user, id);
    }
}
