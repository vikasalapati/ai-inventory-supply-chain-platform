package com.platform.inventory.procurement;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class SupplierDto {

    private SupplierDto() {
    }

    public record CreateSupplierRequest(
            @NotBlank(message = "Supplier code is required")
            @Size(max = 32)
            @Pattern(regexp = "^[A-Za-z0-9\\-_]+$", message = "Code may contain only letters, numbers, hyphens, and underscores")
            String code,

            @NotBlank(message = "Supplier name is required")
            @Size(max = 160)
            String name,

            @Email(message = "Must be a valid email address")
            @Size(max = 160)
            String contactEmail,

            @Size(max = 40)
            String phone,

            @Min(value = 0, message = "Default lead time cannot be negative")
            int defaultLeadTimeDays
    ) {
    }

    public record UpdateSupplierRequest(
            @Size(max = 160)
            String name,

            @Email(message = "Must be a valid email address")
            @Size(max = 160)
            String contactEmail,

            @Size(max = 40)
            String phone,

            @Min(value = 0, message = "Default lead time cannot be negative")
            Integer defaultLeadTimeDays,

            Boolean active
    ) {
    }

    public record LinkProductSupplierRequest(
            @NotNull(message = "Product ID is required")
            UUID productId,

            @NotNull(message = "Supplier unit cost is required")
            @DecimalMin(value = "0.00", message = "Supplier unit cost cannot be negative")
            @Digits(integer = 12, fraction = 2, message = "Supplier unit cost must have at most 2 decimal places")
            BigDecimal supplierUnitCost,

            @Min(value = 0, message = "Lead time days cannot be negative")
            int leadTimeDays,

            @Min(value = 1, message = "Minimum order quantity must be at least 1")
            int minOrderQty,

            boolean preferred
    ) {
    }

    public record SupplierResponse(
            UUID id,
            String code,
            String name,
            String contactEmail,
            String phone,
            int defaultLeadTimeDays,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static SupplierResponse from(Supplier supplier) {
            return new SupplierResponse(
                    supplier.getId(),
                    supplier.getCode(),
                    supplier.getName(),
                    supplier.getContactEmail(),
                    supplier.getPhone(),
                    supplier.getDefaultLeadTimeDays(),
                    supplier.isActive(),
                    supplier.getCreatedAt(),
                    supplier.getUpdatedAt()
            );
        }
    }

    public record ProductSupplierResponse(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            UUID supplierId,
            String supplierCode,
            String supplierName,
            BigDecimal supplierUnitCost,
            int leadTimeDays,
            int minOrderQty,
            boolean preferred
    ) {
        public static ProductSupplierResponse from(ProductSupplier ps) {
            return new ProductSupplierResponse(
                    ps.getId(),
                    ps.getProduct().getId(),
                    ps.getProduct().getSku(),
                    ps.getProduct().getName(),
                    ps.getSupplier().getId(),
                    ps.getSupplier().getCode(),
                    ps.getSupplier().getName(),
                    ps.getSupplierUnitCost(),
                    ps.getLeadTimeDays(),
                    ps.getMinOrderQty(),
                    ps.isPreferred()
            );
        }
    }
}
