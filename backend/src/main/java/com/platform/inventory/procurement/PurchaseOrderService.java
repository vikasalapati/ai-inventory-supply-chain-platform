package com.platform.inventory.procurement;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.auth.AuthPrincipal;
import com.platform.inventory.catalog.Product;
import com.platform.inventory.catalog.ProductService;
import com.platform.inventory.common.cache.DashboardChangedEvent;
import com.platform.inventory.common.error.ApiException;
import com.platform.inventory.common.error.ResourceNotFoundException;
import com.platform.inventory.common.web.PageResponse;
import com.platform.inventory.inventory.MovementType;
import com.platform.inventory.inventory.StockLedgerService;
import com.platform.inventory.procurement.PurchaseOrderDto.CreatePoItemRequest;
import com.platform.inventory.procurement.PurchaseOrderDto.CreatePurchaseOrderRequest;
import com.platform.inventory.procurement.PurchaseOrderDto.PurchaseOrderResponse;
import com.platform.inventory.procurement.PurchaseOrderDto.ReceivePoItemRequest;
import com.platform.inventory.procurement.PurchaseOrderDto.ReceivePurchaseOrderRequest;
import com.platform.inventory.warehouse.Warehouse;
import com.platform.inventory.warehouse.WarehouseService;
import jakarta.persistence.criteria.Predicate;
import java.time.Year;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages the Purchase Order state machine:
 * DRAFT -> SUBMITTED -> PARTIALLY_RECEIVED -> RECEIVED (or DRAFT/SUBMITTED -> CANCELLED).
 */
@Service
@Transactional(readOnly = true)
public class PurchaseOrderService {

    private static final int MAX_PAGE_SIZE = 100;

    private final PurchaseOrderRepository poRepository;
    private final SupplierService supplierService;
    private final WarehouseService warehouseService;
    private final ProductService productService;
    private final StockLedgerService stockLedgerService;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    public PurchaseOrderService(
            PurchaseOrderRepository poRepository,
            SupplierService supplierService,
            WarehouseService warehouseService,
            ProductService productService,
            StockLedgerService stockLedgerService,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher) {
        this.poRepository = poRepository;
        this.supplierService = supplierService;
        this.warehouseService = warehouseService;
        this.productService = productService;
        this.stockLedgerService = stockLedgerService;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    public PageResponse<PurchaseOrderResponse> list(String status, UUID warehouseId, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<PurchaseOrder> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(
                        root.get("status"),
                        PurchaseOrderStatus.valueOf(status.trim().toUpperCase(Locale.ROOT))
                ));
            }
            if (warehouseId != null) {
                predicates.add(cb.equal(root.get("warehouse").get("id"), warehouseId));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<PurchaseOrderResponse> result = poRepository.findAll(spec, pageable).map(PurchaseOrderResponse::from);
        return PageResponse.from(result);
    }

    public PurchaseOrderResponse getById(UUID id) {
        return PurchaseOrderResponse.from(findDetailed(id));
    }

