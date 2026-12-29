package com.platform.inventory.forecasting;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DemandAnomalyRepository extends JpaRepository<DemandAnomaly, UUID> {

    Optional<DemandAnomaly> findByProductIdAndWarehouseIdAndAnomalyDate(
            UUID productId, UUID warehouseId, LocalDate anomalyDate);

    @EntityGraph(attributePaths = {"product", "warehouse"})
    List<DemandAnomaly> findTop50ByOrderByAnomalyDateDesc();

    @EntityGraph(attributePaths = {"product", "warehouse"})
    List<DemandAnomaly> findTop50ByWarehouseIdOrderByAnomalyDateDesc(UUID warehouseId);
}
