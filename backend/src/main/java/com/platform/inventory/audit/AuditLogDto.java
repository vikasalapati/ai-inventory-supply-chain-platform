package com.platform.inventory.audit;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;

public final class AuditLogDto {

    private AuditLogDto() {
    }

    public record AuditLogResponse(
            UUID id,
            UUID actorId,
            String actorEmail,
            String action,
            String entityType,
            UUID entityId,
            JsonNode beforeState,
            JsonNode afterState,
            String traceId,
            Instant createdAt
    ) {
        public static AuditLogResponse from(AuditLog log) {
            return new AuditLogResponse(
                    log.getId(),
                    log.getActorId(),
                    log.getActorEmail(),
                    log.getAction(),
                    log.getEntityType(),
                    log.getEntityId(),
                    log.getBeforeState(),
                    log.getAfterState(),
                    log.getTraceId(),
                    log.getCreatedAt()
            );
        }
    }
}
