package com.platform.inventory.catalog;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.catalog.CategoryDto.CategoryResponse;
import com.platform.inventory.catalog.CategoryDto.CreateCategoryRequest;
import com.platform.inventory.common.error.ConflictException;
import com.platform.inventory.common.error.ResourceNotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final AuditService auditService;

    public CategoryService(CategoryRepository categoryRepository, AuditService auditService) {
        this.categoryRepository = categoryRepository;
        this.auditService = auditService;
    }

    public List<CategoryResponse> listAll() {
        return categoryRepository.findAllWithParentOrderByName()
                .stream()
                .map(CategoryResponse::from)
                .toList();
    }

    public Category getEntityOrThrow(UUID id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category", id));
    }

    @Transactional
    public CategoryResponse create(CreateCategoryRequest request) {
        String trimmedName = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCase(trimmedName)) {
            throw new ConflictException(
                    "category-name-exists",
                    "Category Already Exists",
                    "A category named '%s' already exists.".formatted(trimmedName)
            );
        }
        Category parent = request.parentId() != null ? getEntityOrThrow(request.parentId()) : null;
        Category saved = categoryRepository.save(new Category(trimmedName, parent));
        CategoryResponse response = CategoryResponse.from(saved);
        auditService.record("CATEGORY_CREATED", "CATEGORY", response.id(), null, response);
        return response;
    }
}
