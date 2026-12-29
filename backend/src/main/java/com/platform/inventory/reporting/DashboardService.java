package com.platform.inventory.reporting;

import com.platform.inventory.common.cache.DashboardChangedEvent;
import com.platform.inventory.common.cache.RedisCacheService;
import com.platform.inventory.reporting.DashboardDto.CategoryMetric;
import com.platform.inventory.reporting.DashboardDto.DailySalesPoint;
import com.platform.inventory.reporting.DashboardDto.DashboardPayload;
import com.platform.inventory.reporting.DashboardDto.DashboardSummaryResponse;
import com.platform.inventory.reporting.DashboardDto.WarehouseMetric;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Executive Dashboard analytics service using:
 * 1) JdbcTemplate SQL aggregations (cleaner and faster than JPA object graphs for GROUP BY reports)
 * 2) Redis Cache-Aside (5-minute TTL)
 * 3) AFTER_COMMIT event-driven cache invalidation (never evicts for rolled-back transactions!)
 */
@Service
public class DashboardService {

    private static final Logger log = LoggerFactory.getLogger(DashboardService.class);
    private static final String CACHE_PREFIX = "dashboard:summary:";
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    private final JdbcTemplate jdbcTemplate;
    private final RedisCacheService cacheService;

    public DashboardService(JdbcTemplate jdbcTemplate, RedisCacheService cacheService) {
        this.jdbcTemplate = jdbcTemplate;
        this.cacheService = cacheService;
    }

