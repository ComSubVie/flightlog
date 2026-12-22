package com.flightlog.backend.dev;

import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.auth.PasswordLimits;
import com.flightlog.backend.user.UserRole;
import com.flightlog.backend.flight.FlightOverlapValidator;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class DevSeedValidator {
    private static final String USERS = "users";
    private static final String PILOTS = "pilots";
    private static final String MODELS = "models";
    private static final String BATTERIES = "batteries";
    private static final String AIRFIELDS = "airfields";
    private static final String FLIGHTS = "flights";
    private static final String KEY = "key";
    private static final String NAME = "name";
    private static final String USERNAME = "username";
    private static final String PASSWORD = "password";
    private static final String COLLECTION_REQUIRED = "collection is required";
    private static final int MIN_TEXT_LENGTH = 1;
    private static final int MAX_KEY_LENGTH = 80;
    private static final int MIN_USERNAME_LENGTH = 3;
    private static final int MAX_USERNAME_LENGTH = 64;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 100;
    private static final int MAX_NAME_LENGTH = 120;
    private static final int MAX_DESCRIPTION_LENGTH = 2000;
    private static final int MAX_REGISTRATION_LENGTH = 40;
    private static final int MAX_DECIMAL_SCALE = 2;
    private static final double MIN_LATITUDE = -90;
    private static final double MAX_LATITUDE = 90;
    private static final double MIN_LONGITUDE = -180;
    private static final double MAX_LONGITUDE = 180;
    private static final BigDecimal MAX_CAPACITY = new BigDecimal("99999999.99");
    private static final BigDecimal MAX_C_RATING = new BigDecimal("999999.99");
    private static final Pattern USERNAME_PATTERN = Pattern.compile("[A-Za-z0-9._-]+");

    public void validate(DevSeedData data) {
        validate(data, MergeReferences.empty(), true, false);
    }

    private void validate(DevSeedData data, MergeReferences references, boolean validateOverlaps,
            boolean nullableBatteryValues) {
        require(data != null, "root", null, "must be a JSON object");
        require(data.users() != null, USERS, null, COLLECTION_REQUIRED);
        require(data.pilots() != null, PILOTS, null, COLLECTION_REQUIRED);
        require(data.models() != null, MODELS, null, COLLECTION_REQUIRED);
        require(data.batteries() != null, BATTERIES, null, COLLECTION_REQUIRED);
        require(data.airfields() != null, AIRFIELDS, null, COLLECTION_REQUIRED);
        require(data.flights() != null, FLIGHTS, null, COLLECTION_REQUIRED);

        Map<String, DevSeedData.User> users = index(data.users(), USERS, DevSeedData.User::key);
        Map<String, DevSeedData.Pilot> pilots = index(data.pilots(), PILOTS, DevSeedData.Pilot::key);
        Map<String, DevSeedData.Model> models = index(data.models(), MODELS, DevSeedData.Model::key);
        Map<String, DevSeedData.Battery> batteries = index(data.batteries(), BATTERIES, DevSeedData.Battery::key);
        Map<String, DevSeedData.Airfield> airfields = index(data.airfields(), AIRFIELDS, DevSeedData.Airfield::key);
        index(data.flights(), FLIGHTS, DevSeedData.Flight::key);

        validateUsers(users);
        validatePilots(pilots, users, references);
        validateModels(models, pilots, references);
        validateBatteries(batteries, pilots, references, nullableBatteryValues);
        validateAirfields(airfields);
        validateFlights(data.flights(), new FlightValidation(pilots, models, batteries, airfields, references));
        if (validateOverlaps) {
            require(!FlightOverlapValidator.hasOverlap(data.flights().stream()
                    .map(flight -> new FlightOverlapValidator.FlightInterval(flight.key(),
                            flight.references().modelKey(), flight.details().takeoffAt(),
                            flight.details().durationSeconds()))
                    .toList()), FLIGHTS, null, "same-model flight intervals must not overlap");
        }
    }

    public void validateForMerge(DevSeedData data, MergeReferences references) {
        validate(data, references, false, false);
    }

    public void validateVersionedBackup(DevSeedData data, MergeReferences references) {
        validate(data, references, false, true);
    }

    private void validateUsers(Map<String, DevSeedData.User> users) {
        Set<String> usernames = new HashSet<>();
        users.forEach((key, user) -> validateUser(key, user, usernames));
    }

    private void validateUser(String key, DevSeedData.User user, Set<String> usernames) {
        text(user.name(), MAX_NAME_LENGTH, USERS, key, NAME);
        text(user.username(), MAX_USERNAME_LENGTH, USERS, key, USERNAME);
        require(user.username().length() >= MIN_USERNAME_LENGTH, USERS, key,
                "username must contain at least 3 characters");
        require(USERNAME_PATTERN.matcher(user.username()).matches(), USERS, key,
                "username must contain only letters, digits, dot, underscore, or hyphen");
        require(usernames.add(user.username()), USERS, key, "username must be unique");
        if (user.email() != null) {
            require(user.email().length() <= com.flightlog.backend.user.EmailRules.MAX_EMAIL_LENGTH
                            && Pattern.compile(com.flightlog.backend.user.EmailRules.EMAIL_PATTERN)
                                    .matcher(user.email()).matches(),
                    USERS, key, "email must be a valid email address");
        }
        text(user.password(), MAX_PASSWORD_LENGTH, USERS, key, PASSWORD);
        require(user.password().length() >= MIN_PASSWORD_LENGTH, USERS, key,
                "password must contain at least 8 characters");
        require(PasswordLimits.isWithinUtf8ByteLimit(user.password()), USERS, key,
                "password must not exceed 72 UTF-8 bytes");
        require(user.role() != null, USERS, key, "role is required");
    }

    private void validatePilots(Map<String, DevSeedData.Pilot> pilots, Map<String, DevSeedData.User> users,
            MergeReferences references) {
        Set<String> registrations = new HashSet<>();
        pilots.forEach((key, pilot) -> validatePilot(key, pilot, users, registrations, references));
    }

    private void validatePilot(String key, DevSeedData.Pilot pilot, Map<String, DevSeedData.User> users,
            Set<String> registrations, MergeReferences references) {
        text(pilot.name(), MAX_NAME_LENGTH, PILOTS, key, NAME);
        optionalText(pilot.description(), MAX_DESCRIPTION_LENGTH, PILOTS, key, "description");
        optionalText(pilot.registration(), MAX_REGISTRATION_LENGTH, PILOTS, key, "registration");
        require(pilot.registration() == null || registrations.add(pilot.registration()), PILOTS, key,
                "registration must be unique");
        require(pilot.managerKeys() != null, PILOTS, key, "managerKeys is required");
        uniqueReferences(pilot.managerKeys(), PILOTS, key, "managerKeys");
        pilot.managerKeys().forEach(managerKey -> validateManager(key, managerKey, users, references));
    }

    private void validateManager(String pilotKey, String managerKey, Map<String, DevSeedData.User> users,
            MergeReferences references) {
        DevSeedData.User manager = users.get(managerKey);
        UserRole role = manager == null ? references.users().get(managerKey) : manager.role();
        require(role != null, PILOTS, pilotKey, "managerKeys references an unknown user key");
        require(role == UserRole.PILOT, PILOTS, pilotKey, "managerKeys must reference PILOT users");
    }

    private void validateModels(Map<String, DevSeedData.Model> models, Map<String, DevSeedData.Pilot> pilots,
            MergeReferences references) {
        models.forEach((key, model) -> validateModel(key, model, pilots, references));
    }

    private void validateModel(String key, DevSeedData.Model model, Map<String, DevSeedData.Pilot> pilots,
            MergeReferences references) {
        text(model.name(), MAX_NAME_LENGTH, MODELS, key, NAME);
        require(model.status() != null && model.type() != null, MODELS, key,
                "status and type are required valid enums");
        require(model.pilotKeys() != null && !model.pilotKeys().isEmpty(), MODELS, key,
                "pilotKeys must contain at least one pilot key");
        uniqueReferences(model.pilotKeys(), MODELS, key, "pilotKeys");
        model.pilotKeys().forEach(pilotKey ->
                require(pilots.containsKey(pilotKey) || references.pilots().contains(pilotKey), MODELS, key,
                        "pilotKeys references an unknown pilot key"));
        validateModelMetadata(key, model);
    }

    private void validateModelMetadata(String key, DevSeedData.Model model) {
        try {
            com.flightlog.backend.model.ModelMetadata.normalize(model.metadataInput());
        } catch (RuntimeException exception) {
            throw new IllegalStateException("Dev dataset invalid: " + MODELS + " record '" + key
                    + "': model metadata is invalid");
        }
    }

    private void validateBatteries(Map<String, DevSeedData.Battery> batteries,
            Map<String, DevSeedData.Pilot> pilots, MergeReferences references, boolean nullableBatteryValues) {
        batteries.forEach((key, battery) -> validateBattery(key, battery, pilots, references, nullableBatteryValues));
    }

    private void validateBattery(String key, DevSeedData.Battery battery, Map<String, DevSeedData.Pilot> pilots,
            MergeReferences references, boolean nullableBatteryValues) {
        List<String> pilotKeys = batteryPilotKeys(battery);
        require(pilotKeys != null, BATTERIES, key, "exactly one of pilotKey or pilotKeys is required");
        require(!pilotKeys.isEmpty(), BATTERIES, key, "pilotKeys must contain at least one pilot key");
        uniqueReferences(pilotKeys, BATTERIES, key, "pilotKeys");
        pilotKeys.forEach(pilotKey ->
                require(pilots.containsKey(pilotKey) || references.pilots().contains(pilotKey), BATTERIES, key,
                        "pilotKeys references an unknown pilot"));
        text(battery.name(), MAX_NAME_LENGTH, BATTERIES, key, NAME);
        require(battery.cellCount() != null && battery.cellCount() > 0, BATTERIES, key,
                "cellCount must be positive");
        validateBatteryCapacity(key, battery.capacity());
        validateOptionalBatteryValues(key, battery, nullableBatteryValues);
        require(battery.status() != null, BATTERIES, key, "status must be ACTIVE or RETIRED");
    }

    private void validateOptionalBatteryValues(String key, DevSeedData.Battery battery, boolean nullable) {
        if (!nullable || battery.cRating() != null) {
            validateBatteryRating(key, battery.cRating());
        }
        require((nullable && battery.cycles() == null) || (battery.cycles() != null && battery.cycles() >= 0),
                BATTERIES, key, "cycles must be zero or greater");
        require(nullable || battery.purchaseDate() != null, BATTERIES, key, "purchaseDate is required");
    }

    private void validateBatteryCapacity(String key, BigDecimal capacity) {
        require(capacity != null && capacity.signum() > 0, BATTERIES, key,
                "capacity must be greater than zero");
        require(capacity.compareTo(MAX_CAPACITY) <= 0 && capacity.scale() <= MAX_DECIMAL_SCALE, BATTERIES, key,
                "capacity exceeds the supported precision or scale");
    }

    private void validateBatteryRating(String key, BigDecimal cRating) {
        require(cRating != null && cRating.signum() > 0, BATTERIES, key,
                "cRating must be greater than zero");
        require(cRating.compareTo(MAX_C_RATING) <= 0 && cRating.scale() <= MAX_DECIMAL_SCALE, BATTERIES, key,
                "cRating exceeds the supported precision or scale");
    }

    private void validateAirfields(Map<String, DevSeedData.Airfield> airfields) {
        airfields.forEach((key, airfield) -> validateAirfield(key, airfield));
    }

    private void validateAirfield(String key, DevSeedData.Airfield airfield) {
        text(airfield.name(), MAX_NAME_LENGTH, AIRFIELDS, key, NAME);
        require(airfield.latitude() != null && Double.isFinite(airfield.latitude())
                && airfield.latitude() >= MIN_LATITUDE && airfield.latitude() <= MAX_LATITUDE, AIRFIELDS, key,
                "latitude must be between -90 and 90");
        require(airfield.longitude() != null && Double.isFinite(airfield.longitude())
                && airfield.longitude() >= MIN_LONGITUDE && airfield.longitude() <= MAX_LONGITUDE, AIRFIELDS, key,
                "longitude must be between -180 and 180");
    }

    private void validateFlights(List<DevSeedData.Flight> flights, FlightValidation validation) {
        flights.forEach(flight -> validateFlight(flight, validation));
    }

    private void validateFlight(DevSeedData.Flight flight, FlightValidation validation) {
        String key = flight.key();
        DevSeedData.FlightReferences references = flight.references();
        DevSeedData.FlightDetails details = flight.details();
        boolean hasPilot = validation.pilots().containsKey(references.pilotKey())
                || validation.references().pilots().contains(references.pilotKey());
        require(hasPilot, FLIGHTS, key, "pilotKey references an unknown pilot");
        require(validation.airfields().containsKey(references.airfieldKey())
                        || validation.references().airfields().contains(references.airfieldKey()),
                FLIGHTS, key, "airfieldKey references an unknown airfield");
        DevSeedData.Model model = validation.models().get(references.modelKey());
        List<String> modelPilots = model == null
                ? validation.references().models().get(references.modelKey()) : model.pilotKeys();
        require(modelPilots != null, FLIGHTS, key, "modelKey references an unknown model");
        require(modelPilots.contains(references.pilotKey()), FLIGHTS, key,
                "pilotKey must be associated with modelKey");
        require(references.batteryKeys() != null, FLIGHTS, key, "batteryKeys is required");
        uniqueReferences(references.batteryKeys(), FLIGHTS, key, "batteryKeys");
        references.batteryKeys().forEach(batteryKey -> validateFlightBattery(key, references.pilotKey(),
                batteryKey, validation));
        require(details.takeoffAt() != null, FLIGHTS, key, "takeoffAt is required");
        require(details.durationSeconds() != null && details.durationSeconds() > 0, FLIGHTS, key,
                "durationSeconds must be positive");
        require(details.takeoffLandingCount() == null || details.takeoffLandingCount() > 0, FLIGHTS, key,
                "takeoffLandingCount must be positive");
        optionalText(details.event(), MAX_DESCRIPTION_LENGTH, FLIGHTS, key, "event");
    }

    private void validateFlightBattery(String flightKey, String pilotKey, String batteryKey,
            FlightValidation validation) {
        DevSeedData.Battery battery = validation.batteries().get(batteryKey);
        BatteryReference existing = validation.references().batteries().get(batteryKey);
        List<String> owners = battery == null ? existing == null ? null : existing.pilotKeys()
                : batteryPilotKeys(battery);
        BatteryStatus status = battery == null ? existing == null ? null : existing.status() : battery.status();
        require(owners != null, FLIGHTS, flightKey, "batteryKeys references an unknown battery");
        require(owners.contains(pilotKey), FLIGHTS, flightKey,
                "batteryKeys must reference batteries belonging to pilotKey");
        require(status == BatteryStatus.ACTIVE, FLIGHTS, flightKey,
                "batteryKeys must reference active batteries");
    }

    private List<String> batteryPilotKeys(DevSeedData.Battery battery) {
        if (battery.pilotKey() != null && battery.pilotKeys() != null) {
            return null;
        }
        if (battery.pilotKey() != null) {
            return List.of(battery.pilotKey());
        }
        return battery.pilotKeys();
    }

    private <T> Map<String, T> index(List<T> items, String collection, Function<T, String> keyExtractor) {
        Map<String, T> result = new HashMap<>();
        for (T item : items) {
            require(item != null, collection, null, "record must be an object");
            String key = keyExtractor.apply(item);
            text(key, MAX_KEY_LENGTH, collection, key, KEY);
            require(result.putIfAbsent(key, item) == null, collection, key, "duplicate key");
        }
        return result;
    }

    private void uniqueReferences(List<String> references, String collection, String key, String field) {
        require(references.stream().allMatch(reference -> reference != null && !reference.isBlank()),
                collection, key, field + " contains an empty reference");
        require(references.size() == new HashSet<>(references).size(), collection, key,
                field + " contains a duplicate reference");
    }

    private void text(String value, int maximum, String collection, String key, String field) {
        require(value != null && !value.isBlank() && value.length() >= MIN_TEXT_LENGTH && value.length() <= maximum,
                collection, key, field + " must contain " + MIN_TEXT_LENGTH + " to " + maximum
                        + " nonblank characters");
    }

    private void optionalText(String value, int maximum, String collection, String key, String field) {
        require(value == null || value.length() <= maximum, collection, key,
                field + " exceeds " + maximum + " characters");
    }

    private void require(boolean valid, String collection, String key, String message) {
        if (!valid) {
            throw new IllegalStateException("Dev dataset invalid: " + collection
                    + (key == null ? "" : " record '" + key + "'") + ": " + message);
        }
    }

    public record BatteryReference(List<String> pilotKeys, BatteryStatus status) {
    }

    public record MergeReferences(Map<String, UserRole> users, Set<String> pilots,
            Map<String, List<String>> models, Map<String, BatteryReference> batteries, Set<String> airfields) {
        public static MergeReferences empty() {
            return new MergeReferences(Map.of(), Set.of(), Map.of(), Map.of(), Set.of());
        }
    }

    private record FlightValidation(Map<String, DevSeedData.Pilot> pilots,
            Map<String, DevSeedData.Model> models, Map<String, DevSeedData.Battery> batteries,
            Map<String, DevSeedData.Airfield> airfields, MergeReferences references) {
    }
}
