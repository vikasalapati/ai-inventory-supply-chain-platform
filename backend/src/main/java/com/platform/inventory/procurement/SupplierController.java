package com.platform.inventory.procurement;

import com.platform.inventory.procurement.SupplierDto.CreateSupplierRequest;
import com.platform.inventory.procurement.SupplierDto.LinkProductSupplierRequest;
import com.platform.inventory.procurement.SupplierDto.ProductSupplierResponse;
import com.platform.inventory.procurement.SupplierDto.SupplierResponse;
import com.platform.inventory.procurement.SupplierDto.UpdateSupplierRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/suppliers")
@Tag(name = "Suppliers", description = "Supplier directory and SKU purchasing terms")
public class SupplierController {

    private final SupplierService supplierService;

    public SupplierController(SupplierService supplierService) {
        this.supplierService = supplierService;
    }

    @GetMapping
    @Operation(summary = "List suppliers")
    public List<SupplierResponse> list(@RequestParam(required = false) Boolean active) {
        return supplierService.list(active);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a supplier by ID")
    public SupplierResponse getById(@PathVariable UUID id) {
        return supplierService.getById(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT')")
    @Operation(summary = "Create a supplier")
    public ResponseEntity<SupplierResponse> create(@Valid @RequestBody CreateSupplierRequest request) {
        SupplierResponse created = supplierService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT')")
    @Operation(summary = "Update or deactivate a supplier")
    public SupplierResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateSupplierRequest request) {
        return supplierService.update(id, request);
    }

    @GetMapping("/{id}/products")
    @Operation(summary = "List products supplied by this supplier")
    public List<ProductSupplierResponse> listProducts(@PathVariable UUID id) {
        return supplierService.listProductsForSupplier(id);
    }

    @PutMapping("/{id}/products")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT')")
    @Operation(summary = "Link or update purchasing terms between a supplier and a SKU")
    public ProductSupplierResponse linkProduct(
            @PathVariable UUID id,
            @Valid @RequestBody LinkProductSupplierRequest request) {
        return supplierService.linkProduct(id, request);
    }
}
