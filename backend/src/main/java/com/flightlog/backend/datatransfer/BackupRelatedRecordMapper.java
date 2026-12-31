package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.flight.FlightContext;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class BackupRelatedRecordMapper {
    private static final Comparator<String> KEY_ORDER = Comparator.naturalOrder();

    List<BackupDocument.FlightRecord> flights(BackupSnapshot snapshot, BackupReferenceIndex references) {
        return snapshot.flights().stream()
                .map(flight -> new BackupDocument.FlightRecord(
                        references.key(flight),
                        references.keyFor(EntityType.PILOT, flight.getPilot().getId()),
                        references.keyFor(EntityType.AIRFIELD, flight.getAirfield().getId()),
                        references.keyFor(EntityType.MODEL, flight.getModel().getId()),
                        references.sortedKeys(flight.getBatteries(), EntityType.BATTERY),
                        flight.getTakeoffAt(),
                        flight.getDurationSeconds(),
                        new BackupDocument.FlightDetails(flight.getTakeoffLandingCount(), flight.getEvent(),
                                flight.getBatteryConnectionMode(), flight.getPurpose(), flight.getWeather(),
                                decimal(flight.getTemperatureCelsius()), decimal(flight.getWindSpeedKmh()),
                                decimal(flight.getWindGustKmh()), flight.getWindDirectionDegrees(),
                                decimal(flight.getAirPressureHpa()), decimal(flight.getHumidityPercent()),
                                flight.getSunDurationSeconds(),
                                FlightContext.weatherCategoryFromStored(flight.getWeatherCategory()),
                                decimal(flight.getEnergyUsedWh()), decimal(flight.getFuelUsedMl()),
                                flight.getMotorRunTimeSeconds())))
                .sorted(Comparator.comparing(BackupDocument.FlightRecord::key, KEY_ORDER))
                .toList();
    }

    private static BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    List<BackupDocument.ChargeRecord> charges(BackupSnapshot snapshot, BackupReferenceIndex references) {
        return snapshot.charges().stream()
                .map(charge -> new BackupDocument.ChargeRecord(
                        references.key(charge),
                        references.keyFor(EntityType.BATTERY, charge.getBatteryId()),
                        charge.getChargedAt(),
                        charge.getCapacityCharged(),
                        charge.getCellVoltages(),
                        charge.getCellResistances()))
                .sorted(Comparator.comparing(BackupDocument.ChargeRecord::key, KEY_ORDER))
                .toList();
    }

    List<BackupDocument.MaintenanceRecord> maintenanceEntries(
            BackupSnapshot snapshot, BackupReferenceIndex references) {
        return snapshot.maintenanceEntries().stream()
                .map(entry -> new BackupDocument.MaintenanceRecord(
                        references.key(entry),
                        references.keyFor(EntityType.MODEL, entry.getModel().getId()),
                        entry.getDate(),
                        entry.getTestEntry()))
                .sorted(Comparator.comparing(BackupDocument.MaintenanceRecord::key, KEY_ORDER))
                .toList();
    }

    List<BackupDocument.ModelImageRecord> modelImages(BackupSnapshot snapshot, BackupReferenceIndex references) {
        return snapshot.modelImages().stream()
                .map(image -> new BackupDocument.ModelImageRecord(
                        references.key(image),
                        references.keyFor(EntityType.MODEL, image.getModel().getId()),
                        Base64.getEncoder().encodeToString(image.getContent())))
                .sorted(Comparator.comparing(BackupDocument.ModelImageRecord::key, KEY_ORDER))
                .toList();
    }

    List<BackupDocument.PilotImageRecord> pilotImages(BackupSnapshot snapshot, BackupReferenceIndex references) {
        return snapshot.pilotImages().stream()
                .map(image -> new BackupDocument.PilotImageRecord(
                        references.key(image),
                        references.keyFor(EntityType.PILOT, image.getPilot().getId()),
                        Base64.getEncoder().encodeToString(image.getContent())))
                .sorted(Comparator.comparing(BackupDocument.PilotImageRecord::key, KEY_ORDER))
                .toList();
    }
}
