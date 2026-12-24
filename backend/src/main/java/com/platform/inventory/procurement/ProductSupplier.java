package com.platform.inventory.procurement;

import com.platform.inventory.catalog.Product;
import com.platform.inventory.common.persistence.BaseTimestampEntity;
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
import java.util.UUID;

/**
 * Join entity between Product and Supplier carrying purchasing terms
 * (supplier unit cost, lead time in days, MOQ, preferred flag).
 */
@Entity
@Table(name = "product_suppliers")
public class ProductSupplier extends BaseTimestampEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "supplier_unit_cost", nullable = false, precision = 14, scale = 2)
    private BigDecimal supplierUnitCost;

    @Column(name = "lead_time_days", nullable = false)
    private int leadTimeDays;

    @Column(name = "min_order_qty", nullable = false)
    private int minOrderQty;

    @Column(name = "is_preferred", nullable = false)
    private boolean preferred;

    protected ProductSupplier() {
    }

    public ProductSupplier(
            Product product,
            Supplier supplier,
            BigDecimal supplierUnitCost,
            int leadTimeDays,
            int minOrderQty,
            boolean preferred) {
        this.product = product;
        this.supplier = supplier;
        this.supplierUnitCost = supplierUnitCost;
        this.leadTimeDays = leadTimeDays;
        this.minOrderQty = minOrderQty;
        this.preferred = preferred;
    }

    public UUID getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public BigDecimal getSupplierUnitCost() {
        return supplierUnitCost;
    }

    public void setSupplierUnitCost(BigDecimal supplierUnitCost) {
        this.supplierUnitCost = supplierUnitCost;
    }

    public int getLeadTimeDays() {
        return leadTimeDays;
    }

    public void setLeadTimeDays(int leadTimeDays) {
        this.leadTimeDays = leadTimeDays;
    }

    public int getMinOrderQty() {
        return minOrderQty;
    }

    public void setMinOrderQty(int minOrderQty) {
        this.minOrderQty = minOrderQty;
    }

    public boolean isPreferred() {
        return preferred;
    }

    public void setPreferred(boolean preferred) {
        this.preferred = preferred;
    }
}
