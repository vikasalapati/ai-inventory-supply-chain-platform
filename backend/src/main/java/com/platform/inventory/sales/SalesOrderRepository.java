package com.platform.inventory.sales;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface SalesOrderRepository
        extends JpaRepository<SalesOrder, UUID>, JpaSpecificationExecutor<SalesOrder> {

    @Query(value = "SELECT nextval('sales_order_number_seq')", nativeQuery = true)
    long nextOrderSequence();

    @Override
    @EntityGraph(attributePaths = {"warehouse", "items", "items.product"})
    Page<SalesOrder> findAll(Specification<SalesOrder> spec, Pageable pageable);
}
