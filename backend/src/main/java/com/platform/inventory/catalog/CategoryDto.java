package com.platform.inventory.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class CategoryDto {

    private CategoryDto() {
    }

    public record CreateCategoryRequest(
            @NotBlank(message = "Category name is required")
            @Size(max = 120, message = "Category name must be at most 120 characters")
            String name,
            UUID parentId
    ) {
    }

    public record CategoryResponse(
            UUID id,
            String name,
            UUID parentId,
            String parentName,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static CategoryResponse from(Category category) {
            Category parent = category.getParent();
            return new CategoryResponse(
                    category.getId(),
                    category.getName(),
                    parent != null ? parent.getId() : null,
                    parent != null ? parent.getName() : null,
                    category.getCreatedAt(),
                    category.getUpdatedAt()
            );
        }
    }
}
