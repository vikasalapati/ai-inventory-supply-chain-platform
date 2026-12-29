package com.platform.inventory.inventory;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reorder_alerts")
public class ReorderAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Column(name = "alert_type", nullable = false, length = 32)
    private String alertType;

    @Column(nullable = false, length = 16)
    private String severity;

    @Column(name = "current_available_qty", nullable = false)
    private int currentAvailableQty;

    @Column(name = "safety_stock_qty", nullable = false)
    private int safetyStockQty;

    @Column(name = "suggested_order_qty", nullable = false)
    private int suggestedOrderQty;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    protected ReorderAlert() {
    }

    public ReorderAlert(
            Product product,
            Warehouse warehouse,
            String alertType,
            String severity,
            int currentAvailableQty,
            int safetyStockQty,
            int suggestedOrderQty) {
        this.product = product;
        this.warehouse = warehouse;
        this.alertType = alertType;
        this.severity = severity;
        this.currentAvailableQty = currentAvailableQty;
        this.safetyStockQty = safetyStockQty;
        this.suggestedOrderQty = suggestedOrderQty;
        this.status = "OPEN";
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }

    public void refreshMetrics(String alertType, String severity, int availableQty, int safetyStock, int suggestedQty) {
        this.alertType = alertType;
        this.severity = severity;
        this.currentAvailableQty = availableQty;
        this.safetyStockQty = safetyStock;
        this.suggestedOrderQty = suggestedQty;
    }

    public void acknowledge() {
        if ("OPEN".equals(this.status)) {
            this.status = "ACKNOWLEDGED";
        }
    }

    public void resolve() {
        this.status = "RESOLVED";
        this.resolvedAt = Instant.now();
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

    public String getAlertType() {
        return alertType;
    }

    public String getSeverity() {
        return severity;
    }

    public int getCurrentAvailableQty() {
        return currentAvailableQty;
    }

    public int getSafetyStockQty() {
        return safetyStockQty;
    }

    public int getSuggestedOrderQty() {
        return suggestedOrderQty;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }
}
