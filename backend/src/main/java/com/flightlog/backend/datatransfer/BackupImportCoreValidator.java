package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.AirfieldMetadata;
import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.dev.DevSeedValidator;
import com.flightlog.backend.flight.FlightOverlapValidator;
import com.flightlog.backend.user.UserRole;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class BackupImportCoreValidator {
    private final DevSeedValidator validator;
    private final BackupBatteryMetadataValidator batteryValidator;

    BackupImportCoreValidator(DevSeedValidator validator, BackupBatteryMetadataValidator batteryValidator) {
        this.validator = validator;
        this.batteryValidator = batteryValidator;
    }

    void validate(BackupDocument document, BackupMergeState state) {
        validateAirfields(document, state);
        batteryValidator.validate(document);
        BackupModelMetadataValidator.validate(document);
        validateBackupRecords(document, state);
        validateFlightOverlaps(document, state);
    }

    private void validateBackupRecords(BackupDocument document, BackupMergeState state) {
        DevSeedData data = asValidationData(document);
        try {
            validator.validateVersionedBackup(data, references(state));
        } catch (RuntimeException exception) {
            throw com.flightlog.backend.common.web.ApiException.badRequest("Versioned backup data failed validation");
        }
    }

    private void validateFlightOverlaps(BackupDocument document, BackupMergeState state) {
        Map<String, BackupDocument.FlightRecord> incoming = document.flights().stream()
                .collect(Collectors.toMap(BackupDocument.FlightRecord::key, flight -> flight));
        List<FlightOverlapValidator.FlightInterval> resulting = state.flights().values().stream()
                .filter(flight -> !incoming.containsKey(flight.getTransferKey()))
                .map(flight -> new FlightOverlapValidator.FlightInterval(flight.getTransferKey(),
                        flight.getModel().getTransferKey(), flight.getTakeoffAt(), flight.getDurationSeconds()))
                .collect(Collectors.toCollection(java.util.ArrayList::new));
        incoming.values().forEach(flight -> {
            requireTakeoff(flight);
            resulting.add(new FlightOverlapValidator.FlightInterval(flight.key(), flight.modelKey(),
                    flight.takeoffAt(), requiredDuration(flight)));
        });
        FlightOverlapValidator.requireNoOverlap(resulting);
    }

    private void validateAirfields(BackupDocument document, BackupMergeState state) {
        java.util.Set<String> pilotKeys = new java.util.HashSet<>(state.pilots().keySet());
        document.pilots().forEach(pilot -> pilotKeys.add(pilot.key()));
        for (BackupDocument.AirfieldRecord field : document.airfields()) {
            validateAirfieldMetadata(field);
            validateAirfieldOwner(field, pilotKeys);
            validateAirfieldShares(field, pilotKeys);
            validateAirfieldVisibility(field);
        }
    }

    private void validateAirfieldShares(BackupDocument.AirfieldRecord field, java.util.Set<String> pilotKeys) {
        if (!field.sharedPilotKeysPresent()) {
            return;
        }
        if (field.sharedPilotKeys() == null
                || field.sharedPilotKeys().stream().distinct().count() != field.sharedPilotKeys().size()
                || field.sharedPilotKeys().stream().anyMatch(key -> !pilotKeys.contains(key))) {
            throw com.flightlog.backend.common.web.ApiException.badRequest(
                    "Airfield share pilot keys must be existing and unique");
        }
    }

    private void validateAirfieldMetadata(BackupDocument.AirfieldRecord field) {
        AirfieldMetadata.validateElevation(field.elevationMeters());
        if (field.typesPresent() && field.types() != null) {
            AirfieldMetadata.normalizeTypes(field.types());
        }
        AirfieldMetadata.normalizeAirfieldWebsiteUrl(field.websiteUrl());
        AirfieldMetadata.normalizeMadbId(field.madbId());
    }

    private void validateAirfieldOwner(BackupDocument.AirfieldRecord field, java.util.Set<String> pilotKeys) {
        if (field.ownerPilotKeyPresent() && field.ownerPilotKey() != null
                && !pilotKeys.contains(field.ownerPilotKey())) {
            throw com.flightlog.backend.common.web.ApiException.badRequest("Airfield owner pilot key does not resolve");
        }
    }

    private void validateAirfieldVisibility(BackupDocument.AirfieldRecord field) {
        if (field.visibilityPresent() && field.visibility() == null) {
            throw com.flightlog.backend.common.web.ApiException.badRequest("Airfield visibility must not be null");
        }
    }

    private void requireTakeoff(BackupDocument.FlightRecord flight) {
        if (flight.takeoffAt() == null) {
            throw com.flightlog.backend.common.web.ApiException.badRequest("Versioned flight data is invalid");
        }
    }

    private Integer requiredDuration(BackupDocument.FlightRecord flight) {
        if (flight.durationSeconds() == null || flight.durationSeconds() <= 0) {
            throw com.flightlog.backend.common.web.ApiException.badRequest("Versioned flight data is invalid");
        }
        return flight.durationSeconds();
    }

    private DevSeedData asValidationData(BackupDocument document) {
        return new DevSeedData(
                document.users().stream().map(user -> new DevSeedData.User(user.key(), user.username(),
                        "SnapshotPassword2026!", user.role(),
                        user.namePresent() ? user.name() : user.username(),
                        user.emailPresent() ? user.email() : null)).toList(),
                document.pilots().stream().map(pilot -> new DevSeedData.Pilot(pilot.key(), pilot.name(),
                        pilot.description(), pilot.registration(), pilot.managerKeys())).toList(),
                document.models().stream().map(model -> new DevSeedData.Model(model.key(), model.name(),
                        model.buildDate(), model.status(), model.type(), model.pilotKeys(), model.wingspanMm(),
                        model.lengthMm(), model.weightGrams(), model.manufacturer(), model.sourceUrl(),
                        model.notes())).toList(),
                document.batteries().stream().map(battery -> new DevSeedData.Battery(battery.key(),
                        null, battery.pilotKeys(), battery.name(), battery.cellCount(), battery.capacity(),
                        battery.cRating(), battery.cycles(), battery.purchaseDate(), battery.status())).toList(),
                document.airfields().stream().map(field -> new DevSeedData.Airfield(field.key(), field.name(),
                        field.latitude(), field.longitude())).toList(),
                List.of());
    }

    private DevSeedValidator.MergeReferences references(BackupMergeState state) {
        Map<String, UserRole> users = new HashMap<>();
        state.users().forEach((key, user) -> users.put(key, user.getRole()));
        Map<String, List<String>> models = state.models().entrySet().stream().collect(Collectors.toMap(
                Map.Entry::getKey, item -> item.getValue().getPilots().stream()
                        .map(com.flightlog.backend.pilot.Pilot::getTransferKey).toList()));
        Map<String, DevSeedValidator.BatteryReference> batteries = state.batteries().entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, item ->
                        new DevSeedValidator.BatteryReference(item.getValue().getPilots().stream()
                                .map(com.flightlog.backend.pilot.Pilot::getTransferKey).toList(),
                                item.getValue().getStatus())));
        return new DevSeedValidator.MergeReferences(users, state.pilots().keySet(), models, batteries,
                state.airfields().keySet());
    }
}
