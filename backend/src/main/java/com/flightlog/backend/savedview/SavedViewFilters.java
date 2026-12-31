package com.flightlog.backend.savedview;

import com.flightlog.backend.common.web.ApiException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Validates, normalizes, and stores saved-view filter objects. */
final class SavedViewFilters {
    static final int NAME_MAX_LENGTH = 80;
    static final String FILTERS_FIELD = "filters";
    static final String NAME_FIELD = "name";
    static final String UNKNOWN_KEY_MESSAGE = "Unsupported filter key";
    static final String VALUE_TYPE_MESSAGE = "Filter values must be strings";
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final String SORT_KEY = "sort";
    private static final String ORDER_KEY = "order";
    private static final Map<SavedViewKind, Set<String>> ALLOWED_KEYS = Map.of(
            SavedViewKind.PILOTS, Set.of("search", SORT_KEY, ORDER_KEY),
            SavedViewKind.MODELS, Set.of("name", "type", "status", "minSizeMm", "maxSizeMm",
                    "minWeightGrams", "maxWeightGrams", SORT_KEY, ORDER_KEY),
            SavedViewKind.AIRFIELDS, Set.of("search", SORT_KEY, ORDER_KEY),
            SavedViewKind.FLIGHTS, Set.of("search", "pilotId", "modelId", "airfieldId", "batteryId",
                    "fromDate", "toDate", SORT_KEY, ORDER_KEY),
            SavedViewKind.BATTERIES, Set.of("name", SORT_KEY, ORDER_KEY),
            SavedViewKind.STATISTICS, Set.of("pilotId", "modelId", "airfieldId", "batteryId", "fromDate",
                    "toDate"));

    private SavedViewFilters() {
    }

    static Map<String, String> normalize(SavedViewKind kind, JsonNode raw) {
        if (raw == null || raw.isNull() || !raw.isObject()) {
            throw invalid(VALUE_TYPE_MESSAGE, VALUE_TYPE_MESSAGE);
        }
        Set<String> allowed = ALLOWED_KEYS.get(kind);
        Map<String, String> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : raw.properties()) {
            requireAllowedKey(allowed, entry.getKey());
            String value = requireStringValue(entry.getKey(), entry.getValue());
            String trimmed = value.trim();
            if (!trimmed.isEmpty()) {
                normalized.put(entry.getKey(), trimmed);
            }
        }
        return normalized;
    }

    static String serialize(Map<String, String> filters) {
        return MAPPER.writeValueAsString(filters);
    }

    static Map<String, String> deserialize(String json) {
        JsonNode node = MAPPER.readTree(json);
        Map<String, String> filters = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : node.properties()) {
            filters.put(entry.getKey(), entry.getValue().stringValue());
        }
        return filters;
    }

    private static void requireAllowedKey(Set<String> allowed, String key) {
        if (!allowed.contains(key)) {
            throw invalid(UNKNOWN_KEY_MESSAGE, UNKNOWN_KEY_MESSAGE + ": " + key);
        }
    }

    private static String requireStringValue(String key, JsonNode value) {
        if (value == null || value.isNull() || !value.isString()) {
            throw invalid(VALUE_TYPE_MESSAGE, VALUE_TYPE_MESSAGE + ": " + key);
        }
        return value.stringValue();
    }

    private static ApiException invalid(String message, String detail) {
        return ApiException.badRequest(message, FILTERS_FIELD, detail);
    }
}
