package com.platform.inventory.sales;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.auth.AuthPrincipal;
import com.platform.inventory.catalog.Product;
import com.platform.inventory.catalog.ProductRepository;
import com.platform.inventory.catalog.ProductService;
import com.platform.inventory.common.cache.DashboardChangedEvent;
import com.platform.inventory.common.error.ApiException;
import com.platform.inventory.common.web.PageResponse;
import com.platform.inventory.inventory.MovementType;
import com.platform.inventory.inventory.StockLedgerService;
import com.platform.inventory.sales.SalesOrderDto.CreateSaleItemRequest;
import com.platform.inventory.sales.SalesOrderDto.CreateSalesOrderRequest;
import com.platform.inventory.sales.SalesOrderDto.CsvImportResult;
import com.platform.inventory.sales.SalesOrderDto.SalesOrderResponse;
import com.platform.inventory.warehouse.Warehouse;
import com.platform.inventory.warehouse.WarehouseRepository;
import com.platform.inventory.warehouse.WarehouseService;
import jakarta.persistence.criteria.Predicate;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.Year;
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
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional(readOnly = true)
public class SalesOrderService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_IMPORT_ROWS = 5_000;
    private static final long MAX_IMPORT_BYTES = 2L * 1024L * 1024L;

    private final SalesOrderRepository salesOrderRepository;
    private final ProductService productService;
    private final ProductRepository productRepository;
    private final WarehouseService warehouseService;
    private final WarehouseRepository warehouseRepository;
    private final StockLedgerService stockLedgerService;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    public SalesOrderService(
            SalesOrderRepository salesOrderRepository,
            ProductService productService,
            ProductRepository productRepository,
            WarehouseService warehouseService,
            WarehouseRepository warehouseRepository,
            StockLedgerService stockLedgerService,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher) {
        this.salesOrderRepository = salesOrderRepository;
        this.productService = productService;
        this.productRepository = productRepository;
        this.warehouseService = warehouseService;
        this.warehouseRepository = warehouseRepository;
        this.stockLedgerService = stockLedgerService;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    public PageResponse<SalesOrderResponse> list(UUID warehouseId, String source, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "orderDate", "createdAt"));

        Specification<SalesOrder> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (warehouseId != null) {
                predicates.add(cb.equal(root.get("warehouse").get("id"), warehouseId));
            }
            if (source != null && !source.isBlank()) {
                predicates.add(cb.equal(root.get("source"), source.trim().toUpperCase(Locale.ROOT)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<SalesOrderResponse> result = salesOrderRepository.findAll(spec, pageable).map(SalesOrderResponse::from);
        return PageResponse.from(result);
    }

    @Transactional
    public SalesOrderResponse createLiveSale(CreateSalesOrderRequest request, String idempotencyKey) {
        Warehouse warehouse = warehouseService.getEntityOrThrow(request.warehouseId());
        String orderNumber = "SO-%d-%05d".formatted(Year.now().getValue(), salesOrderRepository.nextOrderSequence());
        LocalDate orderDate = request.orderDate() != null ? request.orderDate() : LocalDate.now();

        SalesOrder order = salesOrderRepository.save(new SalesOrder(
                orderNumber,
                warehouse,
                "LIVE",
                orderDate,
                request.notes() != null ? request.notes().trim() : null,
                currentUserId()
        ));

        String baseKey = (idempotencyKey != null && !idempotencyKey.isBlank()) ? idempotencyKey.trim() : null;
        int lineIdx = 0;
        for (CreateSaleItemRequest line : request.items()) {
            Product product = productService.getEntityOrThrow(line.productId());
            BigDecimal price = line.unitPrice() != null ? line.unitPrice() : product.getSellingPrice();
            order.addItem(new SalesOrderItem(order, product, line.quantity(), price));

            String lineKey = baseKey != null ? baseKey + ":" + lineIdx : null;
            stockLedgerService.recordMovement(
                    product,
                    warehouse,
                    MovementType.SALE,
                    -line.quantity(),
                    "SALES_ORDER",
                    order.getId(),
                    lineKey,
                    "Sale " + orderNumber
            );
            lineIdx++;
        }

        SalesOrderResponse saved = SalesOrderResponse.from(salesOrderRepository.save(order));
        auditService.record("SALES_ORDER_CREATED", "SALES_ORDER", saved.id(), null,
                Map.of("orderNumber", saved.orderNumber(), "warehouse", saved.warehouseCode(), "total", saved.totalAmount()));
        return saved;
    }

    /**
     * Imports historical daily sales from CSV (format: order_date,sku,warehouse_code,quantity,unit_price).
     * Marks rows as HISTORICAL_IMPORT so demand history loads cleanly for AI forecasting without
     * mutating current live stock balances.
     */
    @Transactional
    public CsvImportResult importHistoricalCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "empty-file", "Empty Upload", "Please upload a non-empty CSV file.");
        }
        if (file.getSize() > MAX_IMPORT_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "file-too-large", "File Too Large", "CSV files must be 2 MB or smaller.");
        }
        String originalName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (!originalName.endsWith(".csv")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid-file-type", "Invalid File Type", "Only .csv files are accepted.");
        }

        int imported = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            int lineNum = 0;
            while ((line = reader.readLine()) != null) {
                lineNum++;
                if (lineNum > MAX_IMPORT_ROWS + 1) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "too-many-rows", "Row Limit Exceeded",
                            "Maximum %d data rows allowed per import.".formatted(MAX_IMPORT_ROWS));
                }
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                if (lineNum == 1 && trimmed.toLowerCase(Locale.ROOT).startsWith("order_date")) {
                    continue;
                }
                String[] parts = trimmed.split(",", -1);
                if (parts.length < 4) {
                    skipped++;
                    recordRowError(errors, lineNum, "Expected columns: order_date,sku,warehouse_code,quantity[,unit_price]");
                    continue;
                }
                try {
                    LocalDate orderDate = LocalDate.parse(parts[0].trim());
                    String sku = parts[1].trim();
                    String warehouseCode = parts[2].trim();
                    int quantity = Integer.parseInt(parts[3].trim());
                    if (quantity <= 0) {
                        throw new IllegalArgumentException("Quantity must be positive");
                    }

                    Product product = productRepository.findBySkuIgnoreCase(sku)
                            .orElseThrow(() -> new IllegalArgumentException("Unknown SKU: " + sku));
                    Warehouse warehouse = warehouseRepository.findByCodeIgnoreCase(warehouseCode)
                            .orElseThrow(() -> new IllegalArgumentException("Unknown warehouse: " + warehouseCode));
                    BigDecimal unitPrice = (parts.length >= 5 && !parts[4].trim().isEmpty())
                            ? new BigDecimal(parts[4].trim())
                            : product.getSellingPrice();

                    String orderNumber = "HIST-%d-%05d".formatted(orderDate.getYear(), salesOrderRepository.nextOrderSequence());
                    SalesOrder so = new SalesOrder(orderNumber, warehouse, "HISTORICAL_IMPORT", orderDate, "CSV import", currentUserId());
                    so.addItem(new SalesOrderItem(so, product, quantity, unitPrice));
                    salesOrderRepository.save(so);
                    imported++;
                } catch (Exception ex) {
                    skipped++;
                    recordRowError(errors, lineNum, ex.getMessage());
                }
            }
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "csv-read-error", "Could Not Read CSV", "Failed to read uploaded CSV file.");
        }

        auditService.record("SALES_CSV_IMPORTED", "SALES_ORDER", null, null,
                Map.of("importedRows", imported, "skippedRows", skipped));
        eventPublisher.publishEvent(new DashboardChangedEvent("sales_csv_imported"));
        return new CsvImportResult(imported, skipped, errors);
    }

    private void recordRowError(List<String> errors, int lineNum, String msg) {
        if (errors.size() < 20) {
            errors.add("Row " + lineNum + ": " + msg);
        }
    }

    private UUID currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal principal) {
            return principal.userId();
        }
        return null;
    }
}
