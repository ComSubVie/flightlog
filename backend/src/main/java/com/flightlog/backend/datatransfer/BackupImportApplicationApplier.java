package com.flightlog.backend.datatransfer;

import com.flightlog.backend.user.UserAccount;
import org.springframework.stereotype.Component;

@Component
class BackupImportApplicationApplier {
    private final LegacyMergeRepositories core;
    private final BackupImportPersistence history;
    private final BackupImportStateReader stateReader;
    private final BackupImportDocumentApplier documentApplier;

    BackupImportApplicationApplier(LegacyMergeRepositories core, BackupImportPersistence history,
            BackupImportStateReader stateReader, BackupImportDocumentApplier documentApplier) {
        this.core = core;
        this.history = history;
        this.stateReader = stateReader;
        this.documentApplier = documentApplier;
    }

    boolean merge(BackupDocument document, BackupMergeState state, UserAccount actor) {
        return documentApplier.apply(document, state, actor, false);
    }

    void replace(BackupDocument document) {
        history.comments().deleteAll();
        history.audits().deleteAll();
        history.charges().deleteAll();
        history.maintenance().deleteAll();
        history.images().deleteAll();
        core.flights().deleteAll();
        core.models().deleteAll();
        core.batteries().deleteAll();
        core.airfields().deleteAll();
        core.pilots().deleteAll();
        core.users().deleteAll();
        core.users().flush();
        documentApplier.apply(document, stateReader.empty(), null, true);
    }
}
