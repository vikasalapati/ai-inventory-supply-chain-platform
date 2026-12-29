package com.platform.inventory.warehouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.common.error.ApiException;
import com.platform.inventory.warehouse.WarehouseDto.CreateWarehouseRequest;
import com.platform.inventory.warehouse.WarehouseDto.WarehouseResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class WarehouseServiceTest {

    @Mock
    private WarehouseRepository warehouseRepository;

    @Mock
    private AuditService auditService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private WarehouseService warehouseService;

    @Test
    void createValidatesTimezoneAndNormalizesCode() {
        CreateWarehouseRequest request = new CreateWarehouseRequest(
                "wh-hyd-01",
                "Hyderabad South Hub",
                "Hyderabad",
                "India",
                "Asia/Kolkata"
        );
        when(warehouseRepository.existsByCodeIgnoreCase("WH-HYD-01")).thenReturn(false);
        when(warehouseRepository.save(any(Warehouse.class))).thenAnswer(inv -> inv.getArgument(0));

        WarehouseResponse created = warehouseService.create(request);

        assertThat(created.code()).isEqualTo("WH-HYD-01");
        assertThat(created.timezone()).isEqualTo("Asia/Kolkata");
        assertThat(created.active()).isTrue();
    }

    @Test
    void createRejectsInvalidTimezone() {
        CreateWarehouseRequest request = new CreateWarehouseRequest(
                "WH-BAD-01",
                "Bad TZ Warehouse",
                "Nowhere",
                "India",
                "Mars/Olympus"
        );
        when(warehouseRepository.existsByCodeIgnoreCase("WH-BAD-01")).thenReturn(false);

        assertThatThrownBy(() -> warehouseService.create(request))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Mars/Olympus");
    }
}
