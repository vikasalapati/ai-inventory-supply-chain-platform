package com.platform.inventory.inventory;

import com.platform.inventory.catalog.Product;
import com.platform.inventory.common.persistence.BaseTimestampEntity;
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
import jakarta.persistence.Version;
import java.util.UUID;

/**
 * Current stock balance snapshot for a (product, warehouse) pair.
 * Mutations will be added in Milestone 4 exclusively through the immutable stock_movements ledger.
 */
@Entity
@Table(name = "inventory_balances")
public class InventoryBalance extends BaseTimestampEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Column(name = "on_hand_qty", nullable = false)
    private int onHandQty;

    @Column(name = "reserved_qty", nullable = false)
    private int reservedQty;

    // Optimistic locking version column: prevents two concurrent workers from overwriting each other.
    @Version
    @Column(nullable = false)
    private long version;

    protected InventoryBalance() {
    }

    public InventoryBalance(Product product, Warehouse warehouse) {
        this.product = product;
        this.warehouse = warehouse;
        this.onHandQty = 0;
        this.reservedQty = 0;
    }

    public void applyOnHandDelta(int delta) {
        int nextOnHand = this.onHandQty + delta;
        if (nextOnHand < this.reservedQty) {
            throw new IllegalStateException("Resulting on-hand quantity cannot fall below reserved quantity.");
        }
        this.onHandQty = nextOnHand;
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

    public int getOnHandQty() {
        return onHandQty;
    }

    public int getReservedQty() {
        return reservedQty;
    }

    public int getAvailableQty() {
        return onHandQty - reservedQty;
    }

    public long getVersion() {
        return version;
    }
}
