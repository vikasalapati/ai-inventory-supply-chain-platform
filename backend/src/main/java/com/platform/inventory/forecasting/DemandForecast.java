package com.platform.inventory.forecasting;

import com.platform.inventory.catalog.Product;
import com.platform.inventory.warehouse.Warehouse;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "demand_forecasts")
public class DemandForecast {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Column(name = "forecast_date", nullable = false)
    private LocalDate forecastDate;

    @Column(name = "predicted_qty", nullable = false, precision = 12, scale = 2)
    private BigDecimal predictedQty;

    @Column(name = "lower_bound", nullable = false, precision = 12, scale = 2)
    private BigDecimal lowerBound;

    @Column(name = "upper_bound", nullable = false, precision = 12, scale = 2)
    private BigDecimal upperBound;

    @Column(name = "model_name", nullable = false, length = 64)
    private String modelName;

    @Column(name = "model_version", nullable = false, length = 32)
    private String modelVersion;

    @Column(name = "confidence_level", nullable = false, length = 16)
    private String confidenceLevel;

    @Column(precision = 12, scale = 2)
    private BigDecimal mae;

    @Column(name = "recommended_safety", nullable = false)
    private int recommendedSafety;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "generated_at", nullable = false)
    private Instant generatedAt;

    protected DemandForecast() {
    }

    public DemandForecast(
            Product product,
            Warehouse warehouse,
            LocalDate forecastDate,
            BigDecimal predictedQty,
            BigDecimal lowerBound,
            BigDecimal upperBound,
            String modelName,
            String modelVersion,
            String confidenceLevel,
            BigDecimal mae,
            int recommendedSafety,
            String notes,
            Instant generatedAt) {
        this.product = product;
        this.warehouse = warehouse;
        this.forecastDate = forecastDate;
        this.predictedQty = predictedQty;
        this.lowerBound = lowerBound;
        this.upperBound = upperBound;
        this.modelName = modelName;
        this.modelVersion = modelVersion;
        this.confidenceLevel = confidenceLevel;
        this.mae = mae;
        this.recommendedSafety = recommendedSafety;
        this.notes = notes;
        this.generatedAt = generatedAt;
    }

    public void overwrite(
            BigDecimal predictedQty,
            BigDecimal lowerBound,
            BigDecimal upperBound,
            String modelName,
            String modelVersion,
            String confidenceLevel,
            BigDecimal mae,
            int recommendedSafety,
            String notes,
            Instant generatedAt) {
        this.predictedQty = predictedQty;
        this.lowerBound = lowerBound;
        this.upperBound = upperBound;
        this.modelName = modelName;
        this.modelVersion = modelVersion;
        this.confidenceLevel = confidenceLevel;
        this.mae = mae;
        this.recommendedSafety = recommendedSafety;
        this.notes = notes;
        this.generatedAt = generatedAt;
    }

    public LocalDate getForecastDate() {
        return forecastDate;
    }

    public BigDecimal getPredictedQty() {
        return predictedQty;
    }

    public BigDecimal getLowerBound() {
        return lowerBound;
    }

    public BigDecimal getUpperBound() {
        return upperBound;
    }

    public String getModelName() {
        return modelName;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public String getConfidenceLevel() {
        return confidenceLevel;
    }

    public BigDecimal getMae() {
        return mae;
    }

    public int getRecommendedSafety() {
        return recommendedSafety;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }
}
