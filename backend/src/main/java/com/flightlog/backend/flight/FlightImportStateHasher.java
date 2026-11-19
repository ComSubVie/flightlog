package com.flightlog.backend.flight;

import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.user.UserAccount;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/** Fingerprints current references, permissions, and flight edges for preview binding. */
@Component
final class FlightImportStateHasher {
    private final FlightImportSource source;

    FlightImportStateHasher(FlightImportSource source) {
        this.source = source;
    }

    String digest() {
        List<String> state = new ArrayList<>();
        FlightImportSource.ReferenceIndex references = source.referenceIndex();
        appendPilots(state, references);
        appendModels(state, references);
        appendBatteries(state, references);
        appendAirfields(state, references);
        appendFlights(state, references);
        return hash(String.join("\n", state));
    }

    private void appendPilots(List<String> state, FlightImportSource.ReferenceIndex references) {
        references.pilots().values().stream()
                .sorted(Comparator.comparing(Pilot::getTransferKey)).forEach(pilot ->
                        state.add("P:" + pilot.getTransferKey() + ":" + pilot.getName() + ":"
                                + pilot.getManagers().stream().map(UserAccount::getId).sorted().toList()));
    }

    private void appendModels(List<String> state, FlightImportSource.ReferenceIndex references) {
        references.models().values().stream()
                .sorted(Comparator.comparing(AircraftModel::getTransferKey)).forEach(model ->
                        state.add("M:" + model.getTransferKey() + ":" + model.getName() + ":"
                                + model.getPilots().stream().map(Pilot::getTransferKey).sorted().toList()));
    }

    private void appendBatteries(List<String> state, FlightImportSource.ReferenceIndex references) {
        references.batteries().values().stream()
                .sorted(Comparator.comparing(Battery::getTransferKey)).forEach(battery ->
                        state.add("B:" + battery.getTransferKey() + ":" + battery.getPilot().getTransferKey()
                                + ":" + battery.getStatus()));
    }

    private void appendAirfields(List<String> state, FlightImportSource.ReferenceIndex references) {
        references.airfields().values().stream()
                .sorted(Comparator.comparing(
                        com.flightlog.backend.airfield.Airfield::getTransferKey)).forEach(airfield ->
                        state.add("A:" + airfield.getTransferKey() + ":" + airfield.getName()));
    }

    private void appendFlights(List<String> state, FlightImportSource.ReferenceIndex references) {
        references.flights().values().stream().sorted(Comparator.comparing(Flight::getTransferKey)).forEach(flight ->
                state.add("F:" + flight.getTransferKey() + ":" + flight.getPilot().getTransferKey() + ":"
                        + flight.getAirfield().getTransferKey() + ":" + flight.getModel().getTransferKey() + ":"
                        + flight.getTakeoffAt() + ":" + flight.getDurationSeconds() + ":" + flight.getEvent()
                        + ":" + flight.getBatteryConnectionMode() + ":"
                        + flight.getBatteries().stream().map(Battery::getTransferKey).sorted().toList()));
    }

    private String hash(String value) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
