package com.platform.inventory.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.catalog.Category;
import com.platform.inventory.catalog.Product;
import com.platform.inventory.catalog.ProductService;
import com.platform.inventory.common.error.ApiException;
import com.platform.inventory.common.error.ConflictException;
import com.platform.inventory.warehouse.Warehouse;
import com.platform.inventory.warehouse.WarehouseService;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class StockLedgerServiceTest {

    @Mock
    private InventoryBalanceRepository balanceRepository;
    @Mock
    private StockMovementRepository movementRepository;
    @Mock
    private ProductService productService;
    @Mock
    private WarehouseService warehouseService;
    @Mock
    private ReorderAlertService reorderAlertService;
    @Mock
    private AuditService auditService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private StockLedgerService stockLedgerService;

    private Product sampleProduct() {
        return new Product("SKU-1", "Widget", null, new Category("Cat", null),
                "UNIT", new BigDecimal("10.00"), new BigDecimal("20.00"), 15, 50);
    }

    private Warehouse sampleWarehouse() {
        return new Warehouse("WH-1", "Main Hub", "BLR", "India", "UTC");
    }

    @Test
    void rejectsDuplicateIdempotencyKey() {
        when(movementRepository.existsByIdempotencyKey("key-123")).thenReturn(true);

        assertThatThrownBy(() -> stockLedgerService.recordMovement(
                sampleProduct(), sampleWarehouse(), MovementType.ADJUSTMENT_IN, 5,
                "MANUAL_ADJUSTMENT", null, "key-123", "Count fix"
        )).isInstanceOf(ConflictException.class)
                .hasMessageContaining("key-123");

        verify(balanceRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsDeductionBelowAvailableStock() {
        Product p = sampleProduct();
        Warehouse w = sampleWarehouse();
        InventoryBalance bal = new InventoryBalance(p, w);
        bal.applyOnHandDelta(5); // available = 5

        when(movementRepository.existsByIdempotencyKey("key-out")).thenReturn(false);
        when(balanceRepository.findByProductIdAndWarehouseId(p.getId(), w.getId())).thenReturn(Optional.of(bal));

        assertThatThrownBy(() -> stockLedgerService.recordMovement(
                p, w, MovementType.ADJUSTMENT_OUT, -10,
                "MANUAL_ADJUSTMENT", null, "key-out", "Too large"
        )).isInstanceOf(ApiException.class)
                .hasMessageContaining("only 5 available");

        assertThat(bal.getOnHandQty()).isEqualTo(5);
        verify(movementRepository, never()).save(any());
    }

    @Test
    void appliesReceiptUpdatesBalanceAndSyncsAlert() {
        Product p = sampleProduct();
        Warehouse w = sampleWarehouse();
        InventoryBalance bal = new InventoryBalance(p, w);
        bal.applyOnHandDelta(10);

        when(movementRepository.existsByIdempotencyKey("key-in")).thenReturn(false);
        when(balanceRepository.findByProductIdAndWarehouseId(p.getId(), w.getId())).thenReturn(Optional.of(bal));
        when(movementRepository.save(any(StockMovement.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = stockLedgerService.recordMovement(
                p, w, MovementType.RECEIPT, 20, "PURCHASE_ORDER", UUID.randomUUID(), "key-in", "Restock"
        );

        assertThat(bal.getOnHandQty()).isEqualTo(30);
        assertThat(result.balanceAfter()).isEqualTo(30);
        assertThat(result.quantityDelta()).isEqualTo(20);
        verify(reorderAlertService).syncAlert(p, w, 30);
    }
}
