package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.flight.FlightContext;
import com.flightlog.backend.model.ModelImageProcessor;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class BackupImportTransferValidator {
    private static final int MAX_EVENT_LENGTH = 2000;
    private static final int CAPACITY_SCALE = 2;
    private static final int CAPACITY_PRECISION = 10;
    private static final int VOLTAGE_SCALE = 3;
    private static final int VOLTAGE_PRECISION = 5;
    private static final int RESISTANCE_SCALE = 9;
    private static final int RESISTANCE_PRECISION = 19;
    private final ModelImageProcessor imageProcessor;
    private final BackupImportBatteryGuideValidator guideValidator;

    BackupImportTransferValidator(ModelImageProcessor imageProcessor, BackupImportBatteryGuideValidator guideValidator) {
        this.imageProcessor = imageProcessor;
        this.guideValidator = guideValidator;
    }

    void validate(BackupDocument document, BackupMergeState state) {
        Set<String> pilots = union(document.pilots().stream().map(BackupDocument.PilotRecord::key).toList(),
                state.pilots().keySet());
        Set<String> models = union(document.models().stream().map(BackupDocument.ModelRecord::key).toList(),
                state.models().keySet());
        Set<String> airfields = union(document.airfields().stream().map(BackupDocument.AirfieldRecord::key).toList(),
                state.airfields().keySet());
        Set<String> batteries = union(document.batteries().stream().map(BackupDocument.BatteryRecord::key).toList(),
                state.batteries().keySet());
        document.flights().forEach(flight -> validateFlight(flight, pilots, models, airfields, batteries));
        document.charges().forEach(charge -> validateCharge(charge, batteries, document, state));
        document.maintenanceEntries().forEach(entry -> validateMaintenance(entry, models));
        document.modelImages().forEach(image -> validateImage(image, models));
        document.pilotImages().forEach(image -> validatePilotImage(image, pilots));
        document.models().forEach(model -> guideValidator.validate(model.batteryCompatibility()));
    }

    private void validateFlight(BackupDocument.FlightRecord flight, Set<String> pilots, Set<String> models,
            Set<String> airfields, Set<String> batteries) {
        validateFlightReferences(flight, pilots, models, airfields, batteries);
        validateFlightDetails(flight);
    }

    private void validateFlightReferences(BackupDocument.FlightRecord flight, Set<String> pilots, Set<String> models,
            Set<String> airfields, Set<String> batteries) {
        requireReference(flight.pilotKey(), pilots, "flight pilotKey");
        requireReference(flight.modelKey(), models, "flight modelKey");
        requireReference(flight.airfieldKey(), airfields, "flight airfieldKey");
        require(flight.batteryKeys() != null && flight.batteryKeys().stream().allMatch(batteries::contains),
                "Versioned flight batteryKeys are unresolved");
        require(new HashSet<>(flight.batteryKeys()).size() == flight.batteryKeys().size(),
                "Versioned flight batteryKeys must be unique");
    }

    private void validateFlightDetails(BackupDocument.FlightRecord flight) {
        require(flight.takeoffAt() != null && flight.durationSeconds() != null && flight.durationSeconds() > 0,
                "Versioned flight data is invalid");
        require(flight.details().takeoffLandingCount() != null && flight.details().takeoffLandingCount() > 0,
                "Versioned flight takeoffLandingCount must be positive");
        require(flight.details().event() == null || flight.details().event().length() <= MAX_EVENT_LENGTH,
                "Versioned flight event is invalid");
        FlightContext.normalize(new FlightContext.Values(
                flight.details().purpose(), flight.details().weather(), flight.details().temperatureCelsius(),
                flight.details().windSpeedKmh(), flight.details().windGustKmh(),
                flight.details().windDirectionDegrees(), flight.details().airPressureHpa(),
                flight.details().humidityPercent(), flight.details().sunDurationSeconds(),
                flight.details().weatherCategory(), flight.details().energyUsedWh(),
                flight.details().fuelUsedMl(), flight.details().motorRunTimeSeconds()), flight.durationSeconds());
    }

    private void validateCharge(BackupDocument.ChargeRecord charge, Set<String> batteryKeys,
            BackupDocument document, BackupMergeState state) {
        requireReference(charge.batteryKey(), batteryKeys, "charge batteryKey");
        Integer cellCount = document.batteries().stream()
                .filter(battery -> battery.key().equals(charge.batteryKey()))
                .map(BackupDocument.BatteryRecord::cellCount).findFirst()
                .orElseGet(() -> state.batteries().get(charge.batteryKey()).getCellCount());
        require(validChargeStructure(charge, cellCount), "Versioned charge data is invalid");
        require(validCapacity(charge) && validVoltages(charge) && validResistances(charge),
                "Versioned charge readings are invalid");
    }

    private boolean validChargeStructure(BackupDocument.ChargeRecord charge, Integer cellCount) {
        return charge.chargedAt() != null && positiveCapacity(charge) && validCellCount(charge, cellCount);
    }

    private boolean positiveCapacity(BackupDocument.ChargeRecord charge) {
        return charge.capacityCharged() != null && charge.capacityCharged().signum() > 0;
    }

    private boolean validCellCount(BackupDocument.ChargeRecord charge, Integer cellCount) {
        return charge.cellVoltages() != null && !charge.cellVoltages().isEmpty()
                && charge.cellVoltages().size() == cellCount;
    }

    private boolean validCapacity(BackupDocument.ChargeRecord charge) {
        return charge.capacityCharged().scale() <= CAPACITY_SCALE
                && charge.capacityCharged().precision() <= CAPACITY_PRECISION;
    }

    private boolean validVoltages(BackupDocument.ChargeRecord charge) {
        return charge.cellVoltages().stream().allMatch(value -> value != null && value.signum() > 0
                && value.scale() <= VOLTAGE_SCALE && value.precision() <= VOLTAGE_PRECISION);
    }

    private boolean validResistances(BackupDocument.ChargeRecord charge) {
        return charge.cellResistances() == null || charge.cellResistances().size() == charge.cellVoltages().size()
                && charge.cellResistances().stream().allMatch(value -> value != null
                && value.signum() > 0 && value.scale() <= RESISTANCE_SCALE
                && value.precision() <= RESISTANCE_PRECISION);
    }

    private void validateMaintenance(BackupDocument.MaintenanceRecord entry, Set<String> models) {
        requireReference(entry.modelKey(), models, "maintenance modelKey");
        require(entry.date() != null && entry.testEntry() != null, "Versioned maintenance data is invalid");
    }

    private void validateImage(BackupDocument.ModelImageRecord image, Set<String> models) {
        requireReference(image.modelKey(), models, "model image modelKey");
        require(image.imageBase64() != null, "Versioned model image content is required");
        try {
            byte[] content = Base64.getDecoder().decode(image.imageBase64());
            require(content.length > 0 && content.length <= ModelImageProcessor.MAX_UPLOAD_BYTES,
                    "Versioned model image exceeds the 5 MiB limit");
            byte[] normalized = imageProcessor.normalize(content);
            require(java.util.Arrays.equals(content, normalized),
                    "Versioned model image must contain exact normalized PNG bytes");
        } catch (IllegalArgumentException exception) {
            throw ApiException.badRequest("Versioned model image is invalid");
        }
    }

    private void validatePilotImage(BackupDocument.PilotImageRecord image, Set<String> pilots) {
        requireReference(image.pilotKey(), pilots, "pilot image pilotKey");
        require(image.imageBase64() != null, "Versioned pilot image content is required");
        try {
            byte[] content = Base64.getDecoder().decode(image.imageBase64());
            require(content.length > 0 && content.length <= ModelImageProcessor.MAX_UPLOAD_BYTES,
                    "Versioned pilot image exceeds the 5 MiB limit");
            byte[] normalized = imageProcessor.normalize(content);
            require(java.util.Arrays.equals(content, normalized),
                    "Versioned pilot image must contain exact normalized PNG bytes");
        } catch (IllegalArgumentException exception) {
            throw ApiException.badRequest("Versioned pilot image is invalid");
        }
    }

    private Set<String> union(java.util.Collection<String> incoming, Set<String> stored) {
        Set<String> result = new HashSet<>(stored);
        result.addAll(incoming);
        return result;
    }

    private void requireReference(String reference, Set<String> known, String field) {
        require(reference != null && known.contains(reference), "Versioned " + field + " is unresolved");
    }

    private void require(boolean valid, String message) {
        if (!valid) {
            throw ApiException.badRequest(message);
        }
    }
}
