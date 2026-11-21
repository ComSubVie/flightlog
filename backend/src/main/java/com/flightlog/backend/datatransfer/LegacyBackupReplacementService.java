package com.flightlog.backend.datatransfer;

import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.dev.DevSeedValidator;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.flight.FlightOverlapValidator;
import org.springframework.stereotype.Service;

@Service
class LegacyBackupReplacementService {
    private final BackupImportDocumentService documentService;
    private final LegacyBackupDocumentAdapter documentAdapter;
    private final DevSeedValidator legacyValidator;

    LegacyBackupReplacementService(BackupImportDocumentService documentService,
            LegacyBackupDocumentAdapter documentAdapter, DevSeedValidator legacyValidator) {
        this.documentService = documentService;
        this.documentAdapter = documentAdapter;
        this.legacyValidator = legacyValidator;
    }

    LegacyMergePreviewResponse preview(DevSeedData data, byte[] originalBytes) {
        validateOriginalLegacyData(data);
        return documentService.previewReplacement(documentAdapter.convert(data), originalBytes);
    }

    LegacyMergeImportResponse importFile(DevSeedData data, byte[] originalBytes,
            String previewToken, Boolean confirmReplace) {
        validateOriginalLegacyData(data);
        return documentService.importReplacement(documentAdapter.convert(data), originalBytes,
                previewToken, confirmReplace);
    }

    private void validateOriginalLegacyData(DevSeedData data) {
        try {
            legacyValidator.validateForMerge(data, DevSeedValidator.MergeReferences.empty());
        } catch (IllegalStateException exception) {
            throw ApiException.badRequest("Legacy seed data failed validation");
        }
        FlightOverlapValidator.requireNoOverlap(data.flights().stream()
                .map(flight -> new FlightOverlapValidator.FlightInterval(flight.key(),
                        flight.references().modelKey(), flight.details().takeoffAt(),
                        flight.details().durationSeconds()))
                .toList());
    }
}
