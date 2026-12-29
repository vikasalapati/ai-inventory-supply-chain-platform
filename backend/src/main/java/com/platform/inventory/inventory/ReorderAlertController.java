package com.platform.inventory.inventory;

import com.platform.inventory.common.web.PageResponse;
import com.platform.inventory.inventory.ReorderAlertDto.ReorderAlertResponse;
import com.platform.inventory.inventory.ReorderAlertDto.UpdateAlertStatusRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/alerts")
@Tag(name = "Reorder Alerts", description = "Automated low-stock and stockout alerts")
public class ReorderAlertController {

    private final ReorderAlertService reorderAlertService;

    public ReorderAlertController(ReorderAlertService reorderAlertService) {
        this.reorderAlertService = reorderAlertService;
    }

    @GetMapping
    @Operation(summary = "List reorder alerts")
    public PageResponse<ReorderAlertResponse> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) String severity,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reorderAlertService.list(status, warehouseId, severity, page, size);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT')")
    @Operation(summary = "Acknowledge or resolve a reorder alert")
    public ReorderAlertResponse updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAlertStatusRequest request) {
        return reorderAlertService.updateStatus(id, request.status());
    }
}
