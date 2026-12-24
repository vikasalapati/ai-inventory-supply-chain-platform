package com.platform.inventory.procurement;

import com.platform.inventory.catalog.Product;
import com.platform.inventory.catalog.ProductService;
import com.platform.inventory.common.error.ConflictException;
import com.platform.inventory.common.error.ResourceNotFoundException;
import com.platform.inventory.procurement.SupplierDto.CreateSupplierRequest;
import com.platform.inventory.procurement.SupplierDto.LinkProductSupplierRequest;
import com.platform.inventory.procurement.SupplierDto.ProductSupplierResponse;
import com.platform.inventory.procurement.SupplierDto.SupplierResponse;
import com.platform.inventory.procurement.SupplierDto.UpdateSupplierRequest;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SupplierService {

    private final SupplierRepository supplierRepository;
    private final ProductSupplierRepository productSupplierRepository;
    private final ProductService productService;

    public SupplierService(
            SupplierRepository supplierRepository,
            ProductSupplierRepository productSupplierRepository,
            ProductService productService) {
        this.supplierRepository = supplierRepository;
        this.productSupplierRepository = productSupplierRepository;
        this.productService = productService;
    }

    public List<SupplierResponse> list(Boolean active) {
        List<Supplier> suppliers = (active == null)
                ? supplierRepository.findAllByOrderByCodeAsc()
                : supplierRepository.findByActiveOrderByCodeAsc(active);
        return suppliers.stream().map(SupplierResponse::from).toList();
    }

    public SupplierResponse getById(UUID id) {
        return SupplierResponse.from(getEntityOrThrow(id));
    }

    public Supplier getEntityOrThrow(UUID id) {
        return supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier", id));
    }

    public List<ProductSupplierResponse> listProductsForSupplier(UUID supplierId) {
        getEntityOrThrow(supplierId);
        return productSupplierRepository.findBySupplierIdWithDetails(supplierId)
                .stream()
                .map(ProductSupplierResponse::from)
                .toList();
    }

    @Transactional
    public SupplierResponse create(CreateSupplierRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (supplierRepository.existsByCodeIgnoreCase(code)) {
            throw new ConflictException(
                    "supplier-code-exists",
                    "Duplicate Supplier Code",
                    "A supplier with code '%s' already exists.".formatted(code)
            );
        }
        Supplier supplier = new Supplier(
                code,
                request.name().trim(),
                request.contactEmail() != null ? request.contactEmail().trim() : null,
                request.phone() != null ? request.phone().trim() : null,
                request.defaultLeadTimeDays()
        );
        return SupplierResponse.from(supplierRepository.save(supplier));
    }

    @Transactional
    public SupplierResponse update(UUID id, UpdateSupplierRequest request) {
        Supplier supplier = getEntityOrThrow(id);
        if (request.name() != null && !request.name().isBlank()) {
            supplier.setName(request.name().trim());
        }
        if (request.contactEmail() != null) {
            supplier.setContactEmail(request.contactEmail().trim());
        }
        if (request.phone() != null) {
            supplier.setPhone(request.phone().trim());
        }
        if (request.defaultLeadTimeDays() != null) {
            supplier.setDefaultLeadTimeDays(request.defaultLeadTimeDays());
        }
        if (request.active() != null) {
            supplier.setActive(request.active());
        }
        return SupplierResponse.from(supplier);
    }

    /**
     * Upserts the purchasing relationship between a supplier and a product (PUT semantics).
     */
    @Transactional
    public ProductSupplierResponse linkProduct(UUID supplierId, LinkProductSupplierRequest request) {
        Supplier supplier = getEntityOrThrow(supplierId);
        Product product = productService.getEntityOrThrow(request.productId());

        ProductSupplier link = productSupplierRepository
                .findByProductIdAndSupplierId(product.getId(), supplier.getId())
                .map(existing -> {
                    existing.setSupplierUnitCost(request.supplierUnitCost());
                    existing.setLeadTimeDays(request.leadTimeDays());
                    existing.setMinOrderQty(request.minOrderQty());
                    existing.setPreferred(request.preferred());
                    return existing;
                })
                .orElseGet(() -> productSupplierRepository.save(new ProductSupplier(
                        product,
                        supplier,
                        request.supplierUnitCost(),
                        request.leadTimeDays(),
                        request.minOrderQty(),
                        request.preferred()
                )));

        return ProductSupplierResponse.from(link);
    }
}
