package com.platform.inventory.inventory;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ReorderAlertRepository
        extends JpaRepository<ReorderAlert, UUID>, JpaSpecificationExecutor<ReorderAlert> {

    Optional<ReorderAlert> findByProductIdAndWarehouseIdAndStatusIn(
            UUID productId, UUID warehouseId, Collection<String> statuses);

    @Override
    @EntityGraph(attributePaths = {"product", "warehouse"})
    Page<ReorderAlert> findAll(Specification<ReorderAlert> spec, Pageable pageable);
}
