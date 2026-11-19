package com.flightlog.backend.comment;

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
@Table(name = "comments", uniqueConstraints = @UniqueConstraint(name = "uk_comments_transfer_key",
        columnNames = "transfer_key"))
public class Comment extends BaseEntity {
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private EntityType entityType;

    @Column(nullable = false)
    private Long entityId;

    @Column(nullable = false, length = 64)
    private String authorUsername;

    @Column(nullable = false, length = 2000)
    private String text;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(name = "historical_target_key", length = 80)
    private String historicalTargetKey;

    protected Comment() {
    }

    public Comment(EntityType entityType, Long entityId, String authorUsername, String text, Instant createdAt) {
        this.entityType = entityType;
        this.entityId = entityId;
        this.authorUsername = authorUsername;
        this.text = text;
        this.createdAt = createdAt;
    }

    public EntityType getEntityType() {
        return entityType;
    }

    public Long getEntityId() {
        return entityId;
    }

    public String getAuthorUsername() {
        return authorUsername;
    }

    public String getText() {
        return text;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getHistoricalTargetKey() {
        return historicalTargetKey;
    }

    public void setHistoricalTargetKey(String historicalTargetKey) {
        this.historicalTargetKey = historicalTargetKey;
    }

    public void restoreBackupFields(BackupValues values) {
        this.entityType = values.type();
        this.entityId = values.targetId();
        this.historicalTargetKey = values.historicalKey();
        this.authorUsername = values.authorUsername();
        this.text = values.text();
        this.createdAt = values.createdAt();
    }

    public record BackupValues(EntityType type, Long targetId, String historicalKey, String authorUsername,
            String text, Instant createdAt) {
    }
}