package com.platform.inventory.warehouse;

import com.platform.inventory.common.error.ApiException;
import com.platform.inventory.common.error.ConflictException;
import com.platform.inventory.common.error.ResourceNotFoundException;
import com.platform.inventory.warehouse.WarehouseDto.CreateWarehouseRequest;
import com.platform.inventory.warehouse.WarehouseDto.UpdateWarehouseRequest;
import com.platform.inventory.warehouse.WarehouseDto.WarehouseResponse;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class WarehouseService {

    private final WarehouseRepository warehouseRepository;

    public WarehouseService(WarehouseRepository warehouseRepository) {
        this.warehouseRepository = warehouseRepository;
    }

    public List<WarehouseResponse> list(Boolean active) {
        List<Warehouse> warehouses = (active == null)
                ? warehouseRepository.findAllByOrderByCodeAsc()
                : warehouseRepository.findByActiveOrderByCodeAsc(active);
        return warehouses.stream().map(WarehouseResponse::from).toList();
    }

    public WarehouseResponse getById(UUID id) {
        return WarehouseResponse.from(getEntityOrThrow(id));
    }

    public Warehouse getEntityOrThrow(UUID id) {
        return warehouseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse", id));
    }

    @Transactional
    public WarehouseResponse create(CreateWarehouseRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (warehouseRepository.existsByCodeIgnoreCase(code)) {
            throw new ConflictException(
                    "warehouse-code-exists",
                    "Duplicate Warehouse Code",
                    "A warehouse with code '%s' already exists.".formatted(code)
            );
        }
        String timezone = validateTimezone(request.timezone().trim());
        Warehouse warehouse = new Warehouse(
                code,
                request.name().trim(),
                request.city().trim(),
                request.country().trim(),
                timezone
        );
        return WarehouseResponse.from(warehouseRepository.save(warehouse));
    }

    @Transactional
    public WarehouseResponse update(UUID id, UpdateWarehouseRequest request) {
        Warehouse warehouse = getEntityOrThrow(id);
        if (request.name() != null && !request.name().isBlank()) {
            warehouse.setName(request.name().trim());
        }
        if (request.city() != null && !request.city().isBlank()) {
            warehouse.setCity(request.city().trim());
        }
        if (request.country() != null && !request.country().isBlank()) {
            warehouse.setCountry(request.country().trim());
        }
        if (request.timezone() != null && !request.timezone().isBlank()) {
            warehouse.setTimezone(validateTimezone(request.timezone().trim()));
        }
        if (request.active() != null) {
            warehouse.setActive(request.active());
        }
        return WarehouseResponse.from(warehouse);
    }

    private String validateTimezone(String timezone) {
        try {
            return ZoneId.of(timezone).getId();
        } catch (Exception ex) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-timezone",
                    "Invalid Timezone",
                    "Timezone '%s' is not a valid IANA zone ID (e.g., UTC or Asia/Kolkata).".formatted(timezone)
            );
        }
    }
}
