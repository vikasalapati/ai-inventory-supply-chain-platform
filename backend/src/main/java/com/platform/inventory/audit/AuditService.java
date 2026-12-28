package com.platform.inventory.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.inventory.audit.AuditLogDto.AuditLogResponse;
import com.platform.inventory.auth.AuthPrincipal;
import com.platform.inventory.common.web.CorrelationIdFilter;
import com.platform.inventory.common.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records immutable business & security events with before/after JSON snapshots.
 * Never pass raw passwords, JWTs, or refresh tokens into beforeState/afterState!
 */
@Service
public class AuditService {

    private static final int MAX_PAGE_SIZE = 100;

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void record(String action, String entityType, UUID entityId, Object beforeState, Object afterState) {
        UUID actorId = null;
        String actorEmail = "system";
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal principal) {
            actorId = principal.userId();
            actorEmail = principal.email();
        }
        recordAs(actorId, actorEmail, action, entityType, entityId, beforeState, afterState);
    }

    /**
     * Commits in an independent transaction so failed logins and token-reuse alerts
     * are NEVER rolled back when the caller throws 401 Unauthorized.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSecurityEvent(
            UUID actorId,
            String actorEmail,
            String action,
            String entityType,
            UUID entityId,
            Object beforeState,
            Object afterState) {
        recordAs(actorId, actorEmail, action, entityType, entityId, beforeState, afterState);
    }

    @Transactional
    public void recordAs(
            UUID actorId,
            String actorEmail,
            String action,
            String entityType,
            UUID entityId,
            Object beforeState,
            Object afterState) {
        JsonNode beforeNode = beforeState != null ? objectMapper.valueToTree(beforeState) : null;
        JsonNode afterNode = afterState != null ? objectMapper.valueToTree(afterState) : null;
        String traceId = MDC.get(CorrelationIdFilter.MDC_KEY);

        auditLogRepository.save(new AuditLog(
                actorId,
                actorEmail,
                action,
                entityType,
                entityId,
                beforeNode,
                afterNode,
                traceId
        ));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> list(
            String entityType,
            String action,
            String actorEmail,
            int page,
            int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (entityType != null && !entityType.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("entityType")), entityType.trim().toUpperCase(Locale.ROOT)));
            }
            if (action != null && !action.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("action")), action.trim().toUpperCase(Locale.ROOT)));
            }
            if (actorEmail != null && !actorEmail.isBlank()) {
                String pattern = "%" + actorEmail.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("actorEmail")), pattern));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<AuditLogResponse> result = auditLogRepository.findAll(spec, pageable).map(AuditLogResponse::from);
        return PageResponse.from(result);
    }
}
