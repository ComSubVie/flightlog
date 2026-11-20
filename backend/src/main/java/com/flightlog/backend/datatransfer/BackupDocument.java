package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.user.UserRole;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.flight.BatteryConnectionMode;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.model.BatteryCompatibilityResponse;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@JsonPropertyOrder({
        "formatVersion", "users", "pilots", "models", "batteries", "airfields", "flights", "charges",
        "maintenanceEntries", "modelImages", "comments", "auditEntries", "historicalTargets"
})
@Schema(
        description = "Complete version-1 JSON backup. This sensitive export includes password hashes and private history.",
        requiredProperties = {
                "formatVersion", "users", "pilots", "models", "batteries", "airfields", "flights", "charges",
                "maintenanceEntries", "modelImages", "comments", "auditEntries", "historicalTargets"
        })
public record BackupDocument(
        @Schema(description = "Backup format version.", example = "1")
        int formatVersion,
        List<UserRecord> users,
        List<PilotRecord> pilots,
        List<ModelRecord> models,
        List<BatteryRecord> batteries,
        List<AirfieldRecord> airfields,
        List<FlightRecord> flights,
        List<ChargeRecord> charges,
        List<MaintenanceRecord> maintenanceEntries,
        List<ModelImageRecord> modelImages,
        List<CommentRecord> comments,
        List<AuditRecord> auditEntries,
        List<HistoricalTargetRecord> historicalTargets) {

    public BackupDocument {
        users = List.copyOf(users);
        pilots = List.copyOf(pilots);
        models = List.copyOf(models);
        batteries = List.copyOf(batteries);
        airfields = List.copyOf(airfields);
        flights = List.copyOf(flights);
        charges = List.copyOf(charges);
        maintenanceEntries = List.copyOf(maintenanceEntries);
        modelImages = List.copyOf(modelImages);
        comments = List.copyOf(comments);
        auditEntries = List.copyOf(auditEntries);
        historicalTargets = List.copyOf(historicalTargets);
    }

    @JsonPropertyOrder({"key", "username", "passwordHash", "role"})
    @Schema(requiredProperties = {"key", "username", "passwordHash", "role"})
    public record UserRecord(
            String key,
            String username,
            @Schema(description = "Stored password hash. Never a plaintext password.")
            String passwordHash,
            UserRole role) {
    }

    @JsonPropertyOrder({"key", "name", "description", "registration", "managerKeys"})
    @Schema(requiredProperties = {"key", "name", "description", "registration", "managerKeys"})
    public record PilotRecord(
            String key,
            String name,
            @Schema(types = {"string", "null"})
            String description,
            @Schema(types = {"string", "null"})
            String registration,
            List<String> managerKeys) {
        public PilotRecord {
            managerKeys = List.copyOf(managerKeys);
        }
    }

    @JsonPropertyOrder({"key", "name", "buildDate", "type", "status", "pilotKeys", "batteryCompatibility"})
    @Schema(requiredProperties = {
            "key", "name", "buildDate", "type", "status", "pilotKeys", "batteryCompatibility"
    })
    public record ModelRecord(
            String key,
            String name,
            @Schema(types = {"string", "null"}, format = "date")
            LocalDate buildDate,
            ModelType type,
            ModelStatus status,
            List<String> pilotKeys,
            @Schema(types = {"object", "null"})
            BatteryCompatibilityResponse batteryCompatibility) {
        public ModelRecord {
            pilotKeys = List.copyOf(pilotKeys);
        }
    }

    @JsonPropertyOrder({
            "key", "pilotKey", "name", "cellCount", "capacity", "cRating", "weightGrams", "cycles",
            "purchaseDate", "status"
    })
    @Schema(requiredProperties = {
            "key", "pilotKey", "name", "cellCount", "capacity", "cRating", "weightGrams", "cycles",
            "purchaseDate", "status"
    })
    public record BatteryRecord(
            String key,
            String pilotKey,
            String name,
            Integer cellCount,
            BigDecimal capacity,
            BigDecimal cRating,
            @Schema(types = {"number", "null"})
            BigDecimal weightGrams,
            Integer cycles,
            LocalDate purchaseDate,
            BatteryStatus status) {
    }

    @JsonPropertyOrder({"key", "name", "latitude", "longitude"})
    @Schema(requiredProperties = {"key", "name", "latitude", "longitude"})
    public record AirfieldRecord(String key, String name, Double latitude, Double longitude) {
    }

    @JsonPropertyOrder({
            "key", "pilotKey", "airfieldKey", "modelKey", "batteryKeys", "takeoffAt", "durationSeconds",
            "takeoffLandingCount", "event", "batteryConnectionMode"
    })
    @Schema(requiredProperties = {
            "key", "pilotKey", "airfieldKey", "modelKey", "batteryKeys", "takeoffAt", "durationSeconds",
            "takeoffLandingCount", "event", "batteryConnectionMode"
    })
    public record FlightRecord(
            String key,
            String pilotKey,
            String airfieldKey,
            String modelKey,
            List<String> batteryKeys,
            Instant takeoffAt,
            Integer durationSeconds,
            @JsonUnwrapped FlightDetails details) {
        public FlightRecord {
            batteryKeys = List.copyOf(batteryKeys);
            details = details == null ? new FlightDetails(null, null, null) : details;
        }
    }

    @JsonPropertyOrder({"takeoffLandingCount", "event", "batteryConnectionMode"})
    @Schema(requiredProperties = {"takeoffLandingCount", "event", "batteryConnectionMode"})
    public record FlightDetails(
            @Schema(minimum = "1", maximum = "2147483647")
            Integer takeoffLandingCount,
            @Schema(types = {"string", "null"})
            String event,
            @Schema(types = {"string", "null"})
            BatteryConnectionMode batteryConnectionMode) {
        public FlightDetails {
            takeoffLandingCount = takeoffLandingCount == null ? 1 : takeoffLandingCount;
        }
    }

    @JsonPropertyOrder({"key", "batteryKey", "chargedAt", "capacityCharged", "cellVoltages", "cellResistances"})
    @Schema(requiredProperties = {
            "key", "batteryKey", "chargedAt", "capacityCharged", "cellVoltages", "cellResistances"
    })
    public record ChargeRecord(
            String key,
            String batteryKey,
            Instant chargedAt,
            BigDecimal capacityCharged,
            List<BigDecimal> cellVoltages,
            @Schema(types = {"array", "null"})
            List<BigDecimal> cellResistances) {
        public ChargeRecord {
            cellVoltages = List.copyOf(cellVoltages);
            cellResistances = cellResistances == null || cellResistances.isEmpty()
                    ? null : List.copyOf(cellResistances);
        }
    }

    @JsonPropertyOrder({"key", "modelKey", "date", "testEntry"})
    @Schema(requiredProperties = {"key", "modelKey", "date", "testEntry"})
    public record MaintenanceRecord(String key, String modelKey, LocalDate date, Boolean testEntry) {
    }

    @JsonPropertyOrder({"key", "modelKey", "imageBase64"})
    @Schema(requiredProperties = {"key", "modelKey", "imageBase64"})
    public record ModelImageRecord(String key, String modelKey, String imageBase64) {
    }

    @JsonPropertyOrder({"key", "targetType", "targetKey", "authorUsername", "text", "createdAt"})
    @Schema(requiredProperties = {
            "key", "targetType", "targetKey", "authorUsername", "text", "createdAt"
    })
    public record CommentRecord(
            String key,
            EntityType targetType,
            String targetKey,
            String authorUsername,
            String text,
            Instant createdAt) {
    }

    @JsonPropertyOrder({
            "key", "targetType", "targetKey", "actorUsername", "action", "summary", "createdAt"
    })
    @Schema(requiredProperties = {
            "key", "targetType", "targetKey", "actorUsername", "action", "summary", "createdAt"
    })
    public record AuditRecord(
            String key,
            EntityType targetType,
            String targetKey,
            String actorUsername,
            String action,
            String summary,
            Instant createdAt) {
    }

    @JsonPropertyOrder({"type", "key", "removed"})
    @Schema(
            description = "Typed identity for a legitimately removed target referenced by retained history.",
            requiredProperties = {"type", "key", "removed"})
    public record HistoricalTargetRecord(
            EntityType type,
            String key,
            @Schema(description = "True only when this typed target is intentionally retained as removed.")
            boolean removed) {
        public HistoricalTargetRecord {
            if (!removed) {
                throw new IllegalArgumentException("A historical target must be marked removed.");
            }
        }
    }
}
