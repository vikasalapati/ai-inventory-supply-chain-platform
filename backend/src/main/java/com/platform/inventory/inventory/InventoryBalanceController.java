package com.platform.inventory.inventory;

import com.platform.inventory.common.web.PageResponse;
import com.platform.inventory.inventory.InventoryBalanceDto.InventoryBalanceResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory/balances")
@Tag(name = "Inventory Balances", description = "Read-only stock snapshots (mutations arrive via ledger in Milestone 4)")
public class InventoryBalanceController {

    private final InventoryBalanceService inventoryBalanceService;

    public InventoryBalanceController(InventoryBalanceService inventoryBalanceService) {
        this.inventoryBalanceService = inventoryBalanceService;
    }

    @GetMapping
    @Operation(summary = "List stock balances per SKU and warehouse")
    public PageResponse<InventoryBalanceResponse> list(
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) UUID productId,
            @RequestParam(defaultValue = "false") boolean lowStockOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return inventoryBalanceService.list(warehouseId, productId, lowStockOnly, page, size);
    }
}
