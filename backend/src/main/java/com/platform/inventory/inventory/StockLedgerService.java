package com.platform.inventory.inventory;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.auth.AuthPrincipal;
import com.platform.inventory.catalog.Product;
import com.platform.inventory.catalog.ProductService;
import com.platform.inventory.common.cache.DashboardChangedEvent;
import com.platform.inventory.common.error.ApiException;
import com.platform.inventory.common.error.ConflictException;
import com.platform.inventory.common.web.PageResponse;
import com.platform.inventory.inventory.StockLedgerDto.StockAdjustmentRequest;
import com.platform.inventory.inventory.StockLedgerDto.StockMovementResponse;
import com.platform.inventory.inventory.StockLedgerDto.StockTransferRequest;
import com.platform.inventory.inventory.StockLedgerDto.TransferResponse;
import com.platform.inventory.warehouse.Warehouse;
import com.platform.inventory.warehouse.WarehouseService;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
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
 * Single authoritative gatekeeper for ALL stock balance mutations.
 * Enforces:
 * 1) Append-only stock_movements ledger row for every change
 * 2) Optimistic locking (@Version) on inventory_balances
 * 3) Idempotency keys to prevent duplicate clicks/retries from double-counting
 * 4) Non-negative available stock check
 * 5) Automatic reorder alert synchronization
 */
@Service
public class StockLedgerService {

    private static final int MAX_PAGE_SIZE = 100;

