package com.flightlog.backend.flight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flightlog.backend.common.web.ApiException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Converts one schema-validated row into stable-key references and flight values. */
final class FlightImportRowParser {
    private static final int COLUMN_COUNT = 15;
    private static final int BATTERY_KEYS_INDEX = 4;
    private static final int TAKEOFF_AT_INDEX = 5;
    private static final int DURATION_INDEX = 6;
    private static final int TAKEOFF_LANDING_COUNT_INDEX = 7;
    private static final int EVENT_INDEX = 8;
    private static final int NULL_EVENT_INDEX = 9;
    private static final int MODE_INDEX = 10;
    private static final int FIRST_CONTEXT_INDEX = 11;
    private static final int BATTERY_NAMES_INDEX = 14;
    private static final int EVENT_MAX_LENGTH = 2000;
    private static final int KEY_MAX_LENGTH = 80;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    private FlightImportRowParser() {
    }

    static FlightImportService.FlightData parse(List<String> row) {
        requireColumnCount(row);
        FlightFields fields = new FlightFields(
                required(row.get(0), "key"),
                required(row.get(1), "pilotKey"),
                required(row.get(2), "airfieldKey"),
                required(row.get(3), "modelKey"),
                parseArray(row.get(BATTERY_KEYS_INDEX), "batteryKeys"),
                parseTakeoffAt(row.get(TAKEOFF_AT_INDEX)),
                parseDuration(row.get(DURATION_INDEX)),
                parseTakeoffLandingCount(row.get(TAKEOFF_LANDING_COUNT_INDEX)),
                parseEvent(row.get(EVENT_INDEX), row.get(NULL_EVENT_INDEX)),
                parseMode(row.get(MODE_INDEX)));
        validateDisplayContext(row);
        return new FlightImportService.FlightData(fields.key(), fields.pilotKey(), fields.airfieldKey(),
                fields.modelKey(), fields.batteryKeys(), fields.takeoffAt(), fields.durationSeconds(),
                fields.takeoffLandingCount(),
                fields.event(), fields.mode());
    }

    private static void requireColumnCount(List<String> row) {
        if (row.size() != COLUMN_COUNT) {
            throw ApiException.badRequest("Flight import row does not match the documented schema");
        }
    }

    private static Instant parseTakeoffAt(String value) {
        try {
            return OffsetDateTime.parse(required(value, "takeoffAt"), DateTimeFormatter.ISO_DATE_TIME).toInstant();
        } catch (RuntimeException exception) {
            throw ApiException.badRequest("Flight timestamp is invalid");
        }
    }

    private static int parseDuration(String value) {
        try {
            int duration = Integer.parseInt(required(value, "durationSeconds"));
            if (duration < 1) {
                throw ApiException.badRequest("Flight duration must be positive");
            }
            return duration;
        } catch (NumberFormatException exception) {
            throw ApiException.badRequest("Flight duration is invalid");
        }
    }

    private static int parseTakeoffLandingCount(String value) {
        if (value.isEmpty()) {
            return 1;
        }
        try {
            int count = Integer.parseInt(value);
            if (count < 1) {
                throw ApiException.badRequest("takeoffLandingCount must be positive");
            }
            return count;
        } catch (NumberFormatException exception) {
            throw ApiException.badRequest("takeoffLandingCount must be an integer from 1 to 2147483647");
        }
    }

    private static String parseEvent(String value, String isNull) {
        requireBoolean(isNull);
        if ("true".equals(isNull) && !value.isEmpty()) {
            throw ApiException.badRequest("A null event must have an empty event cell");
        }
        String event = "true".equals(isNull) ? null : value;
        if (event != null && event.length() > EVENT_MAX_LENGTH) {
            throw ApiException.badRequest("Flight event exceeds 2000 characters");
        }
        return event;
    }

    private static void requireBoolean(String value) {
        if (!"true".equals(value) && !"false".equals(value)) {
            throw ApiException.badRequest("eventIsNull must be true or false");
        }
    }

    private static BatteryConnectionMode parseMode(String value) {
        if (value.isEmpty()) {
            return null;
        }
        try {
            return BatteryConnectionMode.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw ApiException.badRequest("Battery connection mode is invalid");
        }
    }

    private static void validateDisplayContext(List<String> row) {
        for (int index = FIRST_CONTEXT_INDEX; index < COLUMN_COUNT; index++) {
            required(row.get(index), "display context");
        }
        validateDisplayNames(row.get(BATTERY_NAMES_INDEX));
    }

    private static void validateDisplayNames(String value) {
        try {
            JsonNode array = OBJECT_MAPPER.readTree(value);
            if (array == null || !array.isArray() || !array.valueStream().allMatch(JsonNode::isTextual)) {
                throw ApiException.badRequest("batteryNames must be a JSON string array");
            }
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            throw ApiException.badRequest("batteryNames must be a JSON string array");
        }
    }

    private static List<String> parseArray(String value, String field) {
        try {
            JsonNode array = OBJECT_MAPPER.readTree(value);
            if (array == null || !array.isArray() || !array.valueStream().allMatch(JsonNode::isTextual)) {
                throw ApiException.badRequest(field + " must be a JSON string array");
            }
            return validateKeys(array, field);
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            throw ApiException.badRequest(field + " must be a JSON string array");
        }
    }

    private static List<String> validateKeys(JsonNode array, String field) {
        List<String> keys = new ArrayList<>();
        array.forEach(item -> keys.add(item.textValue()));
        Set<String> unique = new HashSet<>(keys);
        if (keys.stream().anyMatch(key -> key.isBlank() || key.length() > KEY_MAX_LENGTH)
                || unique.size() != keys.size()) {
            throw ApiException.badRequest(field + " must contain unique non-empty keys");
        }
        return keys;
    }

    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest(field + " is required");
        }
        if (value.length() > KEY_MAX_LENGTH && Set.of("key", "pilotKey", "airfieldKey", "modelKey").contains(field)) {
            throw ApiException.badRequest(field + " exceeds 80 characters");
        }
        return value;
    }

    private record FlightFields(String key, String pilotKey, String airfieldKey, String modelKey,
            List<String> batteryKeys, Instant takeoffAt, int durationSeconds, int takeoffLandingCount,
            String event, BatteryConnectionMode mode) {
    }
}
