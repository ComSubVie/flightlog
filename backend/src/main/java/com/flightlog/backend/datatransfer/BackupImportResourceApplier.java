package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldMetadata;
import com.flightlog.backend.airfield.AirfieldType;
import com.flightlog.backend.airfield.AirfieldVisibility;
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
    private final BackupMergeRepositories repositories;
    private final BackupBatteryApplier batteries;

    BackupImportResourceApplier(BackupMergeRepositories repositories, BackupBatteryApplier batteries) {
        this.repositories = repositories;
        this.batteries = batteries;
    }

    boolean apply(BackupDocument document, BackupMergeApplyState state, BackupDocument current, boolean replacing) {
        boolean modelsChanged = applyModels(document, state, current);
        boolean batteriesChanged = batteries.apply(document, state, current, replacing);
        boolean airfieldsChanged = applyAirfields(document, state, current, replacing);
        return modelsChanged || batteriesChanged || airfieldsChanged;
    }

    private boolean applyModels(BackupDocument document, BackupMergeApplyState state, BackupDocument current) {
        Map<String, BackupDocument.ModelRecord> old = map(current.models(), BackupDocument.ModelRecord::key);
        boolean changed = false;
        for (BackupDocument.ModelRecord item : document.models()) {
            BackupDocument.ModelRecord previous = old.get(item.key());
            BackupDocument.ModelRecord effective = effectiveModel(item, previous);
            if (effective.equals(previous)) {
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
            row.setMetadata(new com.flightlog.backend.model.ModelMetadata.Values(effective.wingspanMm(),
                    effective.lengthMm(), effective.weightGrams(), effective.manufacturer(),
                    effective.sourceUrl(), effective.notes()));
            state.models().put(item.key(), repositories.models().saveAndFlush(row));
            changed = true;
        }
        return changed;
    }

    static BackupDocument.ModelRecord effectiveModel(BackupDocument.ModelRecord item,
            BackupDocument.ModelRecord previous) {
        com.flightlog.backend.model.ModelMetadata.Values metadata =
                com.flightlog.backend.model.ModelMetadata.normalize(new com.flightlog.backend.model.ModelMetadata.Input(
                        chooseInteger(item.wingspanMmPresent(), item.wingspanMm(),
                                previous == null ? null : previous.wingspanMm()),
                        chooseInteger(item.lengthMmPresent(), item.lengthMm(),
                                previous == null ? null : previous.lengthMm()),
                        chooseWeight(item, previous),
                        chooseText(item.manufacturerPresent(), item.manufacturer(),
                                previous == null ? null : previous.manufacturer()),
                        chooseText(item.sourceUrlPresent(), item.sourceUrl(),
                                previous == null ? null : previous.sourceUrl()),
                        chooseText(item.notesPresent(), item.notes(),
                                previous == null ? null : previous.notes())));
        BackupDocument.ModelRecord effective = new BackupDocument.ModelRecord();
        effective.setKey(item.key());
        effective.setName(item.name());
        effective.setBuildDate(item.buildDate());
        effective.setType(item.type());
        effective.setStatus(item.status());
        effective.setPilotKeys(item.pilotKeys());
        effective.setBatteryCompatibility(item.batteryCompatibility());
        effective.setWingspanMm(metadata.wingspanMm());
        effective.setLengthMm(metadata.lengthMm());
        effective.setWeightGrams(metadata.weightGrams());
        effective.setManufacturer(metadata.manufacturer());
        effective.setSourceUrl(metadata.sourceUrl());
        effective.setNotes(metadata.notes());
        return effective;
    }

    private static Integer chooseInteger(boolean present, Integer incoming, Integer previous) {
        return present ? incoming : previous;
    }

    private static String chooseText(boolean present, String incoming, String previous) {
        return present ? incoming : previous;
    }

    private static BigDecimal chooseWeight(BackupDocument.ModelRecord item,
            BackupDocument.ModelRecord previous) {
        if (!item.weightGramsPresent()) {
            return previous == null ? null : previous.weightGrams();
        }
        BigDecimal incoming = item.weightGrams();
        BigDecimal stored = previous == null ? null : previous.weightGrams();
        if (incoming != null && stored != null && incoming.compareTo(stored) == 0) {
            return stored;
        }
        return incoming;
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

    static BackupDocument.AirfieldRecord effectiveAirfield(
            BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        AirfieldMetadata.Values metadata = effectiveMetadata(item, previous);
        BackupDocument.AirfieldRecord effective = new BackupDocument.AirfieldRecord(item.key(), item.name(),
                new BackupDocument.AirfieldRecord.Coordinates(item.latitude(), item.longitude()), metadata,
                new BackupDocument.AirfieldRecord.Privacy(
                        effectiveOwnerKey(item, previous), effectiveVisibility(item, previous)));
        effective.setSharedPilotKeysForExport(effectiveShares(item, previous));
        effective.setAeroclubForExport(BackupAeroclubMapper.effective(item, previous));
        return effective;
    }

    private boolean applyAirfield(BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous,
            BackupMergeApplyState state) {
        BackupDocument.AirfieldRecord effective = effectiveAirfield(item, previous);
        AirfieldMetadata.Values metadata = new AirfieldMetadata.Values(effective.elevationMeters(),
                effective.types(), effective.websiteUrl(), effective.madbId());
        List<String> shareKeys = effective.sharedPilotKeys();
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
        row.setAeroclub(BackupAeroclubMapper.toSource(effective.aeroclub()));
        row.updatePrivacy(ownerKey == null ? null : state.pilots().get(ownerKey), effective.visibility());
        row.replaceShares(new java.util.LinkedHashSet<>(shareKeys.stream().map(state.pilots()::get).toList()));
        state.airfields().put(item.key(), repositories.airfields().saveAndFlush(row));
        return true;
    }

    private static List<String> effectiveShares(BackupDocument.AirfieldRecord item,
            BackupDocument.AirfieldRecord previous) {
        if (item.sharedPilotKeysPresent()) {
            return item.sharedPilotKeys() == null ? List.of() : item.sharedPilotKeys();
        }
        return previous == null || previous.sharedPilotKeys() == null
                ? List.of() : previous.sharedPilotKeys();
    }

    private static String effectiveOwnerKey(
            BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        return item.ownerPilotKeyPresent() ? item.ownerPilotKey()
                : previous == null ? null : previous.ownerPilotKey();
    }

    private static AirfieldVisibility effectiveVisibility(
            BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        if (item.visibilityPresent()) {
            return item.visibility();
        }
        return previous == null || previous.visibility() == null
                ? AirfieldVisibility.PUBLIC : previous.visibility();
    }

    private static AirfieldMetadata.Values effectiveMetadata(
            BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        return new AirfieldMetadata.Values(
                elevation(item, previous),
                types(item, previous),
                website(item, previous),
                AirfieldMetadata.normalizeMadbId(madbId(item, previous)));
    }

    private static Double elevation(BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        if (item.elevationMetersPresent()) {
            return AirfieldMetadata.validateElevation(item.elevationMeters());
        }
        return previous == null ? null : previous.elevationMeters();
    }

    private static Set<AirfieldType> types(BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        if (item.typesPresent()) {
            return AirfieldMetadata.normalizeTypes(item.types());
        }
        return previous == null || previous.types() == null
                ? Set.of()
                : AirfieldMetadata.normalizeTypes(previous.types());
    }

    private static String website(BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        if (item.websiteUrlPresent()) {
            return AirfieldMetadata.normalizeAirfieldWebsiteUrl(item.websiteUrl());
        }
        // A stored legacy value is kept as it is, even when it has an IP host.
        return previous == null ? null : AirfieldMetadata.normalizeWebsiteUrl(previous.websiteUrl());
    }

    private static String madbId(BackupDocument.AirfieldRecord item, BackupDocument.AirfieldRecord previous) {
        if (item.madbIdPresent()) {
            return item.madbId();
        }
        return previous == null ? null : previous.madbId();
    }

    private <T> Map<String, T> map(List<T> values, java.util.function.Function<T, String> key) {
        return values.stream().collect(java.util.stream.Collectors.toMap(key, value -> value));
    }
}
