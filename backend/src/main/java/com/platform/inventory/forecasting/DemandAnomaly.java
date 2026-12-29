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
@Table(name = "demand_anomalies")
public class DemandAnomaly {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Column(name = "anomaly_date", nullable = false)
    private LocalDate anomalyDate;

    @Column(name = "actual_qty", nullable = false, precision = 12, scale = 2)
    private BigDecimal actualQty;

    @Column(name = "expected_qty", nullable = false, precision = 12, scale = 2)
    private BigDecimal expectedQty;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal score;

    @Column(nullable = false, length = 16)
    private String severity;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String explanation;

    @Column(name = "detected_at", nullable = false)
    private Instant detectedAt;

    protected DemandAnomaly() {
    }

    public DemandAnomaly(
            Product product,
            Warehouse warehouse,
            LocalDate anomalyDate,
            BigDecimal actualQty,
            BigDecimal expectedQty,
            BigDecimal score,
            String severity,
            String explanation,
            Instant detectedAt) {
        this.product = product;
        this.warehouse = warehouse;
        this.anomalyDate = anomalyDate;
        this.actualQty = actualQty;
        this.expectedQty = expectedQty;
        this.score = score;
        this.severity = severity;
        this.explanation = explanation;
        this.detectedAt = detectedAt;
    }

    public void update(BigDecimal actualQty, BigDecimal expectedQty, BigDecimal score, String severity, String explanation, Instant detectedAt) {
        this.actualQty = actualQty;
        this.expectedQty = expectedQty;
        this.score = score;
        this.severity = severity;
        this.explanation = explanation;
        this.detectedAt = detectedAt;
    }

    public UUID getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public Warehouse getWarehouse() {
        return warehouse;
    }

    public LocalDate getAnomalyDate() {
        return anomalyDate;
    }

    public BigDecimal getActualQty() {
        return actualQty;
    }

    public BigDecimal getExpectedQty() {
        return expectedQty;
    }

    public BigDecimal getScore() {
        return score;
    }

    public String getSeverity() {
        return severity;
    }

    public String getExplanation() {
        return explanation;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }
}
