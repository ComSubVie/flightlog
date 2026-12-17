package com.flightlog.backend.datatransfer;

import com.flightlog.backend.audit.AuditEntry;
import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.comment.Comment;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.model.ModelImage;
import com.flightlog.backend.pilot.PilotImage;
import com.flightlog.backend.pilot.PilotImageRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;

@Component
class BackupImportStateReader {
    private final BackupExportService exportService;
    private final BackupMergeRepositories coreRepositories;
    private final BackupImportPersistence persistence;
    private final PilotImageRepository pilotImages;
    private final BackupMergeStateFingerprint fingerprint;

    BackupImportStateReader(BackupExportService exportService, BackupMergeRepositories coreRepositories,
            BackupImportPersistence persistence, PilotImageRepository pilotImages,
            BackupMergeStateFingerprint fingerprint) {
        this.exportService = exportService;
        this.coreRepositories = coreRepositories;
        this.persistence = persistence;
        this.pilotImages = pilotImages;
        this.fingerprint = fingerprint;
    }

    BackupMergeState read() {
        return new BackupMergeState(exportService.export(),
                index(coreRepositories.users().findAll(), com.flightlog.backend.user.UserAccount::getTransferKey),
                index(coreRepositories.pilots().findAll(), com.flightlog.backend.pilot.Pilot::getTransferKey),
                index(coreRepositories.models().findAll(), com.flightlog.backend.model.AircraftModel::getTransferKey),
                index(coreRepositories.batteries().findAll(), com.flightlog.backend.battery.Battery::getTransferKey),
                index(coreRepositories.airfields().findAll(), com.flightlog.backend.airfield.Airfield::getTransferKey),
                index(coreRepositories.flights().findAll(), com.flightlog.backend.flight.Flight::getTransferKey),
                index(persistence.charges().findAll(), Charge::getTransferKey),
                index(persistence.maintenance().findAll(), MaintenanceEntry::getTransferKey),
                index(persistence.images().findAll(), ModelImage::getTransferKey),
                index(pilotImages.findAll(), PilotImage::getTransferKey),
                index(persistence.comments().findAll(), Comment::getTransferKey),
                index(persistence.audits().findAll(), AuditEntry::getTransferKey));
    }

    String fingerprint(BackupMergeState state) {
        return fingerprint.create(state);
    }

    void lockFlightWrites() {
        coreRepositories.models().findAllForFlightWriteLock();
    }

    BackupMergeState empty() {
        BackupDocument document = new BackupDocument(1, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null);
        return new BackupMergeState(document, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
    }

    private <T> Map<String, T> index(List<T> records, Function<T, String> key) {
        Map<String, T> result = new LinkedHashMap<>();
        for (T row : records) {
            String stableKey = key.apply(row);
            if (stableKey == null || stableKey.isBlank() || result.putIfAbsent(stableKey, row) != null) {
                throw ApiException.conflict("Stored transfer identities are unavailable");
            }
        }
        return result;
    }
}
