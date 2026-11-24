package com.flightlog.backend.datatransfer;

import com.flightlog.backend.user.UserAccount;
import org.springframework.stereotype.Component;

@Component
class BackupImportDocumentApplier {
    private final BackupImportPeopleApplier peopleApplier;
    private final BackupImportResourceApplier resourceApplier;
    private final BackupImportFlightApplier flightApplier;
    private final BackupImportHistoryApplier historyApplier;
    private final BackupImportLocalAuditWriter auditWriter;

    BackupImportDocumentApplier(BackupImportPeopleApplier peopleApplier,
            BackupImportResourceApplier resourceApplier, BackupImportFlightApplier flightApplier,
            BackupImportHistoryApplier historyApplier, BackupImportLocalAuditWriter auditWriter) {
        this.peopleApplier = peopleApplier;
        this.resourceApplier = resourceApplier;
        this.flightApplier = flightApplier;
        this.historyApplier = historyApplier;
        this.auditWriter = auditWriter;
    }

    boolean apply(BackupDocument document, BackupMergeState current, UserAccount actor, boolean replacing) {
        BackupMergeApplyState state = new BackupMergeApplyState(current);
        boolean peopleChanged = peopleApplier.apply(document, state, current.document(), replacing);
        boolean resourcesChanged = resourceApplier.apply(document, state, current.document(), replacing);
        boolean flightsChanged = flightApplier.apply(document, state, current.document());
        boolean historyChanged = historyApplier.apply(document, state, current.document());
        boolean changed = peopleChanged || resourcesChanged || flightsChanged || historyChanged;
        if (changed && !replacing) {
            auditWriter.record(state.users().get(actor.getTransferKey()));
        }
        return changed;
    }
}
