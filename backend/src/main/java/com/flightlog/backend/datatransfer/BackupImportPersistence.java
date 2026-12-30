package com.flightlog.backend.datatransfer;

import com.flightlog.backend.attachment.AttachmentRepository;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.battery.ChargeRepository;
import com.flightlog.backend.comment.CommentRepository;
import com.flightlog.backend.maintenance.MaintenanceRepository;
import com.flightlog.backend.model.ModelImageRepository;
import org.springframework.stereotype.Component;

@Component
class BackupImportPersistence {
    private final ChargeRepository charges;
    private final MaintenanceRepository maintenance;
    private final ModelImageRepository modelImages;
    private final CommentRepository comments;
    private final AuditAndAttachmentRepositories auditAndAttachments;

    BackupImportPersistence(ChargeRepository charges, MaintenanceRepository maintenance,
            ModelImageRepository modelImages, CommentRepository comments,
            AuditAndAttachmentRepositories auditAndAttachments) {
        this.charges = charges;
        this.maintenance = maintenance;
        this.modelImages = modelImages;
        this.comments = comments;
        this.auditAndAttachments = auditAndAttachments;
    }

    ChargeRepository charges() {
        return charges;
    }

    MaintenanceRepository maintenance() {
        return maintenance;
    }

    ModelImageRepository images() {
        return modelImages;
    }

    CommentRepository comments() {
        return comments;
    }

    AuditEntryRepository audits() {
        return auditAndAttachments.audits();
    }

    AttachmentRepository attachments() {
        return auditAndAttachments.attachments();
    }

    @Component
    static final class AuditAndAttachmentRepositories {
        private final AuditEntryRepository audits;
        private final AttachmentRepository attachments;

        AuditAndAttachmentRepositories(AuditEntryRepository audits, AttachmentRepository attachments) {
            this.audits = audits;
            this.attachments = attachments;
        }

        AuditEntryRepository audits() {
            return audits;
        }

        AttachmentRepository attachments() {
            return attachments;
        }
    }
}
