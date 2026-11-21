package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.dev.DevSeedValidator;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.user.UserAccount;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class LegacyMergeState {
    private final LegacyMergeRepositories repositories;
    private final LegacyMergeFingerprint fingerprint;

    public LegacyMergeState(LegacyMergeRepositories repositories, LegacyMergeFingerprint fingerprint) {
        this.repositories = repositories;
        this.fingerprint = fingerprint;
    }

    public Snapshot read() {
        Map<String, UserAccount> users = keyed(repositories.users().findAll(), UserAccount::getTransferKey);
        Map<String, Pilot> pilots = keyed(repositories.pilots().findAll(), Pilot::getTransferKey);
        Map<String, AircraftModel> models = keyed(repositories.models().findAll(), AircraftModel::getTransferKey);
        Map<String, Battery> batteries = keyed(repositories.batteries().findAll(), Battery::getTransferKey);
        Map<String, Airfield> airfields = keyed(repositories.airfields().findAll(), Airfield::getTransferKey);
        Map<String, Flight> flights = keyed(repositories.flights().findAll(), Flight::getTransferKey);
        String stateFingerprint = fingerprint.create(
                new LegacyMergeFingerprint.Source(users, pilots, models, batteries, airfields, flights));
        return new Snapshot(users, pilots, models, batteries, airfields, flights, stateFingerprint);
    }

    public void lockFlightWrites() {
        repositories.models().findAllForFlightWriteLock();
    }

    private <T> Map<String, T> keyed(List<T> rows, Function<T, String> key) {
        Map<String, T> result = new java.util.HashMap<>();
        for (T row : rows) {
            String stableKey = key.apply(row);
            if (stableKey == null || stableKey.isBlank() || result.putIfAbsent(stableKey, row) != null) {
                throw ApiException.conflict("Stored transfer identities are unavailable");
            }
        }
        return result;
    }

    public record Snapshot(Map<String, UserAccount> users, Map<String, Pilot> pilots,
            Map<String, AircraftModel> models, Map<String, Battery> batteries,
            Map<String, Airfield> airfields, Map<String, Flight> flights, String fingerprint) {
        public DevSeedValidator.MergeReferences validationReferences() {
            return new DevSeedValidator.MergeReferences(
                    users.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                            entry -> entry.getValue().getRole())),
                    pilots.keySet(),
                    models.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, entry ->
                            entry.getValue().getPilots().stream().map(Pilot::getTransferKey).toList())),
                    batteries.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, entry ->
                            new DevSeedValidator.BatteryReference(entry.getValue().getPilot().getTransferKey(),
                                    entry.getValue().getStatus()))),
                    airfields.keySet());
        }
    }
}
