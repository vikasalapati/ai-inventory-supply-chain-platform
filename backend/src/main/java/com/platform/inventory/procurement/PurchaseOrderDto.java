package com.platform.inventory.procurement;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class PurchaseOrderDto {

    private PurchaseOrderDto() {
    }

    public record CreatePoItemRequest(
            @NotNull(message = "Product ID is required")
            UUID productId,

            @Min(value = 1, message = "Ordered quantity must be at least 1")
            int orderedQty,

            @NotNull(message = "Unit cost is required")
            @DecimalMin(value = "0.00", message = "Unit cost cannot be negative")
            @Digits(integer = 12, fraction = 2)
            BigDecimal unitCost
    ) {
    }

    public record CreatePurchaseOrderRequest(
            @NotNull(message = "Supplier ID is required")
            UUID supplierId,

            @NotNull(message = "Warehouse ID is required")
            UUID warehouseId,

            LocalDate expectedDeliveryDate,

            @Size(max = 1000)
            String notes,

            @NotEmpty(message = "Include at least one line item")
            @Valid
            List<CreatePoItemRequest> items
    ) {
    }

    public record ReceivePoItemRequest(
            @NotNull(message = "Product ID is required")
            UUID productId,

            @Min(value = 1, message = "Quantity to receive must be at least 1")
            int quantity
    ) {
    }

    public record ReceivePurchaseOrderRequest(
            @NotEmpty(message = "Include at least one item to receive")
            @Valid
            List<ReceivePoItemRequest> items,

            @Size(max = 500)
            String notes
    ) {
    }

    public record PoItemResponse(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            int orderedQty,
            int receivedQty,
            int remainingQty,
            BigDecimal unitCost
    ) {
        public static PoItemResponse from(PurchaseOrderItem item) {
            return new PoItemResponse(
                    item.getId(),
                    item.getProduct().getId(),
                    item.getProduct().getSku(),
                    item.getProduct().getName(),
                    item.getOrderedQty(),
                    item.getReceivedQty(),
                    item.getRemainingQty(),
                    item.getUnitCost()
            );
        }
    }

    public record PurchaseOrderResponse(
            UUID id,
            String poNumber,
            UUID supplierId,
            String supplierCode,
            String supplierName,
            UUID warehouseId,
            String warehouseCode,
            String warehouseName,
            String status,
            LocalDate expectedDeliveryDate,
            BigDecimal totalAmount,
            String notes,
            List<PoItemResponse> items,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static PurchaseOrderResponse from(PurchaseOrder po) {
            return new PurchaseOrderResponse(
                    po.getId(),
                    po.getPoNumber(),
                    po.getSupplier().getId(),
                    po.getSupplier().getCode(),
                    po.getSupplier().getName(),
                    po.getWarehouse().getId(),
                    po.getWarehouse().getCode(),
                    po.getWarehouse().getName(),
                    po.getStatus().name(),
                    po.getExpectedDeliveryDate(),
                    po.getTotalAmount(),
                    po.getNotes(),
                    po.getItems().stream().map(PoItemResponse::from).toList(),
                    po.getCreatedAt(),
                    po.getUpdatedAt()
            );
        }
    }
}
