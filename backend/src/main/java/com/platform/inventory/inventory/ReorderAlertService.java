package com.platform.inventory.inventory;

import com.platform.inventory.catalog.Product;
import com.platform.inventory.common.cache.DashboardChangedEvent;
import com.platform.inventory.common.error.ApiException;
import com.platform.inventory.common.error.ResourceNotFoundException;
import com.platform.inventory.common.web.PageResponse;
import com.platform.inventory.inventory.ReorderAlertDto.ReorderAlertResponse;
import com.platform.inventory.warehouse.Warehouse;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ReorderAlertService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ACTIVE_STATUSES = Set.of("OPEN", "ACKNOWLEDGED");

    private final ReorderAlertRepository reorderAlertRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ReorderAlertService(
            ReorderAlertRepository reorderAlertRepository,
            ApplicationEventPublisher eventPublisher) {
        this.reorderAlertRepository = reorderAlertRepository;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Synchronizes the deduplicated alert for a (product, warehouse) whenever stock changes.
     */
    @Transactional
    public void syncAlert(Product product, Warehouse warehouse, int availableQty) {
        int safety = product.getSafetyStock();
        var existingOpt = reorderAlertRepository.findByProductIdAndWarehouseIdAndStatusIn(
                product.getId(), warehouse.getId(), ACTIVE_STATUSES);

        if (availableQty >= safety) {
            existingOpt.ifPresent(ReorderAlert::resolve);
            return;
        }

        String alertType = availableQty == 0 ? "STOCKOUT" : "LOW_STOCK";
        String severity = availableQty == 0
                ? "CRITICAL"
                : (availableQty * 2 < safety ? "HIGH" : "MEDIUM");
        int suggestedQty = Math.max(product.getDefaultReorderQty(), safety - availableQty);

        if (existingOpt.isPresent()) {
            existingOpt.get().refreshMetrics(alertType, severity, availableQty, safety, suggestedQty);
        } else {
            reorderAlertRepository.save(new ReorderAlert(
                    product, warehouse, alertType, severity, availableQty, safety, suggestedQty
            ));
        }
    }

    public PageResponse<ReorderAlertResponse> list(
            String status, UUID warehouseId, String severity, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<ReorderAlert> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(root.get("status"), status.trim().toUpperCase(Locale.ROOT)));
            }
            if (warehouseId != null) {
                predicates.add(cb.equal(root.get("warehouse").get("id"), warehouseId));
            }
            if (severity != null && !severity.isBlank()) {
                predicates.add(cb.equal(root.get("severity"), severity.trim().toUpperCase(Locale.ROOT)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<ReorderAlertResponse> result = reorderAlertRepository
                .findAll(spec, pageable)
                .map(ReorderAlertResponse::from);
        return PageResponse.from(result);
    }

    @Transactional
    public ReorderAlertResponse updateStatus(UUID id, String nextStatus) {
        ReorderAlert alert = reorderAlertRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("ReorderAlert", id));
        if ("RESOLVED".equals(alert.getStatus())) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "alert-already-resolved",
                    "Invalid Alert Transition",
                    "Resolved alerts cannot be modified."
            );
        }
        if ("ACKNOWLEDGED".equals(nextStatus)) {
            alert.acknowledge();
        } else {
            alert.resolve();
        }
        eventPublisher.publishEvent(new DashboardChangedEvent("alert_updated"));
        return ReorderAlertResponse.from(alert);
    }
}
