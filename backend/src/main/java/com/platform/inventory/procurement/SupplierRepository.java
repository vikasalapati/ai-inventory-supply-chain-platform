package com.platform.inventory.procurement;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupplierRepository extends JpaRepository<Supplier, UUID> {

    boolean existsByCodeIgnoreCase(String code);

    List<Supplier> findAllByOrderByCodeAsc();

    List<Supplier> findByActiveOrderByCodeAsc(boolean active);
}
