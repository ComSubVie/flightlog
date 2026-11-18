package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import org.springframework.stereotype.Component;

@Component
class BackupImportHistoryValidator {
    private static final String INVALID_AUDIT = "Versioned audit data is invalid";
    private static final int MAX_USERNAME_LENGTH = 64;
    private static final int MAX_COMMENT_LENGTH = 2000;
    private static final int MAX_ACTION_LENGTH = 48;
    private static final int MAX_SUMMARY_LENGTH = 1000;

    void validate(BackupDocument document) {
        document.comments().forEach(comment -> validateComment(comment));
        document.auditEntries().forEach(audit -> validateAudit(audit));
    }

    private void validateComment(BackupDocument.CommentRecord comment) {
        require(validUsername(comment.authorUsername()), "Versioned comment data is invalid");
        require(validText(comment.text()), "Versioned comment data is invalid");
        require(comment.createdAt() != null, "Versioned comment data is invalid");
    }

    private void validateAudit(BackupDocument.AuditRecord audit) {
        require(validUsername(audit.actorUsername()), INVALID_AUDIT);
        require(validAction(audit.action()), INVALID_AUDIT);
        require(validSummary(audit.summary()), INVALID_AUDIT);
        require(audit.createdAt() != null, INVALID_AUDIT);
    }

    private boolean validUsername(String value) {
        return value != null && !value.isBlank() && value.length() <= MAX_USERNAME_LENGTH;
    }

    private boolean validText(String value) {
        return value != null && !value.isBlank() && value.length() <= MAX_COMMENT_LENGTH;
    }

    private boolean validAction(String value) {
        return value != null && !value.isBlank() && value.length() <= MAX_ACTION_LENGTH;
    }

    private boolean validSummary(String value) {
        return value != null && !value.isBlank() && value.length() <= MAX_SUMMARY_LENGTH;
    }

    private void require(boolean valid, String message) {
        if (!valid) {
            throw ApiException.badRequest(message);
        }
    }
}
