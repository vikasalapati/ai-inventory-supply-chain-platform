package com.platform.inventory.warehouse;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class WarehouseDto {

    private WarehouseDto() {
    }

    public record CreateWarehouseRequest(
            @NotBlank(message = "Warehouse code is required")
            @Size(max = 32, message = "Warehouse code must be at most 32 characters")
            @Pattern(regexp = "^[A-Za-z0-9\\-_]+$", message = "Code may contain only letters, numbers, hyphens, and underscores")
            String code,

            @NotBlank(message = "Warehouse name is required")
            @Size(max = 160)
            String name,

            @NotBlank(message = "City is required")
            @Size(max = 100)
            String city,

            @NotBlank(message = "Country is required")
            @Size(max = 100)
            String country,

            @NotBlank(message = "Timezone is required (e.g., UTC or Asia/Kolkata)")
            @Size(max = 64)
            String timezone
    ) {
    }

    public record UpdateWarehouseRequest(
            @Size(max = 160)
            String name,

            @Size(max = 100)
            String city,

            @Size(max = 100)
            String country,

            @Size(max = 64)
            String timezone,

            Boolean active
    ) {
    }

    public record WarehouseResponse(
            UUID id,
            String code,
            String name,
            String city,
            String country,
            String timezone,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static WarehouseResponse from(Warehouse warehouse) {
            return new WarehouseResponse(
                    warehouse.getId(),
                    warehouse.getCode(),
                    warehouse.getName(),
                    warehouse.getCity(),
                    warehouse.getCountry(),
                    warehouse.getTimezone(),
                    warehouse.isActive(),
                    warehouse.getCreatedAt(),
                    warehouse.getUpdatedAt()
            );
        }
    }
}
