package com.platform.inventory.reporting;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class DashboardDto {

    private DashboardDto() {
    }

    public record WarehouseMetric(
            UUID warehouseId,
            String warehouseCode,
            String warehouseName,
            long totalUnits,
            BigDecimal inventoryValue
    ) {
    }

    public record CategoryMetric(
            String categoryName,
            long skuCount,
            long totalUnits,
            BigDecimal inventoryValue
    ) {
    }

    public record DailySalesPoint(
            LocalDate date,
            long unitsSold,
            BigDecimal revenue
    ) {
    }

    /**
     * Core payload cached in Redis (without per-request cacheSource/queryTimeMs).
     */
    public record DashboardPayload(
            BigDecimal totalInventoryValue,
            long activeSkuCount,
            long activeWarehouseCount,
            long activeSupplierCount,
            long openPoCount,
            long openAlertsCount,
            long criticalAlertsCount,
            long lowStockBalanceCount,
            List<WarehouseMetric> warehouseBreakdown,
            List<CategoryMetric> categoryBreakdown,
            List<DailySalesPoint> recentDailySales,
            Instant computedAt
    ) {
    }

    public record DashboardSummaryResponse(
            BigDecimal totalInventoryValue,
            long activeSkuCount,
            long activeWarehouseCount,
            long activeSupplierCount,
            long openPoCount,
            long openAlertsCount,
            long criticalAlertsCount,
            long lowStockBalanceCount,
            List<WarehouseMetric> warehouseBreakdown,
            List<CategoryMetric> categoryBreakdown,
            List<DailySalesPoint> recentDailySales,
            Instant computedAt,
            String dataSource,
            long queryTimeMs
    ) {
        public static DashboardSummaryResponse from(DashboardPayload payload, String dataSource, long queryTimeMs) {
            return new DashboardSummaryResponse(
                    payload.totalInventoryValue(),
                    payload.activeSkuCount(),
                    payload.activeWarehouseCount(),
                    payload.activeSupplierCount(),
                    payload.openPoCount(),
                    payload.openAlertsCount(),
                    payload.criticalAlertsCount(),
                    payload.lowStockBalanceCount(),
                    payload.warehouseBreakdown(),
                    payload.categoryBreakdown(),
                    payload.recentDailySales(),
                    payload.computedAt(),
                    dataSource,
                    queryTimeMs
            );
        }
    }
}
