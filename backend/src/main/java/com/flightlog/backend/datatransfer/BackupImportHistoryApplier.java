package com.flightlog.backend.datatransfer;

import org.springframework.stereotype.Component;

@Component
class BackupImportHistoryApplier {
    private final BackupImportRelatedApplier relatedApplier;
    private final BackupImportActivityApplier activityApplier;

    BackupImportHistoryApplier(BackupImportRelatedApplier relatedApplier,
            BackupImportActivityApplier activityApplier) {
        this.relatedApplier = relatedApplier;
        this.activityApplier = activityApplier;
    }

    boolean apply(BackupDocument document, BackupMergeApplyState state, BackupDocument current) {
        boolean relatedChanged = relatedApplier.apply(document, state, current);
        boolean activityChanged = activityApplier.apply(document, state, current);
        return relatedChanged || activityChanged;
    }
}
