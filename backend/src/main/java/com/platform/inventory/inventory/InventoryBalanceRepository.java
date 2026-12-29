package com.platform.inventory.inventory;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface InventoryBalanceRepository
        extends JpaRepository<InventoryBalance, UUID>, JpaSpecificationExecutor<InventoryBalance> {

    Optional<InventoryBalance> findByProductIdAndWarehouseId(UUID productId, UUID warehouseId);

    @Override
    @EntityGraph(attributePaths = {"product", "warehouse"})
    Page<InventoryBalance> findAll(Specification<InventoryBalance> spec, Pageable pageable);
}