    private final InventoryBalanceRepository balanceRepository;
    private final StockMovementRepository movementRepository;
    private final ProductService productService;
    private final WarehouseService warehouseService;
    private final ReorderAlertService reorderAlertService;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    public StockLedgerService(
            InventoryBalanceRepository balanceRepository,
            StockMovementRepository movementRepository,
            ProductService productService,
            WarehouseService warehouseService,
            ReorderAlertService reorderAlertService,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher) {
        this.balanceRepository = balanceRepository;
        this.movementRepository = movementRepository;
        this.productService = productService;
        this.warehouseService = warehouseService;
        this.reorderAlertService = reorderAlertService;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public PageResponse<StockMovementResponse> listMovements(
            UUID productId,
            UUID warehouseId,
            String movementType,
            int page,
            int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<StockMovement> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (productId != null) {
                predicates.add(cb.equal(root.get("product").get("id"), productId));
            }
            if (warehouseId != null) {
                predicates.add(cb.equal(root.get("warehouse").get("id"), warehouseId));
            }
            if (movementType != null && !movementType.isBlank()) {
                predicates.add(cb.equal(
                        root.get("movementType"),
                        MovementType.valueOf(movementType.trim().toUpperCase(Locale.ROOT))
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<StockMovementResponse> result = movementRepository
                .findAll(spec, pageable)
                .map(StockMovementResponse::from);
        return PageResponse.from(result);
    }

    /**
     * Core reusable ledger operation called by adjustments, transfers, PO receipts, and sales.
     */
    @Transactional
    public StockMovementResponse recordMovement(
            Product product,
            Warehouse warehouse,
            MovementType type,
            int quantityDelta,
            String referenceType,
            UUID referenceId,
            String idempotencyKey,
            String reason) {

        if (quantityDelta == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "zero-delta", "Invalid Quantity", "Quantity delta must not be zero.");
        }

        String cleanKey = normalizeIdempotencyKey(idempotencyKey);
        if (cleanKey != null && movementRepository.existsByIdempotencyKey(cleanKey)) {
            throw new ConflictException(
                    "duplicate-idempotency-key",
                    "Duplicate Request",
                    "A stock movement with Idempotency-Key '%s' has already been processed.".formatted(cleanKey)
            );
        }

        InventoryBalance balance = balanceRepository
                .findByProductIdAndWarehouseId(product.getId(), warehouse.getId())
                .orElseGet(() -> balanceRepository.save(new InventoryBalance(product, warehouse)));

        if (quantityDelta < 0 && balance.getAvailableQty() < Math.abs(quantityDelta)) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "insufficient-stock",
                    "Insufficient Available Stock",
                    "Cannot deduct %d units of %s at %s; only %d available (onHand=%d, reserved=%d)."
                            .formatted(
                                    Math.abs(quantityDelta),
                                    product.getSku(),
                                    warehouse.getCode(),
                                    balance.getAvailableQty(),
                                    balance.getOnHandQty(),
                                    balance.getReservedQty()
                            )
            );
        }

        balance.applyOnHandDelta(quantityDelta);
        // Flush so optimistic lock version conflict triggers immediately inside this boundary.
        balanceRepository.saveAndFlush(balance);

        StockMovement saved = movementRepository.save(new StockMovement(
                product,
                warehouse,
                type,
                quantityDelta,
                balance.getOnHandQty(),
                referenceType,
                referenceId,
                cleanKey,
                reason,
                currentUserId()
        ));

        reorderAlertService.syncAlert(product, warehouse, balance.getAvailableQty());
        eventPublisher.publishEvent(new DashboardChangedEvent("stock_movement:" + type.name()));
        return StockMovementResponse.from(saved);
    }

    @Transactional
    public StockMovementResponse adjust(StockAdjustmentRequest request, String idempotencyKey) {
        Product product = productService.getEntityOrThrow(request.productId());
        Warehouse warehouse = warehouseService.getEntityOrThrow(request.warehouseId());
        MovementType type = MovementType.valueOf(request.movementType());
        int delta = (type == MovementType.ADJUSTMENT_IN) ? request.quantity() : -request.quantity();

        StockMovementResponse response = recordMovement(
                product,
                warehouse,
                type,
                delta,
                "MANUAL_ADJUSTMENT",
                null,
                idempotencyKey,
                request.reason().trim()
        );
        auditService.record(
                "STOCK_ADJUSTED",
                "INVENTORY",
                response.id(),
                null,
                Map.of(
                        "sku", product.getSku(),
                        "warehouse", warehouse.getCode(),
                        "type", type.name(),
                        "delta", delta,
                        "balanceAfter", response.balanceAfter(),
                        "reason", request.reason().trim()
                )
        );
        return response;
    }

    @Transactional
    public TransferResponse transfer(StockTransferRequest request, String idempotencyKey) {
        if (request.fromWarehouseId().equals(request.toWarehouseId())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "same-warehouse-transfer",
                    "Invalid Transfer",
                    "Source and destination warehouses must be different."
            );
        }

        Product product = productService.getEntityOrThrow(request.productId());
        Warehouse fromWarehouse = warehouseService.getEntityOrThrow(request.fromWarehouseId());
        Warehouse toWarehouse = warehouseService.getEntityOrThrow(request.toWarehouseId());

        UUID transferId = UUID.randomUUID();
        String baseKey = normalizeIdempotencyKey(idempotencyKey);
        String outKey = baseKey != null ? baseKey + ":out" : null;
        String inKey = baseKey != null ? baseKey + ":in" : null;
        String note = (request.reason() != null && !request.reason().isBlank())
                ? request.reason().trim()
                : "Transfer %s -> %s".formatted(fromWarehouse.getCode(), toWarehouse.getCode());

        // Atomic single transaction: if either leg fails, BOTH roll back together.
        StockMovementResponse outbound = recordMovement(
                product, fromWarehouse, MovementType.TRANSFER_OUT, -request.quantity(),
                "TRANSFER", transferId, outKey, note
        );
        StockMovementResponse inbound = recordMovement(
                product, toWarehouse, MovementType.TRANSFER_IN, request.quantity(),
                "TRANSFER", transferId, inKey, note
        );

        auditService.record(
                "STOCK_TRANSFERRED",
                "INVENTORY",
                transferId,
                null,
                Map.of(
                        "sku", product.getSku(),
                        "from", fromWarehouse.getCode(),
                        "to", toWarehouse.getCode(),
                        "quantity", request.quantity()
                )
        );
        return new TransferResponse(transferId, outbound, inbound);
    }

    private String normalizeIdempotencyKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 110) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-idempotency-key",
                    "Invalid Idempotency-Key",
                    "Idempotency-Key must be at most 110 characters."
            );
        }
        return trimmed;
    }

    private UUID currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal principal) {
            return principal.userId();
        }
        return null;
    }
}
