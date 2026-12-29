package com.platform.inventory.warehouse;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WarehouseRepository extends JpaRepository<Warehouse, UUID> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<Warehouse> findByCodeIgnoreCase(String code);

    List<Warehouse> findAllByOrderByCodeAsc();

    List<Warehouse> findByActiveOrderByCodeAsc(boolean active);
}
