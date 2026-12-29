package com.platform.inventory.inventory;

import com.platform.inventory.common.web.PageResponse;
import com.platform.inventory.inventory.StockLedgerDto.StockAdjustmentRequest;
import com.platform.inventory.inventory.StockLedgerDto.StockMovementResponse;
import com.platform.inventory.inventory.StockLedgerDto.StockTransferRequest;
import com.platform.inventory.inventory.StockLedgerDto.TransferResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory")
@Tag(name = "Inventory Ledger", description = "Immutable stock movements, adjustments, and atomic warehouse transfers")
public class StockMovementController {

    private final StockLedgerService stockLedgerService;

    public StockMovementController(StockLedgerService stockLedgerService) {
        this.stockLedgerService = stockLedgerService;
    }

    @GetMapping("/movements")
    @Operation(summary = "List immutable stock movement ledger entries")
    public PageResponse<StockMovementResponse> listMovements(
            @RequestParam(required = false) UUID productId,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) String movementType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return stockLedgerService.listMovements(productId, warehouseId, movementType, page, size);
    }

    @PostMapping("/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    @Operation(summary = "Post a manual stock adjustment (requires reason; supports Idempotency-Key)")
    public StockMovementResponse adjust(
            @Valid @RequestBody StockAdjustmentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return stockLedgerService.adjust(request, idempotencyKey);
    }

    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    @Operation(summary = "Atomically transfer stock between two warehouses (supports Idempotency-Key)")
    public TransferResponse transfer(
            @Valid @RequestBody StockTransferRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return stockLedgerService.transfer(request, idempotencyKey);
    }
}
