package com.flightlog.backend.attachment;

import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "attachments", uniqueConstraints = @UniqueConstraint(name = "uk_attachments_transfer_key",
        columnNames = "transfer_key"))
public class Attachment extends BaseEntity {
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 16)
    private EntityType targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AttachmentKind kind;

    @Column(nullable = false, length = AttachmentRules.MAX_FILENAME_LENGTH)
    private String filename;

    @Column(name = "content_type", nullable = false, length = AttachmentRules.MAX_CONTENT_TYPE_LENGTH)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private Long sizeBytes;

    @Lob
    @Column(nullable = false)
    private byte[] content;

    protected Attachment() {
    }

    public Attachment(EntityType targetType, Long targetId, AttachmentKind kind,
            AttachmentRules.ValidatedAttachment validated, byte[] content) {
        this.targetType = targetType;
        this.targetId = targetId;
        this.kind = kind;
        this.filename = validated.filename();
        this.contentType = validated.contentType();
        this.sizeBytes = validated.sizeBytes();
        this.content = content;
    }

    public EntityType getTargetType() {
        return targetType;
    }

    public Long getTargetId() {
        return targetId;
    }

    public AttachmentKind getKind() {
        return kind;
    }

    public String getFilename() {
        return filename;
    }

    public String getContentType() {
        return contentType;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public byte[] getContent() {
        return content;
    }
}
