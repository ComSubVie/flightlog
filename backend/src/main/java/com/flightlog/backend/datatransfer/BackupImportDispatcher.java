package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import java.io.IOException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class BackupImportDispatcher {
    private final BackupImportDocumentParser parser;
    private final BackupImportDocumentService documentService;
    private final LegacyBackupImportService legacyService;

    public BackupImportDispatcher(BackupImportDocumentParser parser, BackupImportDocumentService documentService,
            LegacyBackupImportService legacyService) {
        this.parser = parser;
        this.documentService = documentService;
        this.legacyService = legacyService;
    }

    public LegacyMergePreviewResponse preview(MultipartFile file, String mode) {
        requireMode(mode);
        return isVersioned(file) ? documentService.preview(file, mode) : legacyService.preview(file, mode);
    }

    public LegacyMergeImportResponse importFile(MultipartFile file, String mode, String previewToken) {
        return importFile(file, mode, previewToken, false);
    }

    public LegacyMergeImportResponse importFile(MultipartFile file, String mode, String previewToken,
            Boolean confirmReplace) {
        requireMode(mode);
        return isVersioned(file) ? documentService.importDocument(file, mode, previewToken, confirmReplace)
                : legacyService.importLegacy(file, mode, previewToken, confirmReplace);
    }

    private boolean isVersioned(MultipartFile file) {
        if (file == null) {
            return false;
        }
        try {
            return parser.isVersioned(file.getBytes());
        } catch (IOException exception) {
            throw ApiException.badRequest("Backup file could not be read");
        }
    }

    private void requireMode(String mode) {
        if (!"merge".equals(mode) && !"replace".equals(mode)) {
            throw ApiException.badRequest("Mode must be merge or replace");
        }
    }
}
