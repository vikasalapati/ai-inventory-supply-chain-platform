package com.platform.inventory.reporting;

import com.platform.inventory.reporting.DashboardDto.DashboardSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard & Analytics", description = "Redis-cached executive KPIs and chart series")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    @Operation(summary = "Get cached KPI summary and chart datasets (reports CACHE vs DATABASE source)")
    public DashboardSummaryResponse getSummary(
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(defaultValue = "false") boolean bypassCache) {
        return dashboardService.getSummary(warehouseId, bypassCache);
    }
}
