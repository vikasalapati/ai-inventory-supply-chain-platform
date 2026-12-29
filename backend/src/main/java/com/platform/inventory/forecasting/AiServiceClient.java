package com.platform.inventory.forecasting;

import com.platform.inventory.common.web.CorrelationIdFilter;
import com.platform.inventory.forecasting.ForecastDto.AiAnomalyRequest;
import com.platform.inventory.forecasting.ForecastDto.AiAnomalyResponse;
import com.platform.inventory.forecasting.ForecastDto.AiForecastRequest;
import com.platform.inventory.forecasting.ForecastDto.AiForecastResponse;
import java.time.Duration;
import org.slf4j.MDC;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Internal HTTP client connecting Spring Boot -> Python FastAPI AI service.
 * Enforces strict connect/read timeouts, propagates X-Trace-Id, and passes X-Service-Token.
 */
@Component
@EnableConfigurationProperties(AiServiceProperties.class)
public class AiServiceClient {

    private final RestClient restClient;
    private final String serviceToken;

    public AiServiceClient(RestClient.Builder restClientBuilder, AiServiceProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(Math.max(500, props.connectTimeoutMs())));
        factory.setReadTimeout(Duration.ofMillis(Math.max(1000, props.readTimeoutMs())));

        this.serviceToken = props.token() == null ? "" : props.token();
        // Use Spring's auto-configured RestClient.Builder so Jackson inherits
        // spring.jackson.serialization.write-dates-as-timestamps=false ("2026-09-30", not [2026,9,30]!).
        this.restClient = restClientBuilder
                .baseUrl(props.url().replaceAll("/+$", ""))
                .requestFactory(factory)
                .build();
    }

    public AiForecastResponse requestForecast(AiForecastRequest payload) {
        String traceId = MDC.get(CorrelationIdFilter.MDC_KEY);
        return restClient.post()
                .uri("/internal/v1/forecast")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Service-Token", serviceToken)
                .headers(h -> {
                    if (traceId != null) {
                        h.set(CorrelationIdFilter.TRACE_HEADER, traceId);
                    }
                })
                .body(payload)
                .retrieve()
                .body(AiForecastResponse.class);
    }

    public AiAnomalyResponse detectAnomalies(AiAnomalyRequest payload) {
        String traceId = MDC.get(CorrelationIdFilter.MDC_KEY);
        return restClient.post()
                .uri("/internal/v1/anomalies")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Service-Token", serviceToken)
                .headers(h -> {
                    if (traceId != null) {
                        h.set(CorrelationIdFilter.TRACE_HEADER, traceId);
                    }
                })
                .body(payload)
                .retrieve()
                .body(AiAnomalyResponse.class);
    }
}
