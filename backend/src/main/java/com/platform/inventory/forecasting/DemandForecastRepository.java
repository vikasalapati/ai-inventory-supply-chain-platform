package com.platform.inventory.forecasting;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DemandForecastRepository extends JpaRepository<DemandForecast, UUID> {

    List<DemandForecast> findByProductIdAndWarehouseIdAndForecastDateGreaterThanEqualOrderByForecastDateAsc(
            UUID productId, UUID warehouseId, LocalDate fromDate);

    Optional<DemandForecast> findByProductIdAndWarehouseIdAndForecastDate(
            UUID productId, UUID warehouseId, LocalDate forecastDate);
}
