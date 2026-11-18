package com.flightlog.backend.datatransfer;

import org.springframework.stereotype.Component;

@Component
class BackupImportDocumentProcessor {
    private final BackupImportDocumentParser parser;
    private final BackupImportDocumentValidator validator;

    BackupImportDocumentProcessor(BackupImportDocumentParser parser, BackupImportDocumentValidator validator) {
        this.parser = parser;
        this.validator = validator;
    }

    BackupDocument parse(byte[] bytes) {
        return parser.parse(bytes);
    }

    void validate(BackupDocument document, BackupMergeState state) {
        validator.validate(document, state);
    }
}
