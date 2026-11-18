package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserRole;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class LegacyResultingStateValidator {
    public void validateManagerRoles(DevSeedData data, LegacyMergeState.Snapshot state) {
        Map<String, UserRole> roles = state.users().values().stream()
                .collect(Collectors.toMap(UserAccount::getTransferKey, UserAccount::getRole));
        data.users().forEach(user -> roles.put(user.key(), user.role()));
        Map<String, DevSeedData.Pilot> incomingPilots = data.pilots().stream()
                .collect(Collectors.toMap(DevSeedData.Pilot::key, pilot -> pilot));
        for (Pilot storedPilot : state.pilots().values()) {
            DevSeedData.Pilot incomingPilot = incomingPilots.get(storedPilot.getTransferKey());
            var managerKeys = incomingPilot == null
                    ? storedPilot.getManagers().stream().map(UserAccount::getTransferKey).toList()
                    : incomingPilot.managerKeys();
            managerKeys.forEach(key -> requirePilotRole(roles.get(key)));
        }
        validateFlights(data, state);
    }

    private void validateFlights(DevSeedData data, LegacyMergeState.Snapshot state) {
        Map<String, List<String>> modelPilots = state.models().values().stream().collect(Collectors.toMap(
                AircraftModel::getTransferKey, model -> model.getPilots().stream()
                        .map(Pilot::getTransferKey).toList()));
        data.models().forEach(model -> modelPilots.put(model.key(), model.pilotKeys()));

        Map<String, BatteryState> batteries = state.batteries().values().stream().collect(Collectors.toMap(
                Battery::getTransferKey, battery -> new BatteryState(battery.getPilot().getTransferKey(),
                        battery.getStatus())));
        data.batteries().forEach(battery -> batteries.put(battery.key(),
                new BatteryState(battery.pilotKey(), battery.status())));

        Map<String, FlightState> flights = new HashMap<>();
        state.flights().values().forEach(flight -> flights.put(flight.getTransferKey(), new FlightState(
                flight.getPilot().getTransferKey(), flight.getModel().getTransferKey(),
                flight.getBatteries().stream().map(Battery::getTransferKey).toList())));
        data.flights().forEach(flight -> flights.put(flight.key(), new FlightState(flight.pilotKey(),
                flight.modelKey(), flight.batteryKeys())));

        for (FlightState flight : flights.values()) {
            List<String> associatedPilots = modelPilots.get(flight.modelKey());
            requireValidFlight(associatedPilots != null && associatedPilots.contains(flight.pilotKey()));
            for (String batteryKey : flight.batteryKeys()) {
                BatteryState battery = batteries.get(batteryKey);
                requireValidFlight(battery != null && battery.pilotKey().equals(flight.pilotKey())
                        && battery.status() == BatteryStatus.ACTIVE);
            }
        }
    }

    private void requirePilotRole(UserRole role) {
        if (role != UserRole.PILOT) {
            throw ApiException.badRequest("Legacy seed data failed validation");
        }
    }

    private void requireValidFlight(boolean valid) {
        if (!valid) {
            throw ApiException.badRequest("Legacy seed data failed validation");
        }
    }

    private record BatteryState(String pilotKey, BatteryStatus status) {
    }

    private record FlightState(String pilotKey, String modelKey, List<String> batteryKeys) {
    }
}
