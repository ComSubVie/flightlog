package com.flightlog.backend.datatransfer;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.dev.DevSeedData;
import java.io.IOException;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class LegacySeedParser {
    private static final Set<String> COLLECTIONS = Set.of(
            "users", "pilots", "models", "batteries", "airfields", "flights");

    private final ObjectMapper objectMapper = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    public DevSeedData parse(byte[] bytes) {
        try {
            JsonNode root = objectMapper.readTree(bytes);
            validateRoot(root);
            validateFlightCounts(root);
            return readData(bytes);
        } catch (ApiException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw ApiException.badRequest("Legacy seed file is malformed or contains unsupported fields");
        }
    }

    private void validateFlightCounts(JsonNode root) {
        for (JsonNode flight : root.get("flights")) {
            JsonNode count = flight.get("takeoffLandingCount");
            require(count == null || count.isNull()
                            || count.isIntegralNumber() && count.canConvertToInt() && count.intValue() > 0,
                    "Flight takeoffLandingCount must be an integer from 1 to 2147483647");
        }
    }

    private void validateRoot(JsonNode root) {
        require(root != null && root.isObject(), "Legacy seed file must be a JSON object");
        require(!root.has("formatVersion"), "Versioned backup files are not supported");
        require(collectionNames(root).equals(COLLECTIONS),
                "Legacy seed file must contain exactly the six supported arrays");
        requireAllArrays(root);
    }

    private Set<String> collectionNames(JsonNode root) {
        Set<String> names = new java.util.HashSet<>();
        root.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private void requireAllArrays(JsonNode root) {
        for (String collection : COLLECTIONS) {
            require(root.get(collection).isArray(), "Legacy seed collections must be JSON arrays");
        }
    }

    private void require(boolean valid, String message) {
        if (!valid) {
            throw ApiException.badRequest(message);
        }
    }

    private DevSeedData readData(byte[] bytes) throws IOException {
        return objectMapper.readerFor(DevSeedData.class)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .readValue(bytes);
    }
}
