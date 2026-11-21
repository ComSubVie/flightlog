package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightOverlapValidator;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserRole;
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

        Map<String, DevSeedData.Model> incomingModels = data.models().stream()
                .collect(Collectors.toMap(DevSeedData.Model::key, model -> model));
        Map<String, DevSeedData.Battery> incomingBatteries = data.batteries().stream()
                .collect(Collectors.toMap(DevSeedData.Battery::key, battery -> battery));
        Map<String, DevSeedData.Flight> incomingFlights = data.flights().stream()
                .collect(Collectors.toMap(DevSeedData.Flight::key, flight -> flight));

        List<FlightOverlapValidator.FlightInterval> resulting = state.flights().values().stream()
                .filter(flight -> !incomingFlights.containsKey(flight.getTransferKey()))
                .map(flight -> new FlightOverlapValidator.FlightInterval(flight.getTransferKey(),
                        flight.getModel().getTransferKey(), flight.getTakeoffAt(), flight.getDurationSeconds()))
                .collect(Collectors.toCollection(java.util.ArrayList::new));
        incomingFlights.values().forEach(flight -> resulting.add(new FlightOverlapValidator.FlightInterval(
                flight.key(), flight.references().modelKey(), flight.details().takeoffAt(),
                flight.details().durationSeconds())));
        FlightOverlapValidator.requireNoOverlap(resulting);

        validatePreservedFlights(state, incomingFlights, incomingModels, incomingBatteries);
        validateIncomingFlights(incomingFlights, modelPilots, batteries);
    }

    private void validatePreservedFlights(LegacyMergeState.Snapshot state,
            Map<String, DevSeedData.Flight> incomingFlights, Map<String, DevSeedData.Model> incomingModels,
            Map<String, DevSeedData.Battery> incomingBatteries) {
        for (Flight storedFlight : state.flights().values()) {
            if (!incomingFlights.containsKey(storedFlight.getTransferKey())) {
                rejectNewlyInvalidatedRelationships(storedFlight, incomingModels, incomingBatteries, state);
            }
        }
    }

    private void validateIncomingFlights(Map<String, DevSeedData.Flight> incomingFlights,
            Map<String, List<String>> modelPilots, Map<String, BatteryState> batteries) {
        for (DevSeedData.Flight incomingFlight : incomingFlights.values()) {
            FlightState flight = new FlightState(incomingFlight.references().pilotKey(),
                    incomingFlight.references().modelKey(), incomingFlight.references().batteryKeys());
            List<String> associatedPilots = modelPilots.get(flight.modelKey());
            requireValidFlight(associatedPilots != null && associatedPilots.contains(flight.pilotKey()));
            for (String batteryKey : flight.batteryKeys()) {
                BatteryState battery = batteries.get(batteryKey);
                requireValidFlight(battery != null && battery.pilotKey().equals(flight.pilotKey())
                        && battery.status() == BatteryStatus.ACTIVE);
            }
        }
    }

    private void rejectNewlyInvalidatedRelationships(Flight flight, Map<String, DevSeedData.Model> incomingModels,
            Map<String, DevSeedData.Battery> incomingBatteries, LegacyMergeState.Snapshot state) {
        if (hasNewlyInvalidatedModelPilot(flight, incomingModels, state)) {
            throwInvalidFlight();
        }

        for (Battery battery : flight.getBatteries()) {
            if (hasNewlyInvalidatedBattery(flight, battery, incomingBatteries, state)) {
                throwInvalidFlight();
            }
        }
    }

    private boolean hasNewlyInvalidatedModelPilot(Flight flight, Map<String, DevSeedData.Model> incomingModels,
            LegacyMergeState.Snapshot state) {
        String pilotKey = flight.getPilot().getTransferKey();
        String modelKey = flight.getModel().getTransferKey();
        DevSeedData.Model incomingModel = incomingModels.get(modelKey);
        AircraftModel existingModel = state.models().get(modelKey);
        return incomingModel != null && existingModel != null
                && existingModel.getPilots().stream().anyMatch(pilot -> pilot.getTransferKey().equals(pilotKey))
                && !incomingModel.pilotKeys().contains(pilotKey);
    }

    private boolean hasNewlyInvalidatedBattery(Flight flight, Battery battery,
            Map<String, DevSeedData.Battery> incomingBatteries, LegacyMergeState.Snapshot state) {
        String pilotKey = flight.getPilot().getTransferKey();
        String batteryKey = battery.getTransferKey();
        DevSeedData.Battery incomingBattery = incomingBatteries.get(batteryKey);
        Battery existingBattery = state.batteries().get(batteryKey);
        return incomingBattery != null && existingBattery != null
                && isValidBattery(existingBattery.getPilot().getTransferKey(), existingBattery.getStatus(), pilotKey)
                && !isValidBattery(incomingBattery.pilotKey(), incomingBattery.status(), pilotKey);
    }

    private boolean isValidBattery(String ownerKey, BatteryStatus status, String flightPilotKey) {
        return ownerKey.equals(flightPilotKey) && status == BatteryStatus.ACTIVE;
    }

    private void requirePilotRole(UserRole role) {
        if (role != UserRole.PILOT) {
            throw ApiException.badRequest("Legacy seed data failed validation");
        }
    }

    private void requireValidFlight(boolean valid) {
        if (!valid) {
            throwInvalidFlight();
        }
    }

    private void throwInvalidFlight() {
        throw ApiException.badRequest("Legacy seed data failed validation");
    }

    private record BatteryState(String pilotKey, BatteryStatus status) {
    }

    private record FlightState(String pilotKey, String modelKey, List<String> batteryKeys) {
    }
}
