package com.platform.inventory.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.util.UUID;

public final class ReorderAlertDto {

    private ReorderAlertDto() {
    }

    public record UpdateAlertStatusRequest(
            @NotBlank(message = "Status is required")
            @Pattern(regexp = "^(ACKNOWLEDGED|RESOLVED)$", message = "Status must be ACKNOWLEDGED or RESOLVED")
            String status
    ) {
    }

    public record ReorderAlertResponse(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            UUID warehouseId,
            String warehouseCode,
            String warehouseName,
            String alertType,
            String severity,
            int currentAvailableQty,
            int safetyStockQty,
            int suggestedOrderQty,
            String status,
            Instant createdAt,
            Instant resolvedAt
    ) {
        public static ReorderAlertResponse from(ReorderAlert alert) {
            return new ReorderAlertResponse(
                    alert.getId(),
                    alert.getProduct().getId(),
                    alert.getProduct().getSku(),
                    alert.getProduct().getName(),
                    alert.getWarehouse().getId(),
                    alert.getWarehouse().getCode(),
                    alert.getWarehouse().getName(),
                    alert.getAlertType(),
                    alert.getSeverity(),
                    alert.getCurrentAvailableQty(),
                    alert.getSafetyStockQty(),
                    alert.getSuggestedOrderQty(),
                    alert.getStatus(),
                    alert.getCreatedAt(),
                    alert.getResolvedAt()
            );
        }
    }
}
