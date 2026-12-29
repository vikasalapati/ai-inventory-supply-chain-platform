package com.platform.inventory.procurement;

import com.platform.inventory.catalog.Product;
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

@Entity
@Table(name = "purchase_order_items")
public class PurchaseOrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", nullable = false)
    private PurchaseOrder purchaseOrder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "ordered_qty", nullable = false)
    private int orderedQty;

    @Column(name = "received_qty", nullable = false)
    private int receivedQty;

    @Column(name = "unit_cost", nullable = false, precision = 14, scale = 2)
    private BigDecimal unitCost;

    protected PurchaseOrderItem() {
    }

    public PurchaseOrderItem(PurchaseOrder purchaseOrder, Product product, int orderedQty, BigDecimal unitCost) {
        this.purchaseOrder = purchaseOrder;
        this.product = product;
        this.orderedQty = orderedQty;
        this.receivedQty = 0;
        this.unitCost = unitCost;
    }

    public int getRemainingQty() {
        return orderedQty - receivedQty;
    }

    public void receive(int qty) {
        if (qty <= 0 || receivedQty + qty > orderedQty) {
            throw new IllegalStateException("Received quantity exceeds remaining ordered quantity.");
        }
        this.receivedQty += qty;
    }

    public UUID getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public int getOrderedQty() {
        return orderedQty;
    }

    public int getReceivedQty() {
        return receivedQty;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }
}