    @Transactional
    public PurchaseOrderResponse create(CreatePurchaseOrderRequest request) {
        Supplier supplier = supplierService.getEntityOrThrow(request.supplierId());
        Warehouse warehouse = warehouseService.getEntityOrThrow(request.warehouseId());

        Set<UUID> seenProductIds = new HashSet<>();
        String poNumber = "PO-%d-%04d".formatted(Year.now().getValue(), poRepository.nextPoSequence());
        PurchaseOrder po = new PurchaseOrder(
                poNumber,
                supplier,
                warehouse,
                request.expectedDeliveryDate(),
                request.notes() != null ? request.notes().trim() : null,
                currentUserId()
        );

        for (CreatePoItemRequest line : request.items()) {
            if (!seenProductIds.add(line.productId())) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "duplicate-po-item",
                        "Duplicate Line Item",
                        "Product %s appears more than once in this purchase order.".formatted(line.productId())
                );
            }
            Product product = productService.getEntityOrThrow(line.productId());
            po.addItem(new PurchaseOrderItem(po, product, line.orderedQty(), line.unitCost()));
        }

        PurchaseOrderResponse saved = PurchaseOrderResponse.from(poRepository.save(po));
        auditService.record("PO_CREATED", "PURCHASE_ORDER", saved.id(), null,
                Map.of("poNumber", saved.poNumber(), "supplier", saved.supplierCode(), "total", saved.totalAmount()));
        eventPublisher.publishEvent(new DashboardChangedEvent("po_created"));
        return saved;
    }

    @Transactional
    public PurchaseOrderResponse submit(UUID id) {
        PurchaseOrder po = findDetailed(id);
        if (po.getStatus() != PurchaseOrderStatus.DRAFT) {
            throw invalidTransition(po.getStatus(), PurchaseOrderStatus.SUBMITTED);
        }
        po.setStatus(PurchaseOrderStatus.SUBMITTED);
        auditService.record("PO_SUBMITTED", "PURCHASE_ORDER", po.getId(),
                Map.of("status", "DRAFT"), Map.of("status", "SUBMITTED", "poNumber", po.getPoNumber()));
        return PurchaseOrderResponse.from(po);
    }

    @Transactional
    public PurchaseOrderResponse cancel(UUID id) {
        PurchaseOrder po = findDetailed(id);
        if (po.getStatus() != PurchaseOrderStatus.DRAFT && po.getStatus() != PurchaseOrderStatus.SUBMITTED) {
            throw invalidTransition(po.getStatus(), PurchaseOrderStatus.CANCELLED);
        }
        String beforeStatus = po.getStatus().name();
        po.setStatus(PurchaseOrderStatus.CANCELLED);
        auditService.record("PO_CANCELLED", "PURCHASE_ORDER", po.getId(),
                Map.of("status", beforeStatus), Map.of("status", "CANCELLED", "poNumber", po.getPoNumber()));
        eventPublisher.publishEvent(new DashboardChangedEvent("po_cancelled"));
        return PurchaseOrderResponse.from(po);
    }

    @Transactional
    public PurchaseOrderResponse receive(UUID id, ReceivePurchaseOrderRequest request, String idempotencyKey) {
        PurchaseOrder po = findDetailed(id);
        if (po.getStatus() != PurchaseOrderStatus.SUBMITTED
                && po.getStatus() != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "invalid-po-transition",
                    "Cannot Receive Purchase Order",
                    "Only SUBMITTED or PARTIALLY_RECEIVED purchase orders can be received (current: %s)."
                            .formatted(po.getStatus())
            );
        }

        Map<UUID, PurchaseOrderItem> itemsByProduct = po.getItems().stream()
                .collect(Collectors.toMap(item -> item.getProduct().getId(), item -> item));

        String baseKey = (idempotencyKey != null && !idempotencyKey.isBlank()) ? idempotencyKey.trim() : null;
        String beforeStatus = po.getStatus().name();

        for (ReceivePoItemRequest line : request.items()) {
            PurchaseOrderItem poItem = itemsByProduct.get(line.productId());
            if (poItem == null) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "product-not-on-po",
                        "Product Not Found on PO",
                        "Product %s is not a line item on %s.".formatted(line.productId(), po.getPoNumber())
                );
            }
            if (line.quantity() > poItem.getRemainingQty()) {
                throw new ApiException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "over-receipt-not-allowed",
                        "Quantity Exceeds Remaining",
                        "Cannot receive %d of %s; only %d remaining on %s."
                                .formatted(line.quantity(), poItem.getProduct().getSku(), poItem.getRemainingQty(), po.getPoNumber())
                );
            }

            poItem.receive(line.quantity());
            String lineKey = baseKey != null ? baseKey + ":" + line.productId() : null;
            String reason = (request.notes() != null && !request.notes().isBlank())
                    ? "PO %s: %s".formatted(po.getPoNumber(), request.notes().trim())
                    : "Received against " + po.getPoNumber();

            stockLedgerService.recordMovement(
                    poItem.getProduct(),
                    po.getWarehouse(),
                    MovementType.RECEIPT,
                    line.quantity(),
                    "PURCHASE_ORDER",
                    po.getId(),
                    lineKey,
                    reason
            );
        }

        boolean allReceived = po.getItems().stream().allMatch(i -> i.getRemainingQty() == 0);
        po.setStatus(allReceived ? PurchaseOrderStatus.RECEIVED : PurchaseOrderStatus.PARTIALLY_RECEIVED);

        auditService.record(
                "PO_RECEIVED",
                "PURCHASE_ORDER",
                po.getId(),
                Map.of("status", beforeStatus),
                Map.of("status", po.getStatus().name(), "poNumber", po.getPoNumber())
        );
        eventPublisher.publishEvent(new DashboardChangedEvent("po_received"));
        return PurchaseOrderResponse.from(po);
    }

    private PurchaseOrder findDetailed(UUID id) {
        return poRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", id));
    }

    private ApiException invalidTransition(PurchaseOrderStatus from, PurchaseOrderStatus to) {
        return new ApiException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "invalid-po-transition",
                "Invalid PO Status Transition",
                "Cannot transition purchase order from %s to %s.".formatted(from, to)
        );
    }

    private UUID currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal principal) {
            return principal.userId();
        }
        return null;
    }
}
