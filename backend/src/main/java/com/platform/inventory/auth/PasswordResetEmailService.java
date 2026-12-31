package com.platform.inventory.auth;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Delivers single-use password reset links via Resend HTTPS API when RESEND_API_KEY is configured.
 * Uses Spring's built-in RestClient (zero extra email dependencies).
 *
 * SECURITY RULE: Never expose reset tokens in HTTP JSON responses on public deployments.
 * In local 'dev' mode without Resend, the link is logged to backend stdout for easy testing.
 */
@Service
public class PasswordResetEmailService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetEmailService.class);

    private final RestClient restClient;
    private final AuthProperties authProperties;
    private final Environment environment;

    public PasswordResetEmailService(
            RestClient.Builder restClientBuilder,
            AuthProperties authProperties,
            Environment environment) {
        this.restClient = restClientBuilder.baseUrl("https://api.resend.com").build();
        this.authProperties = authProperties;
        this.environment = environment;
    }

    public boolean isEmailDeliveryConfigured() {
        return authProperties.resendApiKey() != null && !authProperties.resendApiKey().isBlank();
    }

    public void sendResetLink(String toEmail, String fullName, String resetLink) {
        if (isEmailDeliveryConfigured()) {
            String from = (authProperties.emailFrom() == null || authProperties.emailFrom().isBlank())
                    ? "ChainPulse <onboarding@resend.dev>"
                    : authProperties.emailFrom();
            String html = """
                    <p>Hi %s,</p>
                    <p>We received a request to reset your ChainPulse password. This link expires in %d minutes and can only be used once:</p>
                    <p><a href="%s">Reset your password</a></p>
                    <p>If you did not request this, you can safely ignore this email.</p>
                    """.formatted(escapeHtml(fullName), authProperties.passwordResetTtlMinutes(), resetLink);
            try {
                restClient.post()
                        .uri("/emails")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + authProperties.resendApiKey().trim())
                        .body(Map.of(
                                "from", from,
                                "to", List.of(toEmail),
                                "subject", "Reset your ChainPulse password",
                                "html", html
                        ))
                        .retrieve()
                        .toBodilessEntity();
                log.info("Dispatched password reset email via Resend for {}", toEmail);
            } catch (Exception ex) {
                log.error("Failed to send password reset email via Resend for {}: {}", toEmail, ex.getMessage());
            }
            return;
        }

        if (environment.acceptsProfiles(Profiles.of("dev"))) {
            log.info("[DEV ONLY] Password reset link for {} (expires in {}m): {}",
                    toEmail, authProperties.passwordResetTtlMinutes(), resetLink);
        } else {
            log.warn("Password reset requested for {} but RESEND_API_KEY is not configured; email not sent.", toEmail);
        }
    }

    private String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
