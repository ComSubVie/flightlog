package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldMetadata;
import com.flightlog.backend.airfield.AirfieldType;
import com.flightlog.backend.airfield.AirfieldVisibility;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.BatteryCompatibilityRequest;
import com.flightlog.backend.pilot.Pilot;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class BackupImportResourceApplier {
    private final LegacyMergeRepositories repositories;

    BackupImportResourceApplier(LegacyMergeRepositories repositories) {
        this.repositories = repositories;
    }

    boolean apply(BackupDocument document, BackupMergeApplyState state, BackupDocument current, boolean replacing) {
        boolean modelsChanged = applyModels(document, state, current);
        boolean batteriesChanged = applyBatteries(document, state, current);
        boolean airfieldsChanged = applyAirfields(document, state, current, replacing);
        return modelsChanged || batteriesChanged || airfieldsChanged;
    }

    private boolean applyModels(BackupDocument document, BackupMergeApplyState state, BackupDocument current) {
        Map<String, BackupDocument.ModelRecord> old = map(current.models(), BackupDocument.ModelRecord::key);
        boolean changed = false;
        for (BackupDocument.ModelRecord item : document.models()) {
            if (item.equals(old.get(item.key()))) {
                continue;
            }
            List<Pilot> associated = item.pilotKeys().stream().map(state.pilots()::get).toList();
            AircraftModel row = state.models().get(item.key());
            if (row == null) {
                row = new AircraftModel(associated.getFirst(), item.name(), item.buildDate(), item.status(), item.type());
                row.setTransferKey(item.key());
            } else {
                row.update(item.name(), item.buildDate(), item.status(), item.type(), null);
            }
            row.replacePilots(associated);
            row.setBatteryCompatibility(toRequest(item.batteryCompatibility()));
            state.models().put(item.key(), repositories.models().saveAndFlush(row));
            changed = true;
        }
        return changed;
    }

    private BatteryCompatibilityRequest toRequest(com.flightlog.backend.model.BatteryCompatibilityResponse value) {
        if (value == null) {
            return null;
        }
        return new BatteryCompatibilityRequest(integer(value.minCells()), integer(value.maxCells()),
                value.minCapacity(), value.maxCapacity(), value.minWeightGrams(), value.maxWeightGrams());
    }

    private BigDecimal integer(Integer value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }

    private boolean applyBatteries(BackupDocument document, BackupMergeApplyState state, BackupDocument current) {
        Map<String, BackupDocument.BatteryRecord> old = map(current.batteries(), BackupDocument.BatteryRecord::key);
        boolean changed = false;
        for (BackupDocument.BatteryRecord item : document.batteries()) {
            if (item.equals(old.get(item.key()))) {
                continue;
            }
            Battery row = state.batteries().get(item.key());
            if (row == null) {
                row = new Battery(state.pilots().get(item.pilotKey()), item.name(), item.cellCount(), item.capacity(),
                        item.cRating());
                row.setTransferKey(item.key());
            }
            row.restoreBackupFields(new Battery.BackupValues(state.pilots().get(item.pilotKey()), item.name(),
                    item.cellCount(), item.capacity(), item.cRating(), item.weightGrams(), item.cycles(),
                    item.purchaseDate(), item.status()));
            state.batteries().put(item.key(), repositories.batteries().saveAndFlush(row));
            changed = true;
        }
        return changed;
    }

    private boolean applyAirfields(BackupDocument document, BackupMergeApplyState state, BackupDocument current,
            boolean replacing) {
        Map<String, BackupDocument.AirfieldRecord> old = replacing ? Map.of()
                : map(current.airfields(), BackupDocument.AirfieldRecord::key);
        boolean changed = false;
        for (BackupDocument.AirfieldRecord item : document.airfields()) {
            BackupDocument.AirfieldRecord previous = old.get(item.key());
            changed |= applyAirfield(item, previous, state);
        }
        return changed;
    }

    private boolean applyAirfield(BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous,
            BackupMergeApplyState state) {
        AirfieldMetadata.Values metadata = effectiveMetadata(item, previous);
        List<String> shareKeys = effectiveShares(item, previous);
        BackupDocument.AirfieldRecord effective = new BackupDocument.AirfieldRecord(item.key(), item.name(),
                new BackupDocument.AirfieldRecord.Coordinates(item.latitude(), item.longitude()), metadata,
                new BackupDocument.AirfieldRecord.Privacy(
                        effectiveOwnerKey(item, previous), effectiveVisibility(item, previous)));
        effective.setSharedPilotKeysForExport(shareKeys);
        if (effective.equals(previous)) {
            return false;
        }
        Airfield row = state.airfields().get(item.key());
        if (row == null) {
            row = new Airfield(item.name(), item.latitude(), item.longitude(), metadata);
            row.setTransferKey(item.key());
        } else {
            row.update(item.name(), item.latitude(), item.longitude(), metadata);
        }
        String ownerKey = effective.ownerPilotKey();
        row.updatePrivacy(ownerKey == null ? null : state.pilots().get(ownerKey), effective.visibility());
        row.replaceShares(new java.util.LinkedHashSet<>(shareKeys.stream().map(state.pilots()::get).toList()));
        state.airfields().put(item.key(), repositories.airfields().saveAndFlush(row));
        return true;
    }

    private List<String> effectiveShares(BackupDocument.AirfieldRecord item,
            BackupDocument.AirfieldRecord previous) {
        if (item.sharedPilotKeysPresent()) {
            return item.sharedPilotKeys() == null ? List.of() : item.sharedPilotKeys();
        }
        return previous == null || previous.sharedPilotKeys() == null
                ? List.of() : previous.sharedPilotKeys();
    }

    private String effectiveOwnerKey(
            BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        return item.ownerPilotKeyPresent() ? item.ownerPilotKey()
                : previous == null ? null : previous.ownerPilotKey();
    }

    private AirfieldVisibility effectiveVisibility(
            BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        if (item.visibilityPresent()) {
            return item.visibility();
        }
        return previous == null || previous.visibility() == null
                ? AirfieldVisibility.PUBLIC : previous.visibility();
    }

    private AirfieldMetadata.Values effectiveMetadata(
            BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        return new AirfieldMetadata.Values(
                elevation(item, previous),
                types(item, previous),
                AirfieldMetadata.normalizeWebsiteUrl(website(item, previous)),
                AirfieldMetadata.normalizeMadbId(madbId(item, previous)));
    }

    private Double elevation(BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        if (item.elevationMetersPresent()) {
            return AirfieldMetadata.validateElevation(item.elevationMeters());
        }
        return previous == null ? null : previous.elevationMeters();
    }

    private Set<AirfieldType> types(BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        if (item.typesPresent()) {
            return AirfieldMetadata.normalizeTypes(item.types());
        }
        return previous == null || previous.types() == null
                ? Set.of()
                : AirfieldMetadata.normalizeTypes(previous.types());
    }

    private String website(BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        if (item.websiteUrlPresent()) {
            return item.websiteUrl();
        }
        return previous == null ? null : previous.websiteUrl();
    }

    private String madbId(BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        if (item.madbIdPresent()) {
            return item.madbId();
        }
        return previous == null ? null : previous.madbId();
    }

    private <T> Map<String, T> map(List<T> values, java.util.function.Function<T, String> key) {
        return values.stream().collect(java.util.stream.Collectors.toMap(key, value -> value));
    }
}
