package com.platform.inventory.catalog;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.catalog.ProductDto.CreateProductRequest;
import com.platform.inventory.catalog.ProductDto.ProductResponse;
import com.platform.inventory.catalog.ProductDto.UpdateProductRequest;
import com.platform.inventory.common.cache.DashboardChangedEvent;
import com.platform.inventory.common.error.ConflictException;
import com.platform.inventory.common.error.ResourceNotFoundException;
import com.platform.inventory.common.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProductService {

    private static final int MAX_PAGE_SIZE = 100;
    // Allowlist sort properties so user input can never trigger unexpected JPQL property errors.
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("sku", "name", "unitCost", "sellingPrice", "createdAt", "updatedAt");

    private final ProductRepository productRepository;
    private final CategoryService categoryService;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    public ProductService(
            ProductRepository productRepository,
            CategoryService categoryService,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher) {
        this.productRepository = productRepository;
        this.categoryService = categoryService;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    public PageResponse<ProductResponse> list(
            String search,
            UUID categoryId,
            Boolean active,
            int page,
            int size,
            String sortBy,
            String direction) {

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String safeSortField = ALLOWED_SORT_FIELDS.contains(sortBy) ? sortBy : "updatedAt";
        Sort.Direction sortDirection = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(sortDirection, safeSortField));

        // Build only the WHERE predicates actually requested (avoids PostgreSQL untyped-null errors
        // like lower(bytea) and lets PostgreSQL pick cleaner indexes).
        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("sku")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<ProductResponse> result = productRepository
                .findAll(spec, pageable)
                .map(ProductResponse::from);
        return PageResponse.from(result);
    }

    public ProductResponse getById(UUID id) {
        Product product = productRepository.findByIdWithCategory(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));
        ProductResponse before = ProductResponse.from(product);
        ProductResponse after = ProductResponse.from(product);
        auditService.record("PRODUCT_UPDATED", "PRODUCT", id, before, after);
        eventPublisher.publishEvent(new DashboardChangedEvent("product_updated"));
        return after;
    }

    public Product getEntityOrThrow(UUID id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));
    }

    @Transactional
    public ProductResponse create(CreateProductRequest request) {
        String normalizedSku = request.sku().trim().toUpperCase(Locale.ROOT);
        if (productRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw new ConflictException(
                    "sku-already-exists",
                    "Duplicate SKU",
                    "A product with SKU '%s' already exists.".formatted(normalizedSku)
            );
        }
        Category category = categoryService.getEntityOrThrow(request.categoryId());
        Product product = new Product(
                normalizedSku,
                request.name().trim(),
                request.description() != null ? request.description().trim() : null,
                category,
                request.unitOfMeasure().trim().toUpperCase(Locale.ROOT),
                request.unitCost(),
                request.sellingPrice(),
                request.safetyStock(),
                request.defaultReorderQty()
        );
        ProductResponse saved = ProductResponse.from(productRepository.save(product));
        auditService.record("PRODUCT_CREATED", "PRODUCT", saved.id(), null, saved);
        eventPublisher.publishEvent(new DashboardChangedEvent("product_created"));
        return saved;
    }

    @Transactional
    public ProductResponse update(UUID id, UpdateProductRequest request) {
        Product product = productRepository.findByIdWithCategory(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));
        ProductResponse before = ProductResponse.from(product);

        if (request.name() != null && !request.name().isBlank()) {
            product.setName(request.name().trim());
        }
        if (request.description() != null) {
            product.setDescription(request.description().trim());
        }
        if (request.categoryId() != null) {
            product.setCategory(categoryService.getEntityOrThrow(request.categoryId()));
        }
        if (request.unitOfMeasure() != null && !request.unitOfMeasure().isBlank()) {
            product.setUnitOfMeasure(request.unitOfMeasure().trim().toUpperCase(Locale.ROOT));
        }
        if (request.unitCost() != null) {
            product.setUnitCost(request.unitCost());
        }
        if (request.sellingPrice() != null) {
            product.setSellingPrice(request.sellingPrice());
        }
        if (request.safetyStock() != null) {
            product.setSafetyStock(request.safetyStock());
        }
        if (request.defaultReorderQty() != null) {
            product.setDefaultReorderQty(request.defaultReorderQty());
        }
        if (request.active() != null) {
            product.setActive(request.active());
        }
        ProductResponse after = ProductResponse.from(product);
        auditService.record("PRODUCT_UPDATED", "PRODUCT", id, before, after);
        eventPublisher.publishEvent(new DashboardChangedEvent("product_updated"));
        return after;
    }
}
