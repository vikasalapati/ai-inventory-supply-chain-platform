package com.platform.inventory.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.jsonwebtoken.JwtException;
import java.lang.reflect.Field;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String VALID_SECRET = "test-secret-key-that-is-well-over-32-bytes-long-123456";

    private AuthProperties props(String secret, long ttlMinutes) {
        return new AuthProperties(
                secret,
                ttlMinutes,
                7,
                "chainpulse_refresh",
                false,
                "X-Requested-With",
                "ChainPulse",
                true,
                15,
                "http://localhost:5173",
                "",
                "ChainPulse <onboarding@resend.dev>"
        );
    }

    private User sampleUser(UUID id) throws Exception {
        User user = new User("admin@chainpulse.local", "$2a$10$hash", "Aarav Admin", Set.of(new Role("ADMIN", "Admin")));
        Field idField = User.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(user, id);
        return user;
    }

    @Test
    void generatesAndParsesValidAccessToken() throws Exception {
        JwtService jwtService = new JwtService(props(VALID_SECRET, 15));
        UUID userId = UUID.randomUUID();

        String token = jwtService.generateAccessToken(sampleUser(userId));
        AuthPrincipal principal = jwtService.parseAccessToken(token);

        assertThat(principal.userId()).isEqualTo(userId);
        assertThat(principal.email()).isEqualTo("admin@chainpulse.local");
        assertThat(principal.roles()).containsExactly("ADMIN");
    }

    @Test
    void rejectsTokenSignedWithDifferentSecret() throws Exception {
        JwtService issuer = new JwtService(props(VALID_SECRET, 15));
        JwtService verifier = new JwtService(props("another-completely-different-secret-key-over-32-bytes!", 15));

        String token = issuer.generateAccessToken(sampleUser(UUID.randomUUID()));

        assertThatThrownBy(() -> verifier.parseAccessToken(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void failsFastOnWeakJwtSecret() {
        assertThatThrownBy(() -> new JwtService(props("too-short", 15)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }
}
