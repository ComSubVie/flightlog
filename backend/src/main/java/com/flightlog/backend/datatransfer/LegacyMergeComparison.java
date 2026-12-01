package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.user.UserAccount;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class LegacyMergeComparison {
    private final PasswordEncoder passwordEncoder;

    public LegacyMergeComparison(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    public boolean sameUser(DevSeedData.User item, UserAccount existing) {
        return item.username().equals(existing.getUsername()) && item.role() == existing.getRole()
                && passwordEncoder.matches(item.password(), existing.getPasswordHash());
    }

    public boolean samePilot(DevSeedData.Pilot item, LegacyMergeState.Snapshot state) {
        Pilot existing = state.pilots().get(item.key());
        return item.name().equals(existing.getName()) && Objects.equals(item.description(), existing.getDescription())
                && Objects.equals(item.registration(), existing.getRegistration())
                && sameKeys(item.managerKeys(), existing.getManagers().stream()
                        .map(UserAccount::getTransferKey).toList());
    }

    public boolean sameModel(DevSeedData.Model item, LegacyMergeState.Snapshot state) {
        AircraftModel existing = state.models().get(item.key());
        return item.name().equals(existing.getName()) && Objects.equals(item.buildDate(), existing.getBuildDate())
                && item.status() == existing.getStatus() && item.type() == existing.getType()
                && sameKeys(item.pilotKeys(), existing.getPilots().stream()
                        .map(Pilot::getTransferKey).toList());
    }

    public boolean sameBattery(DevSeedData.Battery item, LegacyMergeState.Snapshot state) {
        Battery existing = state.batteries().get(item.key());
        return sameBatteryValues(item, existing) && sameBatteryOwner(item, existing);
    }

    public boolean sameAirfield(DevSeedData.Airfield item, Airfield existing) {
        return item.name().equals(existing.getName()) && item.latitude().equals(existing.getLatitude())
                && item.longitude().equals(existing.getLongitude());
    }

    public boolean sameFlight(DevSeedData.Flight item, LegacyMergeState.Snapshot state) {
        Flight existing = state.flights().get(item.key());
        return sameFlightResources(item, existing) && sameFlightDetails(item, existing);
    }

    private boolean sameBatteryValues(DevSeedData.Battery item, Battery existing) {
        return sameBatteryIdentityFields(item, existing) && sameBatteryStatusFields(item, existing);
    }

    private boolean sameBatteryIdentityFields(DevSeedData.Battery item, Battery existing) {
        return item.name().equals(existing.getName()) && item.cellCount().equals(existing.getCellCount())
                && item.capacity().compareTo(existing.getCapacity()) == 0
                && existing.getCRating() != null && item.cRating().compareTo(existing.getCRating()) == 0;
    }

    private boolean sameBatteryStatusFields(DevSeedData.Battery item, Battery existing) {
        return item.cycles().equals(existing.getCycles()) && item.status() == existing.getStatus();
    }

    private boolean sameBatteryOwner(DevSeedData.Battery item, Battery existing) {
        return item.pilotKey().equals(existing.getPilot().getTransferKey())
                && item.purchaseDate().equals(existing.getPurchaseDate());
    }

    private boolean sameFlightResources(DevSeedData.Flight item, Flight existing) {
        DevSeedData.FlightReferences references = item.references();
        return references.pilotKey().equals(existing.getPilot().getTransferKey())
                && references.airfieldKey().equals(existing.getAirfield().getTransferKey())
                && references.modelKey().equals(existing.getModel().getTransferKey())
                && sameKeys(references.batteryKeys(), existing.getBatteries().stream()
                        .map(Battery::getTransferKey).toList());
    }

    private boolean sameFlightDetails(DevSeedData.Flight item, Flight existing) {
        DevSeedData.FlightDetails details = item.details();
        return details.takeoffAt().equals(existing.getTakeoffAt())
                && details.durationSeconds().equals(existing.getDurationSeconds())
                && Objects.equals(details.takeoffLandingCount(), existing.getTakeoffLandingCount())
                && Objects.equals(details.event(), existing.getEvent());
    }

    private boolean sameKeys(List<String> first, List<String> second) {
        return Set.copyOf(first).equals(Set.copyOf(second));
    }
}
