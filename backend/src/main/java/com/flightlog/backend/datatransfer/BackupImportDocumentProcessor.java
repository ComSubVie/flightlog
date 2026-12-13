package com.flightlog.backend.datatransfer;

import org.springframework.stereotype.Component;

@Component
class BackupImportDocumentProcessor {
    private final BackupImportDocumentParser parser;
    private final BackupImportDocumentValidator validator;
    private final BackupAeroclubValidator aeroclubValidator;

    BackupImportDocumentProcessor(BackupImportDocumentParser parser, BackupImportDocumentValidator validator,
            BackupAeroclubValidator aeroclubValidator) {
        this.parser = parser;
        this.validator = validator;
        this.aeroclubValidator = aeroclubValidator;
    }

    BackupDocument parse(byte[] bytes) {
        return parser.parse(bytes);
    }

    void validate(BackupDocument document, BackupMergeState state) {
        validator.validate(document, state);
        aeroclubValidator.validateProvenance(document, state);
    }

    /** Rejects a malformed or Replace-mode airfield Merge precondition with 400. */
    void validatePrecondition(BackupDocument document, String mode) {
        aeroclubValidator.validatePrecondition(document, mode);
    }

    /** Rejects a precondition that no longer matches the stored state with 409. */
    void requireCurrent(BackupDocument document, BackupDocument current) {
        aeroclubValidator.requireCurrent(document, current);
    }
}
