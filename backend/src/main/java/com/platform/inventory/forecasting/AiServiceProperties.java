package com.platform.inventory.forecasting;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.ai-service")
public record AiServiceProperties(
        String url,
        String token,
        int connectTimeoutMs,
        int readTimeoutMs
) {
}
