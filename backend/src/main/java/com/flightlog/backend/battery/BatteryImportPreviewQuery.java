package com.flightlog.backend.battery;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flightlog.backend.common.web.ApiException;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record BatteryImportPreviewQuery(String format, List<Long> defaultPilotIds) {
    static final int MAX_KEY_LENGTH = 80;
    private static final String DECIMAL_MESSAGE = "Decimal value is invalid";
    private static final String INTEGER_MESSAGE = "Integer value is invalid";
    private static final String ASSIGNMENTS_MESSAGE =
            "assignments must be a JSON object of battery keys and pilot ID arrays";
    private static final String ASSIGNMENT_IDS_MESSAGE =
            "Assignment pilot IDs must be a nonempty array of positive unique integers";
    private static final String CELL_VALUES_MESSAGE = "Charge cell values are invalid";
    private static final ObjectMapper MAPPER = createMapper();

    static BatteryImportRequest createRequest(String format, List<Long> defaultPilotIds, String assignmentsRaw,
            String previewToken) {
        require("json".equals(format) || "sqlite".equals(format), "format must be json or sqlite");
        List<Long> defaults = requireDefaultPilotIds(defaultPilotIds);
        Map<String, List<Long>> assignments = parseAssignments(assignmentsRaw);
        return new BatteryImportRequest(format, defaults, assignments, previewToken);
    }

    static Map<String, List<Long>> parseAssignments(String raw) {
        if (raw == null) {
            return Map.of();
        }
        require(!raw.isBlank(), ASSIGNMENTS_MESSAGE);
        JsonNode root = readJsonText(raw);
        require(root != null && root.isObject(), ASSIGNMENTS_MESSAGE);
        Map<String, List<Long>> assignments = new HashMap<>();
        var fields = root.fields();
        while (fields.hasNext()) {
            var entry = fields.next();
            requireKey(entry.getKey(), "Assignment battery key is invalid");
            assignments.put(entry.getKey(), parseAssignmentIds(entry.getValue()));
        }
        return assignments;
    }

    private static List<Long> parseAssignmentIds(JsonNode node) {
        require(node != null && node.isArray() && !node.isEmpty(), ASSIGNMENT_IDS_MESSAGE);
        List<Long> ids = new ArrayList<>();
        for (JsonNode element : node) {
            require(element != null && element.isIntegralNumber() && element.canConvertToLong(),
                    ASSIGNMENT_IDS_MESSAGE);
            long id = element.longValue();
            require(id > 0 && !ids.contains(id), ASSIGNMENT_IDS_MESSAGE);
            ids.add(id);
        }
        return ids;
    }

    static List<Long> requireDefaultPilotIds(List<Long> values) {
        require(values != null && !values.isEmpty(),
                "defaultPilotIds must contain at least one positive pilot ID");
        List<Long> ids = new ArrayList<>();
        for (Long id : values) {
            require(id != null && id > 0 && !ids.contains(id),
                    "defaultPilotIds must contain unique positive pilot IDs");
            ids.add(id);
        }
        return ids;
    }

    static JsonNode readJsonBytes(byte[] bytes) {
        try {
            return MAPPER.readerFor(JsonNode.class).readValue(bytes);
        } catch (IOException | RuntimeException exception) {
            throw ApiException.badRequest("Battery transfer JSON file is malformed or contains unsupported values");
        }
    }

    private static JsonNode readJsonText(String text) {
        try {
            return MAPPER.readerFor(JsonNode.class).readValue(text);
        } catch (IOException | RuntimeException exception) {
            throw ApiException.badRequest(ASSIGNMENTS_MESSAGE);
        }
    }

    static List<BigDecimal> parseDecimalArrayText(String text, boolean nullable) {
        if (text == null) {
            require(nullable, CELL_VALUES_MESSAGE);
            return null;
        }
        require(!text.isBlank(), CELL_VALUES_MESSAGE);
        try {
            return parseDecimalArray(text);
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof ApiException apiException) {
                throw apiException;
            }
            throw ApiException.badRequest(CELL_VALUES_MESSAGE);
        }
    }

    private static List<BigDecimal> parseDecimalArray(String text) throws IOException {
        JsonNode node = MAPPER.readerFor(JsonNode.class).readValue(text);
        require(node != null && node.isArray(), CELL_VALUES_MESSAGE);
        List<BigDecimal> values = new ArrayList<>();
        for (JsonNode element : node) {
            require(element != null && element.isNumber(), CELL_VALUES_MESSAGE);
            values.add(element.decimalValue());
        }
        return values;
    }

    static BigDecimal parseDecimalText(String value, boolean required) {
        if (value == null || value.isBlank()) {
            if (required) {
                throw ApiException.badRequest(DECIMAL_MESSAGE);
            }
            return null;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException exception) {
            throw ApiException.badRequest(DECIMAL_MESSAGE);
        }
    }

    static BigDecimal parseDbDecimal(Object value, boolean required) {
        if (value == null) {
            return parseDecimalText(null, required);
        }
        if (value instanceof Number || value instanceof String) {
            return parseDecimalText(value.toString(), required);
        }
        throw ApiException.badRequest(DECIMAL_MESSAGE);
    }

    static Integer parseDbInteger(Object value, boolean required) {
        if (value == null) {
            return nullOrRequiredInteger(required);
        }
        if (value instanceof String text) {
            return parseIntegerText(text);
        }
        require(value instanceof Number, INTEGER_MESSAGE);
        return integerValue((Number) value);
    }

    private static Integer nullOrRequiredInteger(boolean required) {
        if (required) {
            throw ApiException.badRequest(INTEGER_MESSAGE);
        }
        return null;
    }

    private static Integer integerValue(Number value) {
        if (value instanceof Integer integer) {
            return integer;
        }
        if (value instanceof Long longValue) {
            require(longValue >= Integer.MIN_VALUE && longValue <= Integer.MAX_VALUE, INTEGER_MESSAGE);
            return longValue.intValue();
        }
        if (value instanceof Short || value instanceof Byte) {
            return value.intValue();
        }
        throw ApiException.badRequest(INTEGER_MESSAGE);
    }

    private static Integer parseIntegerText(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            throw ApiException.badRequest(INTEGER_MESSAGE);
        }
    }

    static LocalDate parseDateText(String value, boolean required) {
        if (value == null || value.isBlank()) {
            if (required) {
                throw ApiException.badRequest("Date value is invalid");
            }
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException exception) {
            throw ApiException.badRequest("Date value is invalid");
        }
    }

    static Instant parseInstantText(String value, boolean required) {
        if (value == null || value.isBlank()) {
            if (required) {
                throw ApiException.badRequest("Instant value is invalid");
            }
            return null;
        }
        String text = value.trim();
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException exception) {
            try {
                return OffsetDateTime.parse(text).toInstant();
            } catch (DateTimeParseException nested) {
                throw ApiException.badRequest("Instant value is invalid");
            }
        }
    }

    static String normalizeText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    static void requireKey(String value, String message) {
        require(value != null && !value.isBlank() && value.length() <= MAX_KEY_LENGTH, message);
    }

    static void require(boolean valid, String message) {
        if (!valid) {
            throw ApiException.badRequest(message);
        }
    }

    private static ObjectMapper createMapper() {
        JsonFactory factory = new JsonFactory();
        factory.enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
        ObjectMapper mapper = new ObjectMapper(factory);
        mapper.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        mapper.enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        return mapper;
    }
}
