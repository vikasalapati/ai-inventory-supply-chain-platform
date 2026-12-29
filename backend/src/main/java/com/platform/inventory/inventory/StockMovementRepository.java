package com.platform.inventory.inventory;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface StockMovementRepository
        extends JpaRepository<StockMovement, UUID>, JpaSpecificationExecutor<StockMovement> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    @Override
    @EntityGraph(attributePaths = {"product", "warehouse"})
    Page<StockMovement> findAll(Specification<StockMovement> spec, Pageable pageable);
}
