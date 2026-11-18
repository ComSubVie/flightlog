package com.flightlog.backend.datatransfer;

import com.flightlog.backend.dev.DevSeedData;
import org.springframework.stereotype.Service;

@Service
class LegacyBackupReplacementService {
    private final BackupImportDocumentService documentService;
    private final LegacyBackupDocumentAdapter documentAdapter;

    LegacyBackupReplacementService(BackupImportDocumentService documentService,
            LegacyBackupDocumentAdapter documentAdapter) {
        this.documentService = documentService;
        this.documentAdapter = documentAdapter;
    }

    LegacyMergePreviewResponse preview(DevSeedData data, byte[] originalBytes) {
        return documentService.previewReplacement(documentAdapter.convert(data), originalBytes);
    }

    LegacyMergeImportResponse importFile(DevSeedData data, byte[] originalBytes,
            String previewToken, Boolean confirmReplace) {
        return documentService.importReplacement(documentAdapter.convert(data), originalBytes,
                previewToken, confirmReplace);
    }
}
