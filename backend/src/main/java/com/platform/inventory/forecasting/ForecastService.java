package com.platform.inventory.forecasting;

import com.platform.inventory.catalog.Product;
import com.platform.inventory.catalog.ProductService;
import com.platform.inventory.common.cache.RedisCacheService;
import com.platform.inventory.forecasting.ForecastDto.AiAnomalyRequest;
import com.platform.inventory.forecasting.ForecastDto.AiAnomalyResponse;
import com.platform.inventory.forecasting.ForecastDto.AiForecastRequest;
import com.platform.inventory.forecasting.ForecastDto.AiForecastResponse;
import com.platform.inventory.forecasting.ForecastDto.AiHistoryPoint;
import com.platform.inventory.forecasting.ForecastDto.AnomalyResponse;
import com.platform.inventory.forecasting.ForecastDto.ForecastPointDto;
import com.platform.inventory.forecasting.ForecastDto.ForecastResponse;
import com.platform.inventory.forecasting.ForecastDto.HistoryPoint;
import com.platform.inventory.inventory.InventoryBalance;
import com.platform.inventory.inventory.InventoryBalanceRepository;
import com.platform.inventory.warehouse.Warehouse;
import com.platform.inventory.warehouse.WarehouseService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates Cache-Aside + Persistence + FastAPI AI invocation + Graceful Degradation.
 * If the Python AI service is offline, users NEVER see a 500 error — we fall back cleanly
 * to the last stored forecast OR a built-in 7-day moving average baseline.
 */
@Service
public class ForecastService {

    private static final Logger log = LoggerFactory.getLogger(ForecastService.class);
    private static final String CACHE_PREFIX = "forecast:";
    private static final Duration CACHE_TTL = Duration.ofHours(1);
    private static final Duration DB_FRESHNESS = Duration.ofHours(24);
    private static final int DEFAULT_LEAD_TIME_DAYS = 7;

    private final JdbcTemplate jdbcTemplate;
    private final RedisCacheService cacheService;
    private final AiServiceClient aiServiceClient;
    private final DemandForecastRepository forecastRepository;
    private final DemandAnomalyRepository anomalyRepository;
    private final InventoryBalanceRepository balanceRepository;
    private final ProductService productService;
    private final WarehouseService warehouseService;

    public ForecastService(
            JdbcTemplate jdbcTemplate,
            RedisCacheService cacheService,
            AiServiceClient aiServiceClient,
            DemandForecastRepository forecastRepository,
            DemandAnomalyRepository anomalyRepository,
            InventoryBalanceRepository balanceRepository,
            ProductService productService,
            WarehouseService warehouseService) {
        this.jdbcTemplate = jdbcTemplate;
        this.cacheService = cacheService;
        this.aiServiceClient = aiServiceClient;
        this.forecastRepository = forecastRepository;
        this.anomalyRepository = anomalyRepository;
        this.balanceRepository = balanceRepository;
        this.productService = productService;
        this.warehouseService = warehouseService;
    }

    public ForecastResponse getForecast(UUID productId, UUID warehouseId, int horizonDays) {
        int safeHorizon = Math.min(Math.max(horizonDays, 7), 90);
        String cacheKey = cacheKey(productId, warehouseId, safeHorizon);

        Optional<ForecastResponse> cached = cacheService.get(cacheKey, ForecastResponse.class);
        if (cached.isPresent()) {
            return withSource(cached.get(), "CACHE");
        }

        // Check PostgreSQL for a recent persisted forecast (< 24h old covering requested horizon)
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        List<DemandForecast> stored = forecastRepository
                .findByProductIdAndWarehouseIdAndForecastDateGreaterThanEqualOrderByForecastDateAsc(
                        productId, warehouseId, tomorrow);

        if (stored.size() >= safeHorizon) {
            Instant generatedAt = stored.get(0).getGeneratedAt();
            if (generatedAt.isAfter(Instant.now().minus(DB_FRESHNESS))) {
                Product product = productService.getEntityOrThrow(productId);
                Warehouse warehouse = warehouseService.getEntityOrThrow(warehouseId);
                List<HistoryPoint> history = loadDailyHistory(productId, warehouseId);
                ForecastResponse dbResp = assembleResponse(
                        product, warehouse, safeHorizon, history,
                        stored.subList(0, safeHorizon).stream()
                                .map(df -> new ForecastPointDto(df.getForecastDate(), df.getPredictedQty(), df.getLowerBound(), df.getUpperBound()))
                                .toList(),
                        stored.get(0).getModelName(),
                        stored.get(0).getModelVersion(),
                        stored.get(0).getConfidenceLevel(),
                        stored.get(0).getMae(),
                        stored.get(0).getRecommendedSafety(),
                        "DB",
                        false,
                        stored.get(0).getNotes(),
                        generatedAt
                );
                cacheService.set(cacheKey, dbResp, CACHE_TTL);
                return dbResp;
            }
        }

        return generateLive(productId, warehouseId, safeHorizon);
    }

