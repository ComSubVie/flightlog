package com.flightlog.backend.datatransfer;

import com.flightlog.backend.dev.DevSeedData;
import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
class LegacyBackupDocumentAdapter {
    private final PasswordEncoder passwordEncoder;

    LegacyBackupDocumentAdapter(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    BackupDocument convert(DevSeedData source) {
        return new BackupDocument(1,
                source.users().stream().map(user -> new BackupDocument.UserRecord(user.key(), user.username(),
                        passwordEncoder.encode(user.password()), user.role())).toList(),
                source.pilots().stream().map(pilot -> new BackupDocument.PilotRecord(pilot.key(), pilot.name(),
                        pilot.description(), pilot.registration(), pilot.managerKeys())).toList(),
                source.models().stream().map(model -> new BackupDocument.ModelRecord(model.key(), model.name(),
                        model.buildDate(), model.type(), model.status(), model.pilotKeys(), null)).toList(),
                source.batteries().stream().map(battery -> new BackupDocument.BatteryRecord(battery.key(),
                        battery.pilotKey(), battery.name(), battery.cellCount(), battery.capacity(),
                        battery.cRating(), null, null, null, null, null,
                        battery.cycles(), battery.purchaseDate(), battery.status())).toList(),
                source.airfields().stream().map(field -> new BackupDocument.AirfieldRecord(field.key(), field.name(),
                        field.latitude(), field.longitude())).toList(),
                source.flights().stream().map(flight -> new BackupDocument.FlightRecord(flight.key(),
                        flight.references().pilotKey(), flight.references().airfieldKey(),
                        flight.references().modelKey(), flight.references().batteryKeys(),
                        flight.details().takeoffAt(), flight.details().durationSeconds(),
                        new BackupDocument.FlightDetails(flight.details().takeoffLandingCount(),
                                flight.details().event(), null))).toList(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }
}
