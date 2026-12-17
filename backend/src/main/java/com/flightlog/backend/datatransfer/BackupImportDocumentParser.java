package com.flightlog.backend.datatransfer;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.flightlog.backend.common.web.ApiException;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class BackupImportDocumentParser {
    private static final Set<String> REQUIRED_COLLECTIONS = Set.of("users", "pilots", "models", "batteries",
            "airfields", "flights", "charges", "maintenanceEntries", "modelImages", "comments", "auditEntries",
            "historicalTargets");
    private static final Set<String> OPTIONAL_COLLECTIONS = Set.of("pilotImages");
    private static final String FORMAT_VERSION = "formatVersion";
    private static final String PRECONDITION = "airfieldMergePrecondition";
    private static final int MAX_KEY_LENGTH = 80;
    private static final Pattern BCRYPT_HASH = Pattern.compile("^\\$2[aby]\\$(0[4-9]|[12]\\d|3[01])\\$[./A-Za-z0-9]{53}$");
    private final ObjectMapper objectMapper = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    public BackupDocument parse(byte[] bytes) {
        try {
            JsonNode root = objectMapper.readTree(bytes);
            require(root != null && root.isObject(), "Backup file must be a JSON object");
            require(root.has(FORMAT_VERSION) && root.get(FORMAT_VERSION).isIntegralNumber()
                    && root.get(FORMAT_VERSION).intValue() == 1, "Unsupported backup format version");
            requireCollections(root);
            validateBatteryPilotProperties(root);
            validateFlightCounts(root);
            rejectPlaintextCredentials(root);
            BackupDocument document = objectMapper.readerFor(BackupDocument.class)
                    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readValue(bytes);
            require(document.formatVersion() == 1, "Unsupported backup format version");
            validateKeys(document);
            validateHashes(document.users());
            return document;
        } catch (ApiException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw ApiException.badRequest("Versioned backup is malformed or contains unsupported values");
        }
    }

    private void requireCollections(JsonNode root) {
        Set<String> fields = new HashSet<>();
        root.fieldNames().forEachRemaining(fields::add);
        boolean hasPrecondition = fields.remove(PRECONDITION);
        fields.remove(FORMAT_VERSION);
        Set<String> allowed = union(REQUIRED_COLLECTIONS, OPTIONAL_COLLECTIONS);
        require(allowed.containsAll(fields),
                "Versioned backup must contain exactly the supported collections");
        require(fields.containsAll(REQUIRED_COLLECTIONS),
                "Versioned backup must contain every required collection");
        require(!hasPrecondition || root.get(PRECONDITION).isObject(),
                "Airfield merge precondition must be a JSON object");
        for (String collection : fields) {
            require(root.get(collection).isArray(), "Versioned backup collections must be JSON arrays");
        }
    }

    private void validateBatteryPilotProperties(JsonNode root) {
        for (JsonNode battery : root.get("batteries")) {
            require(battery.isObject(), "Versioned backup battery records must be JSON objects");
            boolean legacy = battery.has("pilotKey");
            boolean current = battery.has("pilotKeys");
            require(legacy != current,
                    "Versioned backup battery records must contain exactly one pilot key property");
            require(!legacy || battery.get("pilotKey").isTextual(),
                    "Versioned backup battery pilotKey must be a string");
            require(!current || battery.get("pilotKeys").isArray(),
                    "Versioned backup battery pilotKeys must be an array");
        }
    }

    private void validateFlightCounts(JsonNode root) {
        for (JsonNode flight : root.get("flights")) {
            JsonNode count = flight.get("takeoffLandingCount");
            require(count == null || count.isNull()
                            || count.isIntegralNumber() && count.canConvertToInt() && count.intValue() > 0,
                    "Versioned flight takeoffLandingCount must be an integer from 1 to 2147483647");
        }
    }

    private void rejectPlaintextCredentials(JsonNode root) {
        JsonNode users = root.get("users");
        for (JsonNode user : users) {
            require(user.isObject() && !user.has("password"),
                    "Versioned backup user records may contain passwordHash only");
        }
    }

    private void validateKeys(BackupDocument document) {
        unique(document.users().stream().map(BackupDocument.UserRecord::key).toList());
        unique(document.pilots().stream().map(BackupDocument.PilotRecord::key).toList());
        unique(document.models().stream().map(BackupDocument.ModelRecord::key).toList());
        unique(document.batteries().stream().map(BackupDocument.BatteryRecord::key).toList());
        unique(document.airfields().stream().map(BackupDocument.AirfieldRecord::key).toList());
        unique(document.flights().stream().map(BackupDocument.FlightRecord::key).toList());
        unique(document.charges().stream().map(BackupDocument.ChargeRecord::key).toList());
        unique(document.maintenanceEntries().stream().map(BackupDocument.MaintenanceRecord::key).toList());
        unique(document.modelImages().stream().map(BackupDocument.ModelImageRecord::key).toList());
        unique(document.pilotImages().stream().map(BackupDocument.PilotImageRecord::key).toList());
        unique(document.comments().stream().map(BackupDocument.CommentRecord::key).toList());
        unique(document.auditEntries().stream().map(BackupDocument.AuditRecord::key).toList());
        Set<String> targets = new HashSet<>();
        document.historicalTargets().forEach(target -> require(target.type() != null
                        && validKey(target.key()) && target.removed()
                        && targets.add(target.type().name() + "\u0000" + target.key()),
                "Historical target identities must be unique and explicitly removed"));
    }

    private void validateHashes(List<BackupDocument.UserRecord> users) {
        users.forEach(user -> require(user.passwordHash() != null
                        && BCRYPT_HASH.matcher(user.passwordHash()).matches(),
                "Versioned backup contains an unsupported or corrupt password hash"));
    }

    private void unique(List<String> keys) {
        Set<String> seen = new HashSet<>();
        for (String key : keys) {
            require(validKey(key) && seen.add(key), "Versioned backup contains an invalid or duplicate key");
        }
    }

    private boolean validKey(String key) {
        return key != null && !key.isBlank() && key.length() <= MAX_KEY_LENGTH;
    }

    private Set<String> union(Set<String> names, Set<String> extra) {
        Set<String> result = new HashSet<>(names);
        result.addAll(extra);
        return result;
    }

    private void require(boolean valid, String message) {
        if (!valid) {
            throw ApiException.badRequest(message);
        }
    }
}
