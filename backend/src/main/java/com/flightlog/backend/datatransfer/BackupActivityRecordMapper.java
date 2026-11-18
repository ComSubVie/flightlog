package com.flightlog.backend.datatransfer;

import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class BackupActivityRecordMapper {
    private static final Comparator<String> KEY_ORDER = Comparator.naturalOrder();

    List<BackupDocument.CommentRecord> comments(BackupSnapshot snapshot, BackupReferenceIndex references) {
        return snapshot.comments().stream()
                .map(comment -> new BackupDocument.CommentRecord(
                        references.key(comment),
                        comment.getEntityType(),
                        references.keyFor(comment.getEntityType(), comment.getEntityId()),
                        comment.getAuthorUsername(),
                        comment.getText(),
                        comment.getCreatedAt()))
                .sorted(Comparator.comparing(BackupDocument.CommentRecord::key, KEY_ORDER))
                .toList();
    }

    List<BackupDocument.AuditRecord> auditEntries(BackupSnapshot snapshot, BackupReferenceIndex references) {
        return snapshot.auditEntries().stream()
                .map(entry -> new BackupDocument.AuditRecord(
                        references.key(entry),
                        entry.getEntityType(),
                        references.keyFor(entry.getEntityType(), entry.getEntityId()),
                        entry.getActorUsername(),
                        entry.getAction(),
                        entry.getSummary(),
                        entry.getCreatedAt()))
                .sorted(Comparator.comparing(BackupDocument.AuditRecord::key, KEY_ORDER))
                .toList();
    }
}
