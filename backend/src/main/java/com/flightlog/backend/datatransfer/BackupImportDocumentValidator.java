package com.flightlog.backend.datatransfer;

import org.springframework.stereotype.Component;

@Component
class BackupImportDocumentValidator {
    private final BackupImportCoreValidator coreValidator;
    private final BackupImportTransferValidator transferValidator;
    private final BackupImportTargetValidator targetValidator;
    private final BackupImportIdentityValidator identityValidator;
    private final BackupImportHistoryValidator historyValidator;

    BackupImportDocumentValidator(BackupImportCoreValidator coreValidator,
            BackupImportTransferValidator transferValidator,
            BackupImportTargetValidator targetValidator, BackupImportIdentityValidator identityValidator,
            BackupImportHistoryValidator historyValidator) {
        this.coreValidator = coreValidator;
        this.transferValidator = transferValidator;
        this.targetValidator = targetValidator;
        this.identityValidator = identityValidator;
        this.historyValidator = historyValidator;
    }

    void validate(BackupDocument document, BackupMergeState state) {
        coreValidator.validate(document, state);
        identityValidator.validate(document, state);
        transferValidator.validate(document, state);
        historyValidator.validate(document);
        targetValidator.validate(document, state);
    }
}
