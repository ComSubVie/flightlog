package com.flightlog.backend.datatransfer;

import com.flightlog.backend.audit.AuditEntry;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.comment.Comment;
import com.flightlog.backend.comment.CommentRepository;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class BackupActivitySnapshotReader {
    private final CommentRepository commentRepository;
    private final AuditEntryRepository auditRepository;

    BackupActivitySnapshotReader(CommentRepository commentRepository, AuditEntryRepository auditRepository) {
        this.commentRepository = commentRepository;
        this.auditRepository = auditRepository;
    }

    ActivityRecords read() {
        return new ActivityRecords(
                BackupPageTraversal.readAll(commentRepository),
                BackupPageTraversal.readAll(auditRepository));
    }

    record ActivityRecords(List<Comment> comments, List<AuditEntry> auditEntries) {
    }
}
