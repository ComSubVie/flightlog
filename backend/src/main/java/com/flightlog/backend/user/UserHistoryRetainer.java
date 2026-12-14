package com.flightlog.backend.user;

import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.comment.CommentRepository;
import com.flightlog.backend.common.engagement.EntityType;
import org.springframework.stereotype.Component;

@Component
class UserHistoryRetainer {
    private final CommentRepository comments;
    private final AuditEntryRepository audits;

    UserHistoryRetainer(CommentRepository comments, AuditEntryRepository audits) {
        this.comments = comments;
        this.audits = audits;
    }

    void retain(UserAccount user) {
        comments.findAllByEntityTypeAndEntityIdAndHistoricalTargetKeyIsNull(EntityType.USER, user.getId())
                .forEach(comment -> {
                    comment.setHistoricalTargetKey(user.getTransferKey());
                    comments.save(comment);
                });
        audits.findAllByEntityTypeAndEntityIdAndHistoricalTargetKeyIsNull(EntityType.USER, user.getId())
                .forEach(entry -> {
                    entry.setHistoricalTargetKey(user.getTransferKey());
                    audits.save(entry);
                });
    }
}
