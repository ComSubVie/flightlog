package com.flightlog.backend.flight;

import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.comment.CommentRepository;
import com.flightlog.backend.common.engagement.EntityType;
import org.springframework.stereotype.Component;

@Component
class FlightImportHistoryRetainer {
    private final CommentRepository comments;
    private final AuditEntryRepository audits;

    FlightImportHistoryRetainer(CommentRepository comments, AuditEntryRepository audits) {
        this.comments = comments;
        this.audits = audits;
    }

    void retain(Flight flight) {
        comments.findAllByEntityTypeAndEntityIdAndHistoricalTargetKeyIsNull(EntityType.FLIGHT, flight.getId())
                .forEach(comment -> {
            comment.setHistoricalTargetKey(flight.getTransferKey());
            comments.save(comment);
        });
        audits.findAllByEntityTypeAndEntityIdAndHistoricalTargetKeyIsNull(EntityType.FLIGHT, flight.getId())
                .forEach(audit -> {
            audit.setHistoricalTargetKey(flight.getTransferKey());
            audits.save(audit);
        });
    }
}
