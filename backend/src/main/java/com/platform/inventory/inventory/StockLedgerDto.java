package com.platform.inventory.inventory;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class StockLedgerDto {

    private StockLedgerDto() {
    }

    public record StockAdjustmentRequest(
            @NotNull(message = "Product ID is required")
            UUID productId,

            @NotNull(message = "Warehouse ID is required")
            UUID warehouseId,

            @NotBlank(message = "Movement type is required")
            @Pattern(regexp = "^(ADJUSTMENT_IN|ADJUSTMENT_OUT)$", message = "Must be ADJUSTMENT_IN or ADJUSTMENT_OUT")
            String movementType,

            @Min(value = 1, message = "Quantity must be at least 1")
            int quantity,

            @NotBlank(message = "Reason is required for manual adjustments")
            @Size(max = 500)
            String reason
    ) {
    }

    public record StockTransferRequest(
            @NotNull(message = "Product ID is required")
            UUID productId,

            @NotNull(message = "Source warehouse ID is required")
            UUID fromWarehouseId,

            @NotNull(message = "Destination warehouse ID is required")
            UUID toWarehouseId,

            @Min(value = 1, message = "Quantity must be at least 1")
            int quantity,

            @Size(max = 500)
            String reason
    ) {
    }

    public record StockMovementResponse(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            UUID warehouseId,
            String warehouseCode,
            String movementType,
            int quantityDelta,
            int balanceAfter,
            String referenceType,
            UUID referenceId,
            String idempotencyKey,
            String reason,
            UUID performedBy,
            Instant createdAt
    ) {
        public static StockMovementResponse from(StockMovement m) {
            return new StockMovementResponse(
                    m.getId(),
                    m.getProduct().getId(),
                    m.getProduct().getSku(),
                    m.getProduct().getName(),
                    m.getWarehouse().getId(),
                    m.getWarehouse().getCode(),
                    m.getMovementType().name(),
                    m.getQuantityDelta(),
                    m.getBalanceAfter(),
                    m.getReferenceType(),
                    m.getReferenceId(),
                    m.getIdempotencyKey(),
                    m.getReason(),
                    m.getPerformedBy(),
                    m.getCreatedAt()
            );
        }
    }

    public record TransferResponse(
            UUID transferId,
            StockMovementResponse outbound,
            StockMovementResponse inbound
    ) {
    }
}
