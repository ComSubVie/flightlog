package com.flightlog.backend.audit;

import java.time.Instant;

public record AuditResponse(Long id, String actorUsername, String action, String summary, Instant createdAt) {
    public static AuditResponse from(AuditEntry entry) {
        return new AuditResponse(entry.getId(), entry.getActorUsername(), entry.getAction(), entry.getSummary(),
                entry.getCreatedAt());
    }
}