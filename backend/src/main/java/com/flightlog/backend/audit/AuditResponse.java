package com.flightlog.backend.audit;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(requiredProperties = {"id", "actorUsername", "action", "summary", "createdAt"})
public record AuditResponse(Long id, String actorUsername, String action, String summary, Instant createdAt) {
    public static AuditResponse from(AuditEntry entry) {
        return new AuditResponse(entry.getId(), entry.getActorUsername(), entry.getAction(), entry.getSummary(),
                entry.getCreatedAt());
    }
}