package com.flightlog.backend.datatransfer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserRole;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;

@Component
public class LegacyMergeFingerprint {
    private final ObjectMapper objectMapper = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    public String create(Source source) {
        var state = new Fingerprint(
                source.users().values().stream().sorted(byKey(UserAccount::getTransferKey)).map(user ->
                        new UserState(user.getTransferKey(), user.getId(), user.getVersion(), user.getUsername(),
                                user.getPasswordHash(), user.getRole())).toList(),
                source.pilots().values().stream().sorted(byKey(Pilot::getTransferKey)).map(pilot ->
                        new PilotState(pilot.getTransferKey(), pilot.getId(), pilot.getVersion(), pilot.getName(),
                                pilot.getDescription(), pilot.getRegistration(), pilot.getManagers().stream()
                                        .map(UserAccount::getTransferKey).sorted().toList())).toList(),
                source.models().values().stream().sorted(byKey(AircraftModel::getTransferKey)).map(model ->
                        new ModelState(model.getTransferKey(), model.getId(), model.getVersion(), model.getName(),
                                model.getBuildDate(), model.getStatus(), model.getType(),
                                model.getPilot().getTransferKey(), model.getPilots().stream()
                                        .map(Pilot::getTransferKey).sorted().toList(),
                                model.getBatteryCompatibility())).toList(),
                source.batteries().values().stream().sorted(byKey(Battery::getTransferKey)).map(battery ->
                        new BatteryState(battery.getTransferKey(), battery.getId(), battery.getVersion(),
                                battery.getPilot().getTransferKey(), battery.getName(), battery.getCellCount(),
                                battery.getCapacity(), battery.getCRating(), battery.getCycles(),
                                battery.getPurchaseDate(), battery.getWeightGrams(), battery.getStatus())).toList(),
                source.airfields().values().stream().sorted(byKey(Airfield::getTransferKey)).map(airfield ->
                        new AirfieldState(airfield.getTransferKey(), airfield.getId(), airfield.getVersion(),
                                airfield.getName(), airfield.getLatitude(), airfield.getLongitude(),
                                airfield.getElevationMeters(), airfield.getTypes().stream()
                                        .map(Enum::name).sorted().toList(),
                                airfield.getWebsiteUrl(), airfield.getMadbId(),
                                airfield.getOwnerPilot() == null ? null : airfield.getOwnerPilot().getTransferKey(),
                                airfield.getVisibility(),
                                airfield.getSharedPilots().stream().map(Pilot::getTransferKey).sorted().toList()))
                        .toList(),
                source.flights().values().stream().sorted(byKey(Flight::getTransferKey)).map(flight ->
                        new FlightState(flight.getTransferKey(), flight.getId(), flight.getVersion(),
                                flight.getPilot().getTransferKey(), flight.getAirfield().getTransferKey(),
                                flight.getModel().getTransferKey(), flight.getBatteries().stream()
                                        .map(Battery::getTransferKey).sorted().toList(),
                                flight.getTakeoffAt(), flight.getDurationSeconds(), flight.getTakeoffLandingCount(),
                                flight.getEvent(),
                                flight.getBatteryConnectionMode())).toList());
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(objectMapper.writeValueAsBytes(state)));
        } catch (JsonProcessingException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Could not fingerprint merge state", exception);
        }
    }

    private <T> Comparator<T> byKey(Function<T, String> key) {
        return Comparator.comparing(key);
    }

    private record Fingerprint(List<UserState> users, List<PilotState> pilots, List<ModelState> models,
            List<BatteryState> batteries, List<AirfieldState> airfields, List<FlightState> flights) {
    }

    public record Source(Map<String, UserAccount> users, Map<String, Pilot> pilots,
            Map<String, AircraftModel> models, Map<String, Battery> batteries,
            Map<String, Airfield> airfields, Map<String, Flight> flights) {
    }

    private record UserState(String key, Long id, Long version, String username, String passwordHash, UserRole role) {
    }

    private record PilotState(String key, Long id, Long version, String name, String description, String registration,
            List<String> managerKeys) {
    }

    private record ModelState(String key, Long id, Long version, String name, java.time.LocalDate buildDate,
            com.flightlog.backend.model.ModelStatus status, com.flightlog.backend.model.ModelType type,
            String primaryPilotKey, List<String> pilotKeys,
            com.flightlog.backend.model.BatteryCompatibilityResponse batteryCompatibility) {
    }

    private record BatteryState(String key, Long id, Long version, String pilotKey, String name, Integer cellCount,
            java.math.BigDecimal capacity, java.math.BigDecimal cRating, Integer cycles,
            java.time.LocalDate purchaseDate, java.math.BigDecimal weightGrams,
            com.flightlog.backend.battery.BatteryStatus status) {
    }

    private record AirfieldState(String key, Long id, Long version, String name, Double latitude, Double longitude,
            Double elevationMeters, List<String> types, String websiteUrl, String madbId, String ownerPilotKey,
            com.flightlog.backend.airfield.AirfieldVisibility visibility, List<String> sharedPilotKeys) {
    }

    private record FlightState(String key, Long id, Long version, String pilotKey, String airfieldKey, String modelKey,
            List<String> batteryKeys, java.time.Instant takeoffAt, Integer durationSeconds,
            Integer takeoffLandingCount, String event,
            com.flightlog.backend.flight.BatteryConnectionMode connectionMode) {
    }
}
