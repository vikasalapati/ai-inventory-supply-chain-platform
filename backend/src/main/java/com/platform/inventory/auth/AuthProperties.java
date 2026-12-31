package com.platform.inventory.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        String jwtSecret,
        long accessTokenTtlMinutes,
        long refreshTokenTtlDays,
        String cookieName,
        boolean cookieSecure,
        String csrfHeaderName,
        String csrfHeaderValue,
        boolean selfSignupEnabled,
        long passwordResetTtlMinutes,
        String publicAppUrl,
        String resendApiKey,
        String emailFrom
) {
}
