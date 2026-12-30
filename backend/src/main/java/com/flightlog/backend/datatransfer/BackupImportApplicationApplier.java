package com.flightlog.backend.datatransfer;

import com.flightlog.backend.pilot.PilotImageRepository;
import com.flightlog.backend.user.UserAccount;
import org.springframework.stereotype.Component;

@Component
class BackupImportApplicationApplier {
    private final BackupMergeRepositories core;
    private final BackupImportPersistence history;
    private final PilotImageRepository pilotImages;
    private final BackupImportStateReader stateReader;
    private final BackupImportDocumentApplier documentApplier;

    BackupImportApplicationApplier(BackupMergeRepositories core, BackupImportPersistence history,
            PilotImageRepository pilotImages, BackupImportStateReader stateReader,
            BackupImportDocumentApplier documentApplier) {
        this.core = core;
        this.history = history;
        this.pilotImages = pilotImages;
        this.stateReader = stateReader;
        this.documentApplier = documentApplier;
    }

    boolean merge(BackupDocument document, BackupMergeState state, UserAccount actor) {
        return documentApplier.apply(document, state, actor, false);
    }

    void replace(BackupDocument document) {
        history.attachments().deleteAll();
        history.comments().deleteAll();
        history.audits().deleteAll();
        history.charges().deleteAll();
        history.maintenance().deleteAll();
        history.images().deleteAll();
        pilotImages.deleteAll();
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
