package com.platform.inventory.catalog;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class ProductDto {

    private ProductDto() {
    }

    public record CreateProductRequest(
            @NotBlank(message = "SKU is required")
            @Size(max = 64, message = "SKU must be at most 64 characters")
            @Pattern(regexp = "^[A-Za-z0-9\\-_]+$", message = "SKU may contain only letters, numbers, hyphens, and underscores")
            String sku,

            @NotBlank(message = "Product name is required")
            @Size(max = 200, message = "Product name must be at most 200 characters")
            String name,

            @Size(max = 2000, message = "Description must be at most 2000 characters")
            String description,

            @NotNull(message = "Category ID is required")
            UUID categoryId,

            @NotBlank(message = "Unit of measure is required")
            @Size(max = 32, message = "Unit of measure must be at most 32 characters")
            String unitOfMeasure,

            @NotNull(message = "Unit cost is required")
            @DecimalMin(value = "0.00", message = "Unit cost cannot be negative")
            @Digits(integer = 12, fraction = 2, message = "Unit cost must have at most 2 decimal places")
            BigDecimal unitCost,

            @NotNull(message = "Selling price is required")
            @DecimalMin(value = "0.00", message = "Selling price cannot be negative")
            @Digits(integer = 12, fraction = 2, message = "Selling price must have at most 2 decimal places")
            BigDecimal sellingPrice,

            @Min(value = 0, message = "Safety stock cannot be negative")
            int safetyStock,

            @Min(value = 0, message = "Default reorder quantity cannot be negative")
            int defaultReorderQty
    ) {
    }

    /**
     * Partial update DTO: null fields remain unchanged (PATCH semantics).
     */
    public record UpdateProductRequest(
            @Size(max = 200, message = "Product name must be at most 200 characters")
            String name,

            @Size(max = 2000, message = "Description must be at most 2000 characters")
            String description,

            UUID categoryId,

            @Size(max = 32, message = "Unit of measure must be at most 32 characters")
            String unitOfMeasure,

            @DecimalMin(value = "0.00", message = "Unit cost cannot be negative")
            @Digits(integer = 12, fraction = 2, message = "Unit cost must have at most 2 decimal places")
            BigDecimal unitCost,

            @DecimalMin(value = "0.00", message = "Selling price cannot be negative")
            @Digits(integer = 12, fraction = 2, message = "Selling price must have at most 2 decimal places")
            BigDecimal sellingPrice,

            @Min(value = 0, message = "Safety stock cannot be negative")
            Integer safetyStock,

            @Min(value = 0, message = "Default reorder quantity cannot be negative")
            Integer defaultReorderQty,

            Boolean active
    ) {
    }

    public record ProductResponse(
            UUID id,
            String sku,
            String name,
            String description,
            UUID categoryId,
            String categoryName,
            String unitOfMeasure,
            BigDecimal unitCost,
            BigDecimal sellingPrice,
            int safetyStock,
            int defaultReorderQty,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static ProductResponse from(Product product) {
            return new ProductResponse(
                    product.getId(),
                    product.getSku(),
                    product.getName(),
                    product.getDescription(),
                    product.getCategory().getId(),
                    product.getCategory().getName(),
                    product.getUnitOfMeasure(),
                    product.getUnitCost(),
                    product.getSellingPrice(),
                    product.getSafetyStock(),
                    product.getDefaultReorderQty(),
                    product.isActive(),
                    product.getCreatedAt(),
                    product.getUpdatedAt()
            );
        }
    }
}
