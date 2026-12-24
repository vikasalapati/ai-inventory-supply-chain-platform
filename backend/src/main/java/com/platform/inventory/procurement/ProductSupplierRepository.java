package com.platform.inventory.procurement;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductSupplierRepository extends JpaRepository<ProductSupplier, UUID> {

    Optional<ProductSupplier> findByProductIdAndSupplierId(UUID productId, UUID supplierId);

    @Query("""
            SELECT ps FROM ProductSupplier ps
            JOIN FETCH ps.product
            JOIN FETCH ps.supplier
            WHERE ps.supplier.id = :supplierId
            ORDER BY ps.product.sku ASC
            """)
    List<ProductSupplier> findBySupplierIdWithDetails(@Param("supplierId") UUID supplierId);
}
