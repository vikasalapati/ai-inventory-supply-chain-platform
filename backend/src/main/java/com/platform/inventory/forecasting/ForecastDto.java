package com.platform.inventory.forecasting;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ForecastDto {

    private ForecastDto() {
    }

    public record GenerateForecastRequest(
            @NotNull UUID productId,
            @NotNull UUID warehouseId,
            @Min(7) @Max(90) int horizonDays
    ) {
    }

    public record HistoryPoint(LocalDate date, BigDecimal quantity) {
    }

    public record ForecastPointDto(
            LocalDate date,
            BigDecimal predictedQty,
            BigDecimal lowerBound,
            BigDecimal upperBound
    ) {
    }

    public record ForecastResponse(
            UUID productId,
            String sku,
            String productName,
            UUID warehouseId,
            String warehouseCode,
            int horizonDays,
            int currentAvailableQty,
            int currentSafetyStock,
            int recommendedSafetyStock,
            int recommendedReorderPoint,
            BigDecimal daysOfSupplyRemaining,
            String modelName,
            String modelVersion,
            String confidenceLevel,
            BigDecimal mae,
            String source,
            boolean stale,
            String notes,
            Instant generatedAt,
            List<HistoryPoint> recentHistory,
            List<ForecastPointDto> points
    ) {
    }

    public record AnomalyResponse(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            UUID warehouseId,
            String warehouseCode,
            LocalDate anomalyDate,
            BigDecimal actualQty,
            BigDecimal expectedQty,
            BigDecimal score,
            String severity,
            String explanation,
            Instant detectedAt
    ) {
        public static AnomalyResponse from(DemandAnomaly a) {
            return new AnomalyResponse(
                    a.getId(),
                    a.getProduct().getId(),
                    a.getProduct().getSku(),
                    a.getProduct().getName(),
                    a.getWarehouse().getId(),
                    a.getWarehouse().getCode(),
                    a.getAnomalyDate(),
                    a.getActualQty(),
                    a.getExpectedQty(),
                    a.getScore(),
                    a.getSeverity(),
                    a.getExplanation(),
                    a.getDetectedAt()
            );
        }
    }

    // Internal wire payloads matching FastAPI Pydantic snake_case contracts
    public record AiHistoryPoint(
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
            LocalDate date,
            double quantity
    ) {
    }

    public record AiForecastRequest(
            @JsonProperty("product_id") String productId,
            @JsonProperty("warehouse_id") String warehouseId,
            String sku,
            @JsonProperty("horizon_days") int horizonDays,
            @JsonProperty("lead_time_days") int leadTimeDays,
            List<AiHistoryPoint> history
    ) {
    }

    public record AiForecastPoint(
            LocalDate date,
            @JsonProperty("predicted_qty") double predictedQty,
            @JsonProperty("lower_bound") double lowerBound,
            @JsonProperty("upper_bound") double upperBound
    ) {
    }

    public record AiForecastResponse(
            @JsonProperty("product_id") String productId,
            @JsonProperty("warehouse_id") String warehouseId,
            @JsonProperty("model_name") String modelName,
            @JsonProperty("model_version") String modelVersion,
            @JsonProperty("confidence_level") String confidenceLevel,
            Double mae,
            Double mape,
            @JsonProperty("history_days") int historyDays,
            @JsonProperty("recommended_safety_stock") int recommendedSafetyStock,
            List<AiForecastPoint> points,
            String notes
    ) {
    }

    public record AiAnomalyRequest(
            @JsonProperty("product_id") String productId,
            @JsonProperty("warehouse_id") String warehouseId,
            List<AiHistoryPoint> history
    ) {
    }

    public record AiAnomalyPoint(
            LocalDate date,
            @JsonProperty("actual_qty") double actualQty,
            @JsonProperty("expected_qty") double expectedQty,
            double score,
            String severity,
            String explanation
    ) {
    }

    public record AiAnomalyResponse(
            @JsonProperty("product_id") String productId,
            @JsonProperty("warehouse_id") String warehouseId,
            String method,
            List<AiAnomalyPoint> anomalies
    ) {
    }
}
