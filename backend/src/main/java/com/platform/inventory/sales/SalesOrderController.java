package com.platform.inventory.sales;

import com.platform.inventory.common.web.PageResponse;
import com.platform.inventory.sales.SalesOrderDto.CreateSalesOrderRequest;
import com.platform.inventory.sales.SalesOrderDto.CsvImportResult;
import com.platform.inventory.sales.SalesOrderDto.SalesOrderResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/sales-orders")
@Tag(name = "Sales Orders & History", description = "Live outbound sales (deducts stock) and CSV demand imports")
public class SalesOrderController {

    private final SalesOrderService salesOrderService;

    public SalesOrderController(SalesOrderService salesOrderService) {
        this.salesOrderService = salesOrderService;
    }

    @GetMapping
    @Operation(summary = "List sales orders and historical demand imports")
    public PageResponse<SalesOrderResponse> list(
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) String source,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return salesOrderService.list(warehouseId, source, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    @Operation(summary = "Record a confirmed live outbound sale (deducts stock via ledger)")
    public SalesOrderResponse create(
            @Valid @RequestBody CreateSalesOrderRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return salesOrderService.createLiveSale(request, idempotencyKey);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT')")
    @Operation(summary = "Bulk CSV upload of historical daily sales for AI demand forecasting")
    public CsvImportResult importCsv(@RequestPart("file") MultipartFile file) {
        return salesOrderService.importHistoricalCsv(file);
    }
}
