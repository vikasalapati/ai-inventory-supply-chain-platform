package com.platform.inventory.inventory;

import java.time.Instant;
import java.util.UUID;

public final class InventoryBalanceDto {

    private InventoryBalanceDto() {
    }

    public record InventoryBalanceResponse(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            UUID warehouseId,
            String warehouseCode,
            String warehouseName,
            int onHandQty,
            int reservedQty,
            int availableQty,
            int safetyStock,
            boolean belowSafetyStock,
            Instant updatedAt
    ) {
        public static InventoryBalanceResponse from(InventoryBalance balance) {
            int available = balance.getAvailableQty();
            int safetyStock = balance.getProduct().getSafetyStock();
            return new InventoryBalanceResponse(
                    balance.getId(),
                    balance.getProduct().getId(),
                    balance.getProduct().getSku(),
                    balance.getProduct().getName(),
                    balance.getWarehouse().getId(),
                    balance.getWarehouse().getCode(),
                    balance.getWarehouse().getName(),
                    balance.getOnHandQty(),
                    balance.getReservedQty(),
                    available,
                    safetyStock,
                    available < safetyStock,
                    balance.getUpdatedAt()
            );
        }
    }
}
