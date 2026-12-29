package com.platform.inventory.procurement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.catalog.Category;
import com.platform.inventory.catalog.Product;
import com.platform.inventory.catalog.ProductService;
import com.platform.inventory.common.error.ApiException;
import com.platform.inventory.inventory.StockLedgerService;
import com.platform.inventory.procurement.PurchaseOrderDto.ReceivePoItemRequest;
import com.platform.inventory.procurement.PurchaseOrderDto.ReceivePurchaseOrderRequest;
import com.platform.inventory.warehouse.Warehouse;
import com.platform.inventory.warehouse.WarehouseService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class PurchaseOrderServiceTest {

    @Mock
    private PurchaseOrderRepository poRepository;
    @Mock
    private SupplierService supplierService;
    @Mock
    private WarehouseService warehouseService;
    @Mock
    private ProductService productService;
    @Mock
    private StockLedgerService stockLedgerService;
    @Mock
    private AuditService auditService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private PurchaseOrderService poService;

    private PurchaseOrder draftPo() {
        Supplier s = new Supplier("SUP-1", "Sup", null, null, 7);
        Warehouse w = new Warehouse("WH-1", "Main", "BLR", "India", "UTC");
        Product p = new Product("SKU-1", "Widget", null, new Category("Cat", null),
                "UNIT", new BigDecimal("10.00"), new BigDecimal("20.00"), 5, 20);
        PurchaseOrder po = new PurchaseOrder("PO-2026-0001", s, w, null, null, UUID.randomUUID());
        po.addItem(new PurchaseOrderItem(po, p, 10, new BigDecimal("10.00")));
        return po;
    }

    @Test
    void cannotReceiveDraftPurchaseOrder() {
        UUID id = UUID.randomUUID();
        when(poRepository.findByIdWithDetails(id)).thenReturn(Optional.of(draftPo()));

        ReceivePurchaseOrderRequest req = new ReceivePurchaseOrderRequest(
                List.of(new ReceivePoItemRequest(UUID.randomUUID(), 5)), "Early delivery"
        );

        assertThatThrownBy(() -> poService.receive(id, req, "idem-1"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("SUBMITTED");
    }

    @Test
    void submitMovesDraftToSubmitted() {
        UUID id = UUID.randomUUID();
        PurchaseOrder po = draftPo();
        when(poRepository.findByIdWithDetails(id)).thenReturn(Optional.of(po));

        var result = poService.submit(id);

        assertThat(result.status()).isEqualTo("SUBMITTED");
    }
}
