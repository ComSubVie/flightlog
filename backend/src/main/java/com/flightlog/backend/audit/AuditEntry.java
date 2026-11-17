package com.flightlog.backend.audit;

import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

@Entity
@Table(name = "audit_entries", uniqueConstraints = @UniqueConstraint(name = "uk_audit_entries_transfer_key",
        columnNames = "transfer_key"))
public class AuditEntry extends BaseEntity {
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private EntityType entityType;

    @Column(nullable = false)
    private Long entityId;

    @Column(nullable = false, length = 64)
    private String actorUsername;

    @Column(nullable = false, length = 48)
    private String action;

    @Column(nullable = false, length = 1000)
    private String summary;

    @Column(nullable = false)
    private Instant createdAt;

    protected AuditEntry() {
    }

    public AuditEntry(EntityType entityType, Long entityId, String actorUsername, String action, String summary) {
        this.entityType = entityType;
        this.entityId = entityId;
        this.actorUsername = actorUsername;
        this.action = action;
        this.summary = summary;
        this.createdAt = Instant.now();
    }

    public EntityType getEntityType() {
        return entityType;
    }

    public Long getEntityId() {
        return entityId;
    }

    public String getActorUsername() {
        return actorUsername;
    }

    public String getAction() {
        return action;
    }

    public String getSummary() {
        return summary;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}