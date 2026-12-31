package com.flightlog.backend.datatransfer;

import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightContext;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class BackupImportFlightApplier {
    private final BackupMergeRepositories repositories;

    BackupImportFlightApplier(BackupMergeRepositories repositories) {
        this.repositories = repositories;
    }

    boolean apply(BackupDocument document, BackupMergeApplyState state, BackupDocument current) {
        Map<String, BackupDocument.FlightRecord> old = current.flights().stream().collect(
                java.util.stream.Collectors.toMap(BackupDocument.FlightRecord::key, item -> item));
        boolean changed = false;
        for (BackupDocument.FlightRecord item : document.flights()) {
            if (item.equals(old.get(item.key()))) {
                continue;
            }
            Set<Battery> flightBatteries = item.batteryKeys().stream().map(state.batteries()::get)
                    .collect(java.util.stream.Collectors.toSet());
            Flight row = state.flights().get(item.key());
            if (row == null) {
                row = new Flight(state.pilots().get(item.pilotKey()), state.airfields().get(item.airfieldKey()),
                        state.models().get(item.modelKey()), flightBatteries);
                row.setTransferKey(item.key());
            }
            FlightContext.Values context = FlightContext.normalize(new FlightContext.Values(
                    item.details().purpose(), item.details().weather(), item.details().temperatureCelsius(),
                    item.details().windSpeedKmh(), item.details().windGustKmh(),
                    item.details().windDirectionDegrees(), item.details().airPressureHpa(),
                    item.details().humidityPercent(), item.details().sunDurationSeconds(),
                    item.details().weatherCategory(), item.details().energyUsedWh(),
                    item.details().fuelUsedMl(), item.details().motorRunTimeSeconds()), item.durationSeconds());
            row.restoreBackupFields(new Flight.BackupValues(state.pilots().get(item.pilotKey()),
                    state.airfields().get(item.airfieldKey()), state.models().get(item.modelKey()), flightBatteries,
                    item.takeoffAt(), item.durationSeconds(), item.details().takeoffLandingCount(),
                    item.details().event(), item.details().batteryConnectionMode(), context));
            state.flights().put(item.key(), repositories.flights().saveAndFlush(row));
            changed = true;
        }
        return changed;
    }
}
