package com.platform.inventory.procurement;

import com.platform.inventory.common.web.PageResponse;
import com.platform.inventory.procurement.PurchaseOrderDto.CreatePurchaseOrderRequest;
import com.platform.inventory.procurement.PurchaseOrderDto.PurchaseOrderResponse;
import com.platform.inventory.procurement.PurchaseOrderDto.ReceivePurchaseOrderRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/purchase-orders")
@Tag(name = "Purchase Orders", description = "Procurement lifecycle: DRAFT -> SUBMITTED -> RECEIVED")
public class PurchaseOrderController {

    private final PurchaseOrderService purchaseOrderService;

    public PurchaseOrderController(PurchaseOrderService purchaseOrderService) {
        this.purchaseOrderService = purchaseOrderService;
    }

    @GetMapping
    @Operation(summary = "List purchase orders")
    public PageResponse<PurchaseOrderResponse> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return purchaseOrderService.list(status, warehouseId, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a purchase order with line items")
    public PurchaseOrderResponse getById(@PathVariable UUID id) {
        return purchaseOrderService.getById(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT')")
    @Operation(summary = "Create a draft purchase order")
    public ResponseEntity<PurchaseOrderResponse> create(@Valid @RequestBody CreatePurchaseOrderRequest request) {
        PurchaseOrderResponse created = purchaseOrderService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT')")
    @Operation(summary = "Submit a draft purchase order to supplier")
    public PurchaseOrderResponse submit(@PathVariable UUID id) {
        return purchaseOrderService.submit(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT')")
    @Operation(summary = "Cancel a draft or submitted purchase order")
    public PurchaseOrderResponse cancel(@PathVariable UUID id) {
        return purchaseOrderService.cancel(id);
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    @Operation(summary = "Receive partial or full shipment into the stock ledger (supports Idempotency-Key)")
    public PurchaseOrderResponse receive(
            @PathVariable UUID id,
            @Valid @RequestBody ReceivePurchaseOrderRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return purchaseOrderService.receive(id, request, idempotencyKey);
    }
}