    public DashboardSummaryResponse getSummary(UUID warehouseId, boolean bypassCache) {
        long startNanos = System.nanoTime();
        String cacheKey = CACHE_PREFIX + (warehouseId == null ? "all" : warehouseId);

        if (!bypassCache) {
            Optional<DashboardPayload> cached = cacheService.get(cacheKey, DashboardPayload.class);
            if (cached.isPresent()) {
                long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
                return DashboardSummaryResponse.from(cached.get(), "CACHE", elapsedMs);
            }
        }

        DashboardPayload fresh = computeFromDatabase(warehouseId);
        cacheService.set(cacheKey, fresh, CACHE_TTL);
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
        return DashboardSummaryResponse.from(fresh, "DATABASE", elapsedMs);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDashboardChanged(DashboardChangedEvent event) {
        log.debug("Invalidating dashboard cache after commit: {}", event.reason());
        cacheService.evictByPrefix(CACHE_PREFIX);
    }

    private DashboardPayload computeFromDatabase(UUID warehouseId) {
        boolean filterWh = warehouseId != null;

        BigDecimal totalValue = queryDecimal(
                filterWh
                        ? """
                          SELECT COALESCE(SUM(ib.on_hand_qty * p.unit_cost), 0)
                          FROM inventory_balances ib
                          JOIN products p ON p.id = ib.product_id
                          WHERE ib.warehouse_id = ?
                          """
                        : """
                          SELECT COALESCE(SUM(ib.on_hand_qty * p.unit_cost), 0)
                          FROM inventory_balances ib
                          JOIN products p ON p.id = ib.product_id
                          """,
                filterWh ? new Object[]{warehouseId} : new Object[]{}
        );

        long activeSkus = queryCount("SELECT COUNT(*) FROM products WHERE is_active = TRUE");
        long activeWarehouses = queryCount("SELECT COUNT(*) FROM warehouses WHERE is_active = TRUE");
        long activeSuppliers = queryCount("SELECT COUNT(*) FROM suppliers WHERE is_active = TRUE");

        long openPos = queryCount(
                filterWh
                        ? "SELECT COUNT(*) FROM purchase_orders WHERE status IN ('DRAFT','SUBMITTED','PARTIALLY_RECEIVED') AND warehouse_id = ?"
                        : "SELECT COUNT(*) FROM purchase_orders WHERE status IN ('DRAFT','SUBMITTED','PARTIALLY_RECEIVED')",
                filterWh ? new Object[]{warehouseId} : new Object[]{}
        );

        long openAlerts = queryCount(
                filterWh
                        ? "SELECT COUNT(*) FROM reorder_alerts WHERE status IN ('OPEN','ACKNOWLEDGED') AND warehouse_id = ?"
                        : "SELECT COUNT(*) FROM reorder_alerts WHERE status IN ('OPEN','ACKNOWLEDGED')",
                filterWh ? new Object[]{warehouseId} : new Object[]{}
        );

        long criticalAlerts = queryCount(
                filterWh
                        ? "SELECT COUNT(*) FROM reorder_alerts WHERE status IN ('OPEN','ACKNOWLEDGED') AND severity = 'CRITICAL' AND warehouse_id = ?"
                        : "SELECT COUNT(*) FROM reorder_alerts WHERE status IN ('OPEN','ACKNOWLEDGED') AND severity = 'CRITICAL'",
                filterWh ? new Object[]{warehouseId} : new Object[]{}
        );

        long lowStockBalances = queryCount(
                filterWh
                        ? """
                          SELECT COUNT(*) FROM inventory_balances ib
                          JOIN products p ON p.id = ib.product_id
                          WHERE (ib.on_hand_qty - ib.reserved_qty) < p.safety_stock AND ib.warehouse_id = ?
                          """
                        : """
                          SELECT COUNT(*) FROM inventory_balances ib
                          JOIN products p ON p.id = ib.product_id
                          WHERE (ib.on_hand_qty - ib.reserved_qty) < p.safety_stock
                          """,
                filterWh ? new Object[]{warehouseId} : new Object[]{}
        );

        List<WarehouseMetric> warehouseBreakdown = jdbcTemplate.query(
                filterWh
                        ? """
                          SELECT w.id, w.code, w.name,
                                 COALESCE(SUM(ib.on_hand_qty), 0) AS total_units,
                                 COALESCE(SUM(ib.on_hand_qty * p.unit_cost), 0) AS total_value
                          FROM warehouses w
                          LEFT JOIN inventory_balances ib ON ib.warehouse_id = w.id
                          LEFT JOIN products p ON p.id = ib.product_id
                          WHERE w.is_active = TRUE AND w.id = ?
                          GROUP BY w.id, w.code, w.name
                          ORDER BY total_value DESC
                          """
                        : """
                          SELECT w.id, w.code, w.name,
                                 COALESCE(SUM(ib.on_hand_qty), 0) AS total_units,
                                 COALESCE(SUM(ib.on_hand_qty * p.unit_cost), 0) AS total_value
                          FROM warehouses w
                          LEFT JOIN inventory_balances ib ON ib.warehouse_id = w.id
                          LEFT JOIN products p ON p.id = ib.product_id
                          WHERE w.is_active = TRUE
                          GROUP BY w.id, w.code, w.name
                          ORDER BY total_value DESC
                          """,
                (rs, rowNum) -> new WarehouseMetric(
                        UUID.fromString(rs.getString("id")),
                        rs.getString("code"),
                        rs.getString("name"),
                        rs.getLong("total_units"),
                        rs.getBigDecimal("total_value")
                ),
                filterWh ? new Object[]{warehouseId} : new Object[]{}
        );

        List<CategoryMetric> categoryBreakdown = jdbcTemplate.query(
                filterWh
                        ? """
                          SELECT c.name AS category_name,
                                 COUNT(DISTINCT p.id) AS sku_count,
                                 COALESCE(SUM(ib.on_hand_qty), 0) AS total_units,
                                 COALESCE(SUM(ib.on_hand_qty * p.unit_cost), 0) AS total_value
                          FROM categories c
                          LEFT JOIN products p ON p.category_id = c.id AND p.is_active = TRUE
                          LEFT JOIN inventory_balances ib ON ib.product_id = p.id AND ib.warehouse_id = ?
                          GROUP BY c.name
                          ORDER BY total_value DESC
                          """
                        : """
                          SELECT c.name AS category_name,
                                 COUNT(DISTINCT p.id) AS sku_count,
                                 COALESCE(SUM(ib.on_hand_qty), 0) AS total_units,
                                 COALESCE(SUM(ib.on_hand_qty * p.unit_cost), 0) AS total_value
                          FROM categories c
                          LEFT JOIN products p ON p.category_id = c.id AND p.is_active = TRUE
                          LEFT JOIN inventory_balances ib ON ib.product_id = p.id
                          GROUP BY c.name
                          ORDER BY total_value DESC
                          """,
                (rs, rowNum) -> new CategoryMetric(
                        rs.getString("category_name"),
                        rs.getLong("sku_count"),
                        rs.getLong("total_units"),
                        rs.getBigDecimal("total_value")
                ),
                filterWh ? new Object[]{warehouseId} : new Object[]{}
        );

        LocalDate since = LocalDate.now().minusDays(30);
        List<DailySalesPoint> recentSales = jdbcTemplate.query(
                filterWh
                        ? """
                          SELECT so.order_date,
                                 COALESCE(SUM(soi.quantity), 0) AS units_sold,
                                 COALESCE(SUM(soi.quantity * soi.unit_price), 0) AS revenue
                          FROM sales_orders so
                          JOIN sales_order_items soi ON soi.sales_order_id = so.id
                          WHERE so.status = 'CONFIRMED' AND so.order_date >= ? AND so.warehouse_id = ?
                          GROUP BY so.order_date
                          ORDER BY so.order_date ASC
                          """
                        : """
                          SELECT so.order_date,
                                 COALESCE(SUM(soi.quantity), 0) AS units_sold,
                                 COALESCE(SUM(soi.quantity * soi.unit_price), 0) AS revenue
                          FROM sales_orders so
                          JOIN sales_order_items soi ON soi.sales_order_id = so.id
                          WHERE so.status = 'CONFIRMED' AND so.order_date >= ?
                          GROUP BY so.order_date
                          ORDER BY so.order_date ASC
                          """,
                (rs, rowNum) -> new DailySalesPoint(
                        rs.getDate("order_date").toLocalDate(),
                        rs.getLong("units_sold"),
                        rs.getBigDecimal("revenue")
                ),
                filterWh ? new Object[]{Date.valueOf(since), warehouseId} : new Object[]{Date.valueOf(since)}
        );

        return new DashboardPayload(
                totalValue,
                activeSkus,
                activeWarehouses,
                activeSuppliers,
                openPos,
                openAlerts,
                criticalAlerts,
                lowStockBalances,
                warehouseBreakdown,
                categoryBreakdown,
                recentSales,
                Instant.now()
        );
    }

    private BigDecimal queryDecimal(String sql, Object... args) {
        BigDecimal value = jdbcTemplate.queryForObject(sql, BigDecimal.class, args);
        return value != null ? value : BigDecimal.ZERO;
    }

    private long queryCount(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value != null ? value : 0L;
    }
}
