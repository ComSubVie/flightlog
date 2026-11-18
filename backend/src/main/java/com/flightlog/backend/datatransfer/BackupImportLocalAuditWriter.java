package com.flightlog.backend.datatransfer;

import com.flightlog.backend.audit.AuditEntry;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.user.UserAccount;
import org.springframework.stereotype.Component;

@Component
class BackupImportLocalAuditWriter {
    private final BackupImportPersistence persistence;

    BackupImportLocalAuditWriter(BackupImportPersistence persistence) {
        this.persistence = persistence;
    }

    void record(UserAccount actor) {
        AuditEntry entry = new AuditEntry(EntityType.USER, actor.getId(), actor.getUsername(),
                "BACKUP_MERGE_APPLIED", "Complete version-1 backup merged");
        persistence.audits().saveAndFlush(entry);
    }
}
