package com.flightlog.backend.datatransfer;

import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.ModelImage;
import com.flightlog.backend.pilot.PilotImage;
import com.flightlog.backend.pilot.PilotImageRepository;
import java.util.Base64;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class BackupImportRelatedApplier {
    private final BackupImportPersistence persistence;
    private final PilotImageRepository pilotImages;

    BackupImportRelatedApplier(BackupImportPersistence persistence, PilotImageRepository pilotImages) {
        this.persistence = persistence;
        this.pilotImages = pilotImages;
    }

    boolean apply(BackupDocument document, BackupMergeApplyState state, BackupDocument current) {
        boolean chargesChanged = applyCharges(document, state, current);
        boolean maintenanceChanged = applyMaintenance(document, state, current);
        boolean imagesChanged = applyImages(document, state, current);
        boolean pilotImagesChanged = applyPilotImages(document, state, current);
        return chargesChanged || maintenanceChanged || imagesChanged || pilotImagesChanged;
    }

    private boolean applyCharges(BackupDocument document, BackupMergeApplyState state, BackupDocument current) {
        Map<String, BackupDocument.ChargeRecord> old = map(current.charges(), BackupDocument.ChargeRecord::key);
        boolean changed = false;
        for (BackupDocument.ChargeRecord item : document.charges()) {
            if (item.equals(old.get(item.key()))) {
                continue;
            }
            Charge row = state.charges().get(item.key());
            Long batteryId = state.batteries().get(item.batteryKey()).getId();
            if (row == null) {
                row = new Charge(batteryId, item.chargedAt(), item.capacityCharged(),
                        item.cellVoltages(), item.cellResistances());
                row.setTransferKey(item.key());
            }
            row.restoreBackupFields(batteryId, item.chargedAt(), item.capacityCharged(),
                    item.cellVoltages(), item.cellResistances());
            state.charges().put(item.key(), persistence.charges().saveAndFlush(row));
            changed = true;
        }
        return changed;
    }

    private boolean applyMaintenance(BackupDocument document, BackupMergeApplyState state, BackupDocument current) {
        Map<String, BackupDocument.MaintenanceRecord> old = map(current.maintenanceEntries(),
                BackupDocument.MaintenanceRecord::key);
        boolean changed = false;
        for (BackupDocument.MaintenanceRecord item : document.maintenanceEntries()) {
            if (item.equals(old.get(item.key()))) {
                continue;
            }
            MaintenanceEntry row = state.maintenance().get(item.key());
            AircraftModel model = state.models().get(item.modelKey());
            if (row == null) {
                row = new MaintenanceEntry(model, item.date(), item.testEntry());
                row.setTransferKey(item.key());
            } else {
                row.correct(model, item.date(), item.testEntry());
            }
            state.maintenance().put(item.key(), persistence.maintenance().saveAndFlush(row));
            changed = true;
        }
        return changed;
    }

    private boolean applyImages(BackupDocument document, BackupMergeApplyState state, BackupDocument current) {
        Map<String, BackupDocument.ModelImageRecord> old = map(current.modelImages(),
                BackupDocument.ModelImageRecord::key);
        boolean changed = false;
        for (BackupDocument.ModelImageRecord item : document.modelImages()) {
            if (item.equals(old.get(item.key()))) {
                continue;
            }
            byte[] content = Base64.getDecoder().decode(item.imageBase64());
            ModelImage row = state.images().get(item.key());
            if (row == null) {
                row = new ModelImage(state.models().get(item.modelKey()), content);
                row.setTransferKey(item.key());
            } else {
                row.setModel(state.models().get(item.modelKey()));
                row.setContent(content);
            }
            state.images().put(item.key(), persistence.images().saveAndFlush(row));
            changed = true;
        }
        return changed;
    }

    private boolean applyPilotImages(BackupDocument document, BackupMergeApplyState state, BackupDocument current) {
        Map<String, BackupDocument.PilotImageRecord> old = map(current.pilotImages(),
                BackupDocument.PilotImageRecord::key);
        boolean changed = false;
        for (BackupDocument.PilotImageRecord item : document.pilotImages()) {
            if (item.equals(old.get(item.key()))) {
                continue;
            }
            byte[] content = Base64.getDecoder().decode(item.imageBase64());
            PilotImage row = state.pilotImages().get(item.key());
            if (row == null) {
                row = new PilotImage(state.pilots().get(item.pilotKey()), content);
                row.setTransferKey(item.key());
            } else {
                row.setPilot(state.pilots().get(item.pilotKey()));
                row.setContent(content);
            }
            state.pilotImages().put(item.key(), pilotImages.saveAndFlush(row));
            changed = true;
        }
        return changed;
    }

    private <T> Map<String, T> map(java.util.List<T> values, Function<T, String> key) {
        return values.stream().collect(Collectors.toMap(key, value -> value));
    }
}
