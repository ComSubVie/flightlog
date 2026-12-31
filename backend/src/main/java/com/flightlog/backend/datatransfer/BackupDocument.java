package com.flightlog.backend.datatransfer;

import com.flightlog.backend.airfield.AirfieldMetadata;
import com.flightlog.backend.airfield.AirfieldType;
import com.flightlog.backend.airfield.AirfieldVisibility;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.user.UserRole;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.flight.BatteryConnectionMode;
import com.flightlog.backend.flight.FlightContext;
import com.flightlog.backend.flight.FlightPurpose;
import com.flightlog.backend.flight.WeatherCategory;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.model.BatteryCompatibilityResponse;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@JsonPropertyOrder({
        "formatVersion", "users", "pilots", "models", "batteries", "airfields", "flights", "charges",
        "maintenanceEntries", "modelImages", "pilotImages", "comments", "auditEntries", "historicalTargets",
        "airfieldMergePrecondition"
})
@Schema(
        description = "Complete version-1 JSON backup. This sensitive export includes password hashes and private history.",
        requiredProperties = {
                "formatVersion", "users", "pilots", "models", "batteries", "airfields", "flights", "charges",
                "maintenanceEntries", "modelImages", "pilotImages", "comments", "auditEntries", "historicalTargets"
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
        List<PilotImageRecord> pilotImages,
        List<CommentRecord> comments,
        List<AuditRecord> auditEntries,
        List<HistoricalTargetRecord> historicalTargets,
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        @Schema(types = {"object"}, implementation = AirfieldMergePrecondition.class,
                description = "Optional Merge-only precondition for generated files. Never present in exports.")
        AirfieldMergePrecondition airfieldMergePrecondition) {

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
        pilotImages = pilotImages == null ? List.of() : List.copyOf(pilotImages);
        comments = List.copyOf(comments);
        auditEntries = List.copyOf(auditEntries);
        historicalTargets = List.copyOf(historicalTargets);
    }

    @JsonPropertyOrder({"key", "username", "name", "email", "passwordHash", "role"})
    @Schema(requiredProperties = {"key", "username", "name", "email", "passwordHash", "role"})
    public static class UserRecord {
        private String key;
        private String username;
        private String name;
        private String email;
        private String passwordHash;
        private UserRole role;
        private boolean namePresent;
        private boolean emailPresent;

        public UserRecord() {
        }

        @JsonProperty
        public String key() {
            return key;
        }

        @JsonProperty
        public String username() {
            return username;
        }

        @JsonProperty
        @Schema(description = "Display name. Earlier version-1 backups may omit this property; Merge then "
                + "preserves a matched account's name and new records default to the username.")
        public String name() {
            return name;
        }

        @JsonProperty
        @Schema(types = {"string", "null"},
                description = "Nullable email address. Earlier version-1 backups may omit this property; Merge then "
                        + "preserves a matched account's email and new records default to no email.")
        public String email() {
            return email;
        }

        @JsonProperty
        @Schema(description = "Stored password hash. Never a plaintext password.")
        public String passwordHash() {
            return passwordHash;
        }

        @JsonProperty
        public UserRole role() {
            return role;
        }

        public boolean namePresent() {
            return namePresent;
        }

        public boolean emailPresent() {
            return emailPresent;
        }

        @JsonSetter
        public void setKey(String value) {
            key = value;
        }

        @JsonSetter
        public void setUsername(String value) {
            username = value;
        }

        @JsonSetter
        public void setName(String value) {
            namePresent = true;
            name = value;
        }

        @JsonSetter
        public void setEmail(String value) {
            emailPresent = true;
            email = value;
        }

        @JsonSetter
        public void setPasswordHash(String value) {
            passwordHash = value;
        }

        @JsonSetter
        public void setRole(UserRole value) {
            role = value;
        }

        @com.fasterxml.jackson.annotation.JsonIgnore
        void setNameForExport(String value) {
            namePresent = true;
            name = value;
        }

        @com.fasterxml.jackson.annotation.JsonIgnore
        void setEmailForExport(String value) {
            emailPresent = true;
            email = value;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof UserRecord value)) {
                return false;
            }
            return java.util.Objects.equals(key, value.key)
                    && java.util.Objects.equals(username, value.username)
                    && java.util.Objects.equals(name, value.name)
                    && java.util.Objects.equals(email, value.email)
                    && java.util.Objects.equals(passwordHash, value.passwordHash)
                    && role == value.role;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(key, username, name, email, passwordHash, role);
        }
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

    @JsonPropertyOrder({"key", "name", "buildDate", "type", "status", "pilotKeys", "batteryCompatibility",
            "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes"})
    @Schema(requiredProperties = {
            "key", "name", "buildDate", "type", "status", "pilotKeys", "batteryCompatibility",
            "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes"
    })
    public static class ModelRecord {
        private String key;
        private String name;
        private LocalDate buildDate;
        private ModelType type;
        private ModelStatus status;
        private List<String> pilotKeys = List.of();
        private BatteryCompatibilityResponse batteryCompatibility;
        private Integer wingspanMm;
        private Integer lengthMm;
        private BigDecimal weightGrams;
        private String manufacturer;
        private String sourceUrl;
        private String notes;
        private boolean wingspanMmPresent;
        private boolean lengthMmPresent;
        private boolean weightGramsPresent;
        private boolean manufacturerPresent;
        private boolean sourceUrlPresent;
        private boolean notesPresent;

        public ModelRecord() {
        }

        @JsonProperty
        public String key() {
            return key;
        }

        @JsonProperty
        public String name() {
            return name;
        }

        @JsonProperty
        @Schema(types = {"string", "null"}, format = "date")
        public LocalDate buildDate() {
            return buildDate;
        }

        @JsonProperty
        public ModelType type() {
            return type;
        }

        @JsonProperty
        public ModelStatus status() {
            return status;
        }

        @JsonProperty
        @Schema(types = {"array"})
        public List<String> pilotKeys() {
            return pilotKeys;
        }

        @JsonProperty
        @Schema(types = {"object", "null"})
        public BatteryCompatibilityResponse batteryCompatibility() {
            return batteryCompatibility;
        }

        @JsonProperty
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "1", maximum = "2147483647",
                description = "Wingspan in whole millimetres, from 1 through 2147483647, or null when not recorded.")
        public Integer wingspanMm() {
            return wingspanMm;
        }

        @JsonProperty
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "1", maximum = "2147483647",
                description = "Length in whole millimetres, from 1 through 2147483647, or null when not recorded.")
        public Integer lengthMm() {
            return lengthMm;
        }

        @JsonProperty
        @Schema(types = {"number", "null"}, minimum = "0", exclusiveMinimum = true,
                description = "Empty weight in grams, greater than zero, or null when not recorded; it excludes "
                        + "the battery and uses an empty fuel tank for IC engines.")
        public BigDecimal weightGrams() {
            return weightGrams;
        }

        @JsonProperty
        @Schema(types = {"string", "null"}, maxLength = com.flightlog.backend.model.ModelMetadata.MANUFACTURER_MAX_LENGTH,
                description = "Trimmed manufacturer or 3D-print designer, or null when not recorded.")
        public String manufacturer() {
            return manufacturer;
        }

        @JsonProperty
        @Schema(types = {"string", "null"}, format = "uri",
                maxLength = com.flightlog.backend.model.ModelMetadata.SOURCE_URL_MAX_LENGTH,
                description = "Trimmed source product page URL, or null when not recorded.")
        public String sourceUrl() {
            return sourceUrl;
        }

        @JsonProperty
        @Schema(types = {"string", "null"}, maxLength = com.flightlog.backend.model.ModelMetadata.NOTES_MAX_LENGTH,
                description = "Trimmed free-text notes, or null when not recorded.")
        public String notes() {
            return notes;
        }

        public boolean wingspanMmPresent() {
            return wingspanMmPresent;
        }

        public boolean lengthMmPresent() {
            return lengthMmPresent;
        }

        public boolean weightGramsPresent() {
            return weightGramsPresent;
        }

        public boolean manufacturerPresent() {
            return manufacturerPresent;
        }

        public boolean sourceUrlPresent() {
            return sourceUrlPresent;
        }

        public boolean notesPresent() {
            return notesPresent;
        }

        @JsonSetter
        public void setKey(String value) {
            key = value;
        }

        @JsonSetter
        public void setName(String value) {
            name = value;
        }

        @JsonSetter
        public void setBuildDate(LocalDate value) {
            buildDate = value;
        }

        @JsonSetter
        public void setType(ModelType value) {
            type = value;
        }

        @JsonSetter
        public void setStatus(ModelStatus value) {
            status = value;
        }

        @JsonSetter
        public void setPilotKeys(List<String> value) {
            pilotKeys = value == null ? List.of() : List.copyOf(value);
        }

        @JsonSetter
        public void setBatteryCompatibility(BatteryCompatibilityResponse value) {
            batteryCompatibility = value;
        }

        @JsonSetter
        @JsonDeserialize(using = BackupModelMetadataValidator.StrictIntegerDeserializer.class)
        public void setWingspanMm(Integer value) {
            wingspanMmPresent = true;
            wingspanMm = value;
        }

        @JsonSetter
        @JsonDeserialize(using = BackupModelMetadataValidator.StrictIntegerDeserializer.class)
        public void setLengthMm(Integer value) {
            lengthMmPresent = true;
            lengthMm = value;
        }

        @JsonSetter
        @JsonDeserialize(using = BackupModelMetadataValidator.StrictDecimalDeserializer.class)
        public void setWeightGrams(BigDecimal value) {
            weightGramsPresent = true;
            weightGrams = value;
        }

        @JsonSetter
        @JsonDeserialize(using = BackupModelMetadataValidator.StrictTextDeserializer.class)
        public void setManufacturer(String value) {
            manufacturerPresent = true;
            manufacturer = value;
        }

        @JsonSetter
        @JsonDeserialize(using = BackupModelMetadataValidator.StrictTextDeserializer.class)
        public void setSourceUrl(String value) {
            sourceUrlPresent = true;
            sourceUrl = value;
        }

        @JsonSetter
        @JsonDeserialize(using = BackupModelMetadataValidator.StrictTextDeserializer.class)
        public void setNotes(String value) {
            notesPresent = true;
            notes = value;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof ModelRecord value)) {
                return false;
            }
            return identityEquals(value) && associationEquals(value)
                    && numberMetadataEquals(value) && textMetadataEquals(value);
        }

        private boolean identityEquals(ModelRecord value) {
            return java.util.Objects.equals(key, value.key)
                    && java.util.Objects.equals(name, value.name)
                    && java.util.Objects.equals(buildDate, value.buildDate)
                    && type == value.type;
        }

        private boolean associationEquals(ModelRecord value) {
            return status == value.status
                    && java.util.Objects.equals(pilotKeys, value.pilotKeys)
                    && java.util.Objects.equals(batteryCompatibility, value.batteryCompatibility);
        }

        private boolean numberMetadataEquals(ModelRecord value) {
            return java.util.Objects.equals(wingspanMm, value.wingspanMm)
                    && java.util.Objects.equals(lengthMm, value.lengthMm)
                    && java.util.Objects.equals(weightGrams, value.weightGrams);
        }

        private boolean textMetadataEquals(ModelRecord value) {
            return java.util.Objects.equals(manufacturer, value.manufacturer)
                    && java.util.Objects.equals(sourceUrl, value.sourceUrl)
                    && java.util.Objects.equals(notes, value.notes);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(key, name, buildDate, type, status, pilotKeys, batteryCompatibility,
                    wingspanMm, lengthMm, weightGrams, manufacturer, sourceUrl, notes);
        }
    }

    @JsonPropertyOrder({
            "key", "pilotKeys", "name", "cellCount", "capacity", "cRating", "chargeCRating",
            "maxDischargeCRating", "manufacturer", "batteryType", "weightGrams", "cycles", "purchaseDate", "status"
    })
    @Schema(requiredProperties = {
            "key", "pilotKeys", "name", "cellCount", "capacity", "cRating", "chargeCRating",
            "maxDischargeCRating", "manufacturer", "batteryType", "weightGrams", "cycles", "purchaseDate", "status"
    })
    public record BatteryRecord(
            String key,
            @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
            @Schema(hidden = true)
            String pilotKey,
            List<String> pilotKeys,
            String name,
            Integer cellCount,
            BigDecimal capacity,
            @Schema(types = {"number", "null"}, minimum = "0.01", description = "Continuous discharge rating in C.")
            BigDecimal cRating,
            @Schema(implementation = BigDecimal.class, types = {"number", "null"}, minimum = "0.01",
                    description = "Independent charge rating in C.")
            JsonNode chargeCRating,
            @Schema(implementation = BigDecimal.class, types = {"number", "null"}, minimum = "0.01",
                    description = "Maximum discharge rating in C.")
            JsonNode maxDischargeCRating,
            @Schema(implementation = String.class, types = {"string", "null"},
                    description = "Trimmed manufacturer; blank means unknown.")
            JsonNode manufacturer,
            @Schema(implementation = String.class, types = {"string", "null"},
                    description = "Trimmed free-text type; blank means unknown.")
            JsonNode batteryType,
            @Schema(types = {"number", "null"})
            BigDecimal weightGrams,
            @Schema(types = {"integer", "null"}, format = "int32", minimum = "0", maximum = "2147483647")
            Integer cycles,
            @Schema(types = {"string", "null"}, format = "date") LocalDate purchaseDate,
            BatteryStatus status) {
        public BatteryRecord {
            if (pilotKeys == null && pilotKey != null) {
                pilotKeys = List.of(pilotKey);
            }
            pilotKey = null;
            if (pilotKeys != null) {
                pilotKeys = pilotKeys.stream()
                        .sorted(java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()))
                        .toList();
            }
        }
    }

    @JsonPropertyOrder({
            "key", "name", "latitude", "longitude", "elevationMeters", "types", "websiteUrl", "madbId",
            "ownerPilotKey", "visibility", "sharedPilotKeys", "aeroclub"
    })
    @Schema(requiredProperties = {
            "key", "name", "latitude", "longitude", "elevationMeters", "types", "websiteUrl", "madbId",
            "ownerPilotKey", "visibility", "sharedPilotKeys", "aeroclub"
    })
    public static class AirfieldRecord {
        private String key;
        private String name;
        private Double latitude;
        private Double longitude;
        private Double elevationMeters;
        private Set<AirfieldType> types;
        private String websiteUrl;
        private String madbId;
        private String ownerPilotKey;
        private AirfieldVisibility visibility;
        private boolean elevationMetersPresent;
        private boolean typesPresent;
        private boolean websiteUrlPresent;
        private boolean madbIdPresent;
        private boolean ownerPilotKeyPresent;
        private boolean visibilityPresent;
        private List<String> sharedPilotKeys;
        private boolean sharedPilotKeysPresent;
        private AeroclubRecord aeroclub;
        private boolean aeroclubPresent;

        public AirfieldRecord() {
        }

        public AirfieldRecord(String key, String name, Double latitude, Double longitude) {
            this.key = key;
            this.name = name;
            this.latitude = latitude;
            this.longitude = longitude;
        }

        public AirfieldRecord(
                String key, String name, Double latitude, Double longitude, AirfieldMetadata.Values metadata) {
            this.key = key;
            this.name = name;
            this.latitude = latitude;
            this.longitude = longitude;
            elevationMeters = metadata.elevationMeters();
            types = metadata.types();
            websiteUrl = metadata.websiteUrl();
            madbId = metadata.madbId();
            elevationMetersPresent = true;
            typesPresent = true;
            websiteUrlPresent = true;
            madbIdPresent = true;
        }

        public AirfieldRecord(String key, String name, Coordinates coordinates,
                AirfieldMetadata.Values metadata, Privacy privacy) {
            this(key, name, coordinates.latitude(), coordinates.longitude(), metadata);
            this.ownerPilotKey = privacy.ownerPilotKey();
            this.visibility = privacy.visibility();
            ownerPilotKeyPresent = true;
            visibilityPresent = true;
        }

        public record Coordinates(Double latitude, Double longitude) {
        }

        public record Privacy(String ownerPilotKey, AirfieldVisibility visibility) {
        }

        @JsonProperty
        public String key() {
            return key;
        }

        @JsonProperty
        public String name() {
            return name;
        }

        @JsonProperty
        public Double latitude() {
            return latitude;
        }

        @JsonProperty
        public Double longitude() {
            return longitude;
        }

        @JsonProperty
        @Schema(types = {"number", "null"}, minimum = "-100000", maximum = "100000")
        public Double elevationMeters() {
            return elevationMeters;
        }

        @JsonProperty
        @Schema(types = {"array"})
        public Set<AirfieldType> types() {
            return types;
        }

        @JsonProperty
        @Schema(types = {"string", "null"}, maxLength = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH, format = "uri",
                description = "Airfield website. Import rejects IPv4 and IPv6 hosts with 400 and no writes, "
                        + "for Merge and Replace. Exports contain the stored value unchanged.")
        public String websiteUrl() {
            return websiteUrl;
        }

        @JsonProperty
        @Schema(types = {"string", "null"}, maxLength = AirfieldMetadata.MADB_ID_MAX_LENGTH,
                pattern = AirfieldMetadata.MADB_ID_PATTERN,
                description = "Trimmed nonblank MA-DB reference: numeric ID, two-letter country-code plus "
                        + "decimal ID, or canonical https://ma-db.com/airfield/<decimal-id> URL.")
        public String madbId() {
            return madbId;
        }

        @JsonProperty
        @Schema(types = {"string", "null"})
        public String ownerPilotKey() {
            return ownerPilotKey;
        }

        @JsonProperty
        @Schema(description = "An airfield that is linked to an Aeroclub source must end up PUBLIC. The "
                + "effective Merge or Replace result is checked: an omitted visibility keeps the stored "
                + "value on Merge and means PUBLIC on Replace. A linked airfield that would end up PRIVATE "
                + "is rejected with 400 on preview and import, and nothing is written.")
        public AirfieldVisibility visibility() {
            return visibility;
        }

        @JsonProperty
        @Schema(types = {"array"}, nullable = false,
                description = "Complete exported share set. Earlier version-1 backups may omit this property.")
        public List<String> sharedPilotKeys() {
            return sharedPilotKeys;
        }

        @JsonProperty
        @Schema(types = {"object", "null"}, implementation = AeroclubRecord.class,
                description = "Confirmed Aeroclub source link and last-synchronized state; null means "
                        + "unlinked. Earlier version-1 backups may omit it: Merge then preserves the matched "
                        + "record's link and Replace starts unlinked. A linked airfield must be PUBLIC in the "
                        + "Merge or Replace result, otherwise preview and import fail with 400 (see visibility).")
        public AeroclubRecord aeroclub() {
            return aeroclub;
        }

        public boolean aeroclubPresent() {
            return aeroclubPresent;
        }

        @JsonSetter
        public void setAeroclub(AeroclubRecord value) {
            aeroclubPresent = true;
            aeroclub = value;
        }

        @com.fasterxml.jackson.annotation.JsonIgnore
        void setAeroclubForExport(AeroclubRecord value) {
            aeroclubPresent = true;
            aeroclub = value;
        }

        public boolean elevationMetersPresent() {
            return elevationMetersPresent;
        }

        public boolean typesPresent() {
            return typesPresent;
        }

        public boolean websiteUrlPresent() {
            return websiteUrlPresent;
        }

        public boolean madbIdPresent() {
            return madbIdPresent;
        }

        public boolean ownerPilotKeyPresent() {
            return ownerPilotKeyPresent;
        }

        public boolean visibilityPresent() {
            return visibilityPresent;
        }

        public boolean sharedPilotKeysPresent() {
            return sharedPilotKeysPresent;
        }

        @JsonSetter
        public void setKey(String value) {
            key = value;
        }

        @JsonSetter
        public void setName(String value) {
            name = value;
        }

        @JsonSetter
        public void setLatitude(Double value) {
            latitude = value;
        }

        @JsonSetter
        public void setLongitude(Double value) {
            longitude = value;
        }

        @JsonSetter
        public void setElevationMeters(Double value) {
            elevationMetersPresent = true;
            elevationMeters = value;
        }

        @JsonSetter
        public void setTypes(Set<AirfieldType> value) {
            typesPresent = true;
            types = value;
        }

        @JsonSetter
        public void setWebsiteUrl(String value) {
            websiteUrlPresent = true;
            websiteUrl = value;
        }

        @JsonSetter
        public void setMadbId(String value) {
            madbIdPresent = true;
            madbId = value;
        }

        @JsonSetter
        public void setOwnerPilotKey(String value) {
            ownerPilotKeyPresent = true;
            ownerPilotKey = value;
        }

        @JsonSetter
        public void setVisibility(AirfieldVisibility value) {
            visibilityPresent = true;
            visibility = value;
        }

        @JsonSetter
        public void setSharedPilotKeys(List<String> value) {
            sharedPilotKeysPresent = true;
            sharedPilotKeys = value;
        }

        @com.fasterxml.jackson.annotation.JsonIgnore
        void setSharedPilotKeysForExport(List<String> value) {
            sharedPilotKeysPresent = true;
            sharedPilotKeys = List.copyOf(value);
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof AirfieldRecord value)) {
                return false;
            }
            return coreFieldsEqual(value) && metadataFieldsEqual(value)
                    && java.util.Objects.equals(ownerPilotKey, value.ownerPilotKey)
                    && visibility == value.visibility
                    && java.util.Objects.equals(sharedPilotKeys, value.sharedPilotKeys)
                    && java.util.Objects.equals(aeroclub, value.aeroclub);
        }

        private boolean coreFieldsEqual(AirfieldRecord value) {
            return java.util.Objects.equals(key, value.key)
                    && java.util.Objects.equals(name, value.name)
                    && java.util.Objects.equals(latitude, value.latitude)
                    && java.util.Objects.equals(longitude, value.longitude);
        }

        private boolean metadataFieldsEqual(AirfieldRecord value) {
            return java.util.Objects.equals(elevationMeters, value.elevationMeters)
                    && java.util.Objects.equals(types, value.types)
                    && java.util.Objects.equals(websiteUrl, value.websiteUrl)
                    && java.util.Objects.equals(madbId, value.madbId);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(key, name, latitude, longitude, elevationMeters, types, websiteUrl, madbId,
                    ownerPilotKey, visibility, sharedPilotKeys, aeroclub);
        }
    }

    @JsonPropertyOrder({"clubId", "vereinsnummer", "zvr", "odaLink", "homepage", "baseline"})
    @Schema(description = "Allow-listed Aeroclub source identifiers, candidate links, and the "
            + "last-synchronized field state. The baseline website is the selected URL and is null or equal "
            + "to one candidate link.",
            requiredProperties = {"clubId", "vereinsnummer", "zvr", "odaLink", "homepage", "baseline"})
    public record AeroclubRecord(
            @Schema(minLength = 1, maxLength = 64, description = "Source club identifier string.")
            String clubId,
            @Schema(types = {"string", "null"}, maxLength = 64) String vereinsnummer,
            @Schema(types = {"string", "null"}, maxLength = 64) String zvr,
            @Schema(types = {"string", "null"}, maxLength = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH,
                    format = "uri", description = "Canonical absolute HTTP(S) URL with a domain name (no IPv4 or IPv6 address) or null.") String odaLink,
            @Schema(types = {"string", "null"}, maxLength = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH,
                    format = "uri", description = "Canonical absolute HTTP(S) URL with a domain name (no IPv4 or IPv6 address) or null.") String homepage,
            AeroclubBaseline baseline) {
    }

    @JsonPropertyOrder({"name", "latitude", "longitude", "websiteUrl"})
    @Schema(requiredProperties = {"name", "latitude", "longitude", "websiteUrl"})
    public record AeroclubBaseline(
            @Schema(minLength = 1, maxLength = 120, pattern = com.flightlog.backend.common.web.RequestSchemas.NONBLANK)
            String name,
            @Schema(minimum = "-90", maximum = "90") Double latitude,
            @Schema(minimum = "-180", maximum = "180") Double longitude,
            @Schema(types = {"string", "null"}, maxLength = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH,
                    format = "uri", description = "Canonical absolute HTTP(S) URL with a domain name (no IP address); null or equal to a candidate link.")
            String websiteUrl) {
    }

    @JsonPropertyOrder({"airfields", "sourceLinks"})
    @Schema(description = "Optional transient Merge precondition carried only by generated files and never "
            + "exported. It records the expected existence and complete state of every selected airfield "
            + "and the expected holder of every selected source club identifier. Preview and import reject "
            + "any difference with 409; Replace rejects the file with 400.",
            requiredProperties = {"airfields", "sourceLinks"})
    public record AirfieldMergePrecondition(
            List<AirfieldExpectation> airfields, List<SourceLinkExpectation> sourceLinks) {
    }

    @JsonPropertyOrder({"key", "exists", "state"})
    @Schema(requiredProperties = {"key", "exists", "state"})
    public record AirfieldExpectation(
            @Schema(minLength = 1, description = "Stable transfer key of a selected airfield; unique in the list "
                    + "and equal to the keys of the selected airfield records.")
            String key,
            boolean exists,
            @Schema(types = {"object", "null"}, implementation = AirfieldRecord.class,
                    description = "Complete expected exported airfield state; null exactly when exists is false.")
            AirfieldRecord state) {
    }

    @JsonPropertyOrder({"clubId", "airfieldKey"})
    @Schema(requiredProperties = {"clubId", "airfieldKey"})
    public record SourceLinkExpectation(
            @Schema(minLength = 1, maxLength = 64, description = "Source club identifier of a selected record; "
                    + "unique in the list.")
            String clubId,
            @Schema(types = {"string", "null"}, minLength = 1,
                    description = "Key of the airfield expected to hold this club identifier; null when "
                            + "no airfield holds it.")
            String airfieldKey) {
    }

    @JsonPropertyOrder({
            "key", "pilotKey", "airfieldKey", "modelKey", "batteryKeys", "takeoffAt", "durationSeconds",
            "takeoffLandingCount", "event", "batteryConnectionMode", "purpose", "weather",
            "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "airPressureHpa",
            "humidityPercent", "sunDurationSeconds", "weatherCategory", "energyUsedWh", "fuelUsedMl",
            "motorRunTimeSeconds"
    })
    @Schema(requiredProperties = {
            "key", "pilotKey", "airfieldKey", "modelKey", "batteryKeys", "takeoffAt", "durationSeconds",
            "takeoffLandingCount", "event", "batteryConnectionMode", "purpose", "weather",
            "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "airPressureHpa",
            "humidityPercent", "sunDurationSeconds", "weatherCategory", "energyUsedWh", "fuelUsedMl",
            "motorRunTimeSeconds"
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
            details = details == null ? new FlightDetails(null, null, null, null, null, null, null, null, null,
                    null, null, null, null, null, null, null) : details;
        }
    }

    @JsonPropertyOrder({"takeoffLandingCount", "event", "batteryConnectionMode", "purpose", "weather",
            "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "airPressureHpa",
            "humidityPercent", "sunDurationSeconds", "weatherCategory", "energyUsedWh", "fuelUsedMl",
            "motorRunTimeSeconds"})
    @Schema(requiredProperties = {"takeoffLandingCount", "event", "batteryConnectionMode", "purpose", "weather",
            "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "airPressureHpa",
            "humidityPercent", "sunDurationSeconds", "weatherCategory", "energyUsedWh", "fuelUsedMl",
            "motorRunTimeSeconds"})
    public record FlightDetails(
            @Schema(minimum = "1", maximum = "2147483647")
            Integer takeoffLandingCount,
            @Schema(types = {"string", "null"})
            String event,
            @Schema(types = {"string", "null"})
            BatteryConnectionMode batteryConnectionMode,
            @JsonDeserialize(using = FlightContext.StrictPurposeDeserializer.class)
            @Schema(types = {"string", "null"}, description = FlightContext.PURPOSE_DESCRIPTION)
            FlightPurpose purpose,
            @JsonDeserialize(using = FlightContext.StrictTextDeserializer.class)
            @Schema(types = {"string", "null"}, maxLength = FlightContext.WEATHER_MAX_LENGTH,
                    description = FlightContext.WEATHER_DESCRIPTION)
            String weather,
            @JsonDeserialize(using = FlightContext.StrictDecimalDeserializer.class)
            @Schema(types = {"number", "null"}, minimum = "-100", maximum = "100",
                    description = FlightContext.TEMPERATURE_DESCRIPTION)
            BigDecimal temperatureCelsius,
            @JsonDeserialize(using = FlightContext.StrictDecimalDeserializer.class)
            @Schema(types = {"number", "null"}, minimum = "0",
                    description = FlightContext.WIND_SPEED_DESCRIPTION)
            BigDecimal windSpeedKmh,
            @JsonDeserialize(using = FlightContext.StrictDecimalDeserializer.class)
            @Schema(types = {"number", "null"}, minimum = "0",
                    description = FlightContext.WIND_GUST_DESCRIPTION)
            BigDecimal windGustKmh,
            @JsonDeserialize(using = FlightContext.StrictIntegerDeserializer.class)
            @Schema(types = {"integer", "null"}, format = "int32", minimum = "0", maximum = "359",
                    description = FlightContext.WIND_DIRECTION_DESCRIPTION)
            Integer windDirectionDegrees,
            @JsonDeserialize(using = FlightContext.StrictDecimalDeserializer.class)
            @Schema(types = {"number", "null"}, minimum = "0", maximum = "1500",
                    description = FlightContext.AIR_PRESSURE_DESCRIPTION)
            BigDecimal airPressureHpa,
            @JsonDeserialize(using = FlightContext.StrictDecimalDeserializer.class)
            @Schema(types = {"number", "null"}, minimum = "0", maximum = "100",
                    description = FlightContext.HUMIDITY_DESCRIPTION)
            BigDecimal humidityPercent,
            @JsonDeserialize(using = FlightContext.StrictIntegerDeserializer.class)
            @Schema(types = {"integer", "null"}, format = "int32", minimum = "0", maximum = "600",
                    description = FlightContext.SUN_DURATION_DESCRIPTION)
            Integer sunDurationSeconds,
            @JsonDeserialize(using = FlightContext.StrictWeatherCategoryDeserializer.class)
            @Schema(types = {"string", "null"}, description = FlightContext.WEATHER_CATEGORY_DESCRIPTION)
            WeatherCategory weatherCategory,
            @JsonDeserialize(using = FlightContext.StrictDecimalDeserializer.class)
            @Schema(types = {"number", "null"},
                    description = FlightContext.ENERGY_USED_DESCRIPTION)
            BigDecimal energyUsedWh,
            @JsonDeserialize(using = FlightContext.StrictDecimalDeserializer.class)
            @Schema(types = {"number", "null"},
                    description = FlightContext.FUEL_USED_DESCRIPTION)
            BigDecimal fuelUsedMl,
            @JsonDeserialize(using = FlightContext.StrictIntegerDeserializer.class)
            @Schema(types = {"integer", "null"}, format = "int32", minimum = "1", maximum = "2147483647",
                    description = FlightContext.MOTOR_RUN_TIME_DESCRIPTION)
            Integer motorRunTimeSeconds) {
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

    @JsonPropertyOrder({"key", "pilotKey", "imageBase64"})
    @Schema(requiredProperties = {"key", "pilotKey", "imageBase64"})
    public record PilotImageRecord(String key, String pilotKey, String imageBase64) {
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
