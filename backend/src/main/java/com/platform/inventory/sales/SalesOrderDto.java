package com.platform.inventory.sales;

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

public final class SalesOrderDto {

    private SalesOrderDto() {
    }

    public record CreateSaleItemRequest(
            @NotNull(message = "Product ID is required")
            UUID productId,

            @Min(value = 1, message = "Quantity must be at least 1")
            int quantity,

            @DecimalMin(value = "0.00", message = "Unit price cannot be negative")
            @Digits(integer = 12, fraction = 2)
            BigDecimal unitPrice
    ) {
    }

    public record CreateSalesOrderRequest(
            @NotNull(message = "Warehouse ID is required")
            UUID warehouseId,

            LocalDate orderDate,

            @Size(max = 500)
            String notes,

            @NotEmpty(message = "Include at least one line item")
            @Valid
            List<CreateSaleItemRequest> items
    ) {
    }

    public record SalesOrderItemResponse(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            int quantity,
            BigDecimal unitPrice
    ) {
        public static SalesOrderItemResponse from(SalesOrderItem item) {
            return new SalesOrderItemResponse(
                    item.getId(),
                    item.getProduct().getId(),
                    item.getProduct().getSku(),
                    item.getProduct().getName(),
                    item.getQuantity(),
                    item.getUnitPrice()
            );
        }
    }

    public record SalesOrderResponse(
            UUID id,
            String orderNumber,
            UUID warehouseId,
            String warehouseCode,
            String status,
            String source,
            LocalDate orderDate,
            BigDecimal totalAmount,
            String notes,
            List<SalesOrderItemResponse> items,
            Instant createdAt
    ) {
        public static SalesOrderResponse from(SalesOrder so) {
            return new SalesOrderResponse(
                    so.getId(),
                    so.getOrderNumber(),
                    so.getWarehouse().getId(),
                    so.getWarehouse().getCode(),
                    so.getStatus(),
                    so.getSource(),
                    so.getOrderDate(),
                    so.getTotalAmount(),
                    so.getNotes(),
                    so.getItems().stream().map(SalesOrderItemResponse::from).toList(),
                    so.getCreatedAt()
            );
        }
    }

    public record CsvImportResult(
            int importedRows,
            int skippedRows,
            List<String> errors
    ) {
    }
}