    @Transactional
    public ForecastResponse generateLive(UUID productId, UUID warehouseId, int horizonDays) {
        int safeHorizon = Math.min(Math.max(horizonDays, 7), 90);
        Product product = productService.getEntityOrThrow(productId);
        Warehouse warehouse = warehouseService.getEntityOrThrow(warehouseId);
        List<HistoryPoint> history = loadDailyHistory(productId, warehouseId);
        int leadTime = lookupLeadTimeDays(productId);

        List<AiHistoryPoint> aiHistory = history.stream()
                .map(h -> new AiHistoryPoint(h.date(), h.quantity().doubleValue()))
                .toList();

        try {
            AiForecastResponse aiResp = aiServiceClient.requestForecast(new AiForecastRequest(
                    productId.toString(),
                    warehouseId.toString(),
                    product.getSku(),
                    safeHorizon,
                    leadTime,
                    aiHistory
            ));
            if (aiResp == null || aiResp.points() == null || aiResp.points().isEmpty()) {
                throw new IllegalStateException("AI service returned empty forecast payload.");
            }

            Instant now = Instant.now();
            BigDecimal mae = aiResp.mae() != null ? BigDecimal.valueOf(aiResp.mae()).setScale(2, RoundingMode.HALF_UP) : null;
            List<ForecastPointDto> points = new ArrayList<>();

            for (ForecastDto.AiForecastPoint pt : aiResp.points()) {
                BigDecimal pred = BigDecimal.valueOf(pt.predictedQty()).setScale(2, RoundingMode.HALF_UP);
                BigDecimal lo = BigDecimal.valueOf(pt.lowerBound()).setScale(2, RoundingMode.HALF_UP);
                BigDecimal hi = BigDecimal.valueOf(pt.upperBound()).setScale(2, RoundingMode.HALF_UP);
                points.add(new ForecastPointDto(pt.date(), pred, lo, hi));

                DemandForecast entity = forecastRepository
                        .findByProductIdAndWarehouseIdAndForecastDate(productId, warehouseId, pt.date())
                        .orElse(null);
                if (entity == null) {
                    forecastRepository.save(new DemandForecast(
                            product, warehouse, pt.date(), pred, lo, hi,
                            aiResp.modelName(), aiResp.modelVersion(), aiResp.confidenceLevel(),
                            mae, aiResp.recommendedSafetyStock(), aiResp.notes(), now
                    ));
                } else {
                    entity.overwrite(pred, lo, hi, aiResp.modelName(), aiResp.modelVersion(),
                            aiResp.confidenceLevel(), mae, aiResp.recommendedSafetyStock(), aiResp.notes(), now);
                }
            }

            // Refresh detected demand anomalies alongside forecast
            runAnomalyDetectionSafe(product, warehouse, aiHistory, now);

            ForecastResponse response = assembleResponse(
                    product, warehouse, safeHorizon, history, points,
                    aiResp.modelName(), aiResp.modelVersion(), aiResp.confidenceLevel(),
                    mae, aiResp.recommendedSafetyStock(), "LIVE_AI", false, aiResp.notes(), now
            );
            cacheService.evictByPrefix(CACHE_PREFIX + productId + ":" + warehouseId + ":");
            cacheService.set(cacheKey(productId, warehouseId, safeHorizon), response, CACHE_TTL);
            return response;

        } catch (Exception ex) {
            log.warn("AI service unavailable for {}/{}: {}. Falling back gracefully.",
                    product.getSku(), warehouse.getCode(), ex.getMessage());
            return buildGracefulFallback(product, warehouse, safeHorizon, history, ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<AnomalyResponse> listAnomalies(UUID warehouseId) {
        List<DemandAnomaly> list = (warehouseId == null)
                ? anomalyRepository.findTop50ByOrderByAnomalyDateDesc()
                : anomalyRepository.findTop50ByWarehouseIdOrderByAnomalyDateDesc(warehouseId);
        return list.stream().map(AnomalyResponse::from).toList();
    }

    private void runAnomalyDetectionSafe(Product product, Warehouse warehouse, List<AiHistoryPoint> aiHistory, Instant now) {
        try {
            AiAnomalyResponse resp = aiServiceClient.detectAnomalies(
                    new AiAnomalyRequest(product.getId().toString(), warehouse.getId().toString(), aiHistory)
            );
            if (resp == null || resp.anomalies() == null) {
                return;
            }
            for (ForecastDto.AiAnomalyPoint a : resp.anomalies()) {
                BigDecimal actual = BigDecimal.valueOf(a.actualQty()).setScale(2, RoundingMode.HALF_UP);
                BigDecimal expected = BigDecimal.valueOf(a.expectedQty()).setScale(2, RoundingMode.HALF_UP);
                BigDecimal score = BigDecimal.valueOf(a.score()).setScale(2, RoundingMode.HALF_UP);
                DemandAnomaly entity = anomalyRepository
                        .findByProductIdAndWarehouseIdAndAnomalyDate(product.getId(), warehouse.getId(), a.date())
                        .orElse(null);
                if (entity == null) {
                    anomalyRepository.save(new DemandAnomaly(
                            product, warehouse, a.date(), actual, expected, score, a.severity(), a.explanation(), now
                    ));
                } else {
                    entity.update(actual, expected, score, a.severity(), a.explanation(), now);
                }
            }
        } catch (Exception ex) {
            log.warn("Anomaly check failed (non-fatal): {}", ex.getMessage());
        }
    }

    private ForecastResponse buildGracefulFallback(
            Product product, Warehouse warehouse, int horizonDays, List<HistoryPoint> history, String errorMsg) {
        // 1) Prefer last stored forecast in DB (stale=true)
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        List<DemandForecast> stored = forecastRepository
                .findByProductIdAndWarehouseIdAndForecastDateGreaterThanEqualOrderByForecastDateAsc(
                        product.getId(), warehouse.getId(), tomorrow);
        if (!stored.isEmpty()) {
            List<ForecastPointDto> pts = stored.stream()
                    .limit(horizonDays)
                    .map(df -> new ForecastPointDto(df.getForecastDate(), df.getPredictedQty(), df.getLowerBound(), df.getUpperBound()))
                    .toList();
            return assembleResponse(
                    product, warehouse, horizonDays, history, pts,
                    stored.get(0).getModelName(), stored.get(0).getModelVersion(),
                    stored.get(0).getConfidenceLevel(), stored.get(0).getMae(),
                    stored.get(0).getRecommendedSafety(), "FALLBACK_DB", true,
                    "AI service unavailable (%s) — showing last stored forecast.".formatted(errorMsg),
                    stored.get(0).getGeneratedAt()
            );
        }

        // 2) Otherwise compute simple 7-day moving average directly in Java so UI stays helpful
        List<HistoryPoint> tail = history.size() > 7 ? history.subList(history.size() - 7, history.size()) : history;
        BigDecimal avg = tail.isEmpty()
                ? BigDecimal.ZERO
                : tail.stream().map(HistoryPoint::quantity).reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(tail.size()), 2, RoundingMode.HALF_UP);
        BigDecimal lo = avg.multiply(new BigDecimal("0.65")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal hi = avg.multiply(new BigDecimal("1.35")).setScale(2, RoundingMode.HALF_UP);

        List<ForecastPointDto> pts = new ArrayList<>();
        for (int i = 1; i <= horizonDays; i++) {
            pts.add(new ForecastPointDto(LocalDate.now().plusDays(i), avg, lo, hi));
        }
        return assembleResponse(
                product, warehouse, horizonDays, history, pts,
                "java_moving_average_fallback", "fallback-1.0", "LOW", null,
                product.getSafetyStock(), "FALLBACK_BASELINE", true,
                "AI service is offline — showing built-in 7-day moving average fallback.",
                Instant.now()
        );
    }

    private ForecastResponse assembleResponse(
            Product product,
            Warehouse warehouse,
            int horizonDays,
            List<HistoryPoint> fullHistory,
            List<ForecastPointDto> points,
            String modelName,
            String modelVersion,
            String confidence,
            BigDecimal mae,
            int recommendedSafety,
            String source,
            boolean stale,
            String notes,
            Instant generatedAt) {

        int available = balanceRepository
                .findByProductIdAndWarehouseId(product.getId(), warehouse.getId())
                .map(InventoryBalance::getAvailableQty)
                .orElse(0);

        BigDecimal avgDailyPredicted = points.isEmpty()
                ? BigDecimal.ZERO
                : points.stream().map(ForecastPointDto::predictedQty).reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(points.size()), 2, RoundingMode.HALF_UP);

        int leadTime = lookupLeadTimeDays(product.getId());
        int reorderPoint = avgDailyPredicted.multiply(BigDecimal.valueOf(leadTime))
                .add(BigDecimal.valueOf(recommendedSafety))
                .setScale(0, RoundingMode.CEILING)
                .intValue();

        BigDecimal daysOfSupply = avgDailyPredicted.compareTo(BigDecimal.ZERO) > 0
                ? BigDecimal.valueOf(available).divide(avgDailyPredicted, 1, RoundingMode.HALF_UP)
                : null;

        List<HistoryPoint> recentHistory = fullHistory.size() > 45
                ? fullHistory.subList(fullHistory.size() - 45, fullHistory.size())
                : fullHistory;

        return new ForecastResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                warehouse.getId(),
                warehouse.getCode(),
                horizonDays,
                available,
                product.getSafetyStock(),
                recommendedSafety,
                reorderPoint,
                daysOfSupply,
                modelName,
                modelVersion,
                confidence,
                mae,
                source,
                stale,
                notes,
                generatedAt,
                recentHistory,
                points
        );
    }

    private List<HistoryPoint> loadDailyHistory(UUID productId, UUID warehouseId) {
        return jdbcTemplate.query(
                """
                SELECT so.order_date, COALESCE(SUM(soi.quantity), 0) AS qty
                FROM sales_orders so
                JOIN sales_order_items soi ON soi.sales_order_id = so.id
                WHERE so.status = 'CONFIRMED'
                  AND soi.product_id = ?
                  AND so.warehouse_id = ?
                GROUP BY so.order_date
                ORDER BY so.order_date ASC
                """,
                (rs, rowNum) -> new HistoryPoint(
                        rs.getDate("order_date").toLocalDate(),
                        rs.getBigDecimal("qty")
                ),
                productId,
                warehouseId
        );
    }

    private int lookupLeadTimeDays(UUID productId) {
        List<Integer> values = jdbcTemplate.query(
                """
                SELECT lead_time_days FROM product_suppliers
                WHERE product_id = ?
                ORDER BY is_preferred DESC, lead_time_days ASC
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getInt("lead_time_days"),
                productId
        );
        return values.isEmpty() ? DEFAULT_LEAD_TIME_DAYS : values.get(0);
    }

    private ForecastResponse withSource(ForecastResponse resp, String source) {
        return new ForecastResponse(
                resp.productId(), resp.sku(), resp.productName(), resp.warehouseId(), resp.warehouseCode(),
                resp.horizonDays(), resp.currentAvailableQty(), resp.currentSafetyStock(),
                resp.recommendedSafetyStock(), resp.recommendedReorderPoint(), resp.daysOfSupplyRemaining(),
                resp.modelName(), resp.modelVersion(), resp.confidenceLevel(), resp.mae(),
                source, resp.stale(), resp.notes(), resp.generatedAt(), resp.recentHistory(), resp.points()
        );
    }

    private String cacheKey(UUID productId, UUID warehouseId, int horizonDays) {
        return CACHE_PREFIX + productId + ":" + warehouseId + ":" + horizonDays;
    }
}
