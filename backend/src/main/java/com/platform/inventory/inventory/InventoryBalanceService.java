package com.platform.inventory.inventory;

import com.platform.inventory.common.web.PageResponse;
import com.platform.inventory.inventory.InventoryBalanceDto.InventoryBalanceResponse;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class InventoryBalanceService {

    private static final int MAX_PAGE_SIZE = 100;

    private final InventoryBalanceRepository inventoryBalanceRepository;

    public InventoryBalanceService(InventoryBalanceRepository inventoryBalanceRepository) {
        this.inventoryBalanceRepository = inventoryBalanceRepository;
    }

    public PageResponse<InventoryBalanceResponse> list(
            UUID warehouseId,
            UUID productId,
            boolean lowStockOnly,
            int page,
            int size) {

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.ASC, "warehouse.code", "product.sku"));

        Specification<InventoryBalance> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (warehouseId != null) {
                predicates.add(cb.equal(root.get("warehouse").get("id"), warehouseId));
            }
            if (productId != null) {
                predicates.add(cb.equal(root.get("product").get("id"), productId));
            }
            if (lowStockOnly) {
                Expression<Integer> available = cb.diff(
                        root.<Integer>get("onHandQty"),
                        root.<Integer>get("reservedQty")
                );
                predicates.add(cb.lessThan(available, root.get("product").<Integer>get("safetyStock")));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<InventoryBalanceResponse> result = inventoryBalanceRepository
                .findAll(spec, pageable)
                .map(InventoryBalanceResponse::from);
        return PageResponse.from(result);
    }
}
