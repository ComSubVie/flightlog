package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.audit.AuditEntry;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.battery.ChargeRepository;
import com.flightlog.backend.comment.Comment;
import com.flightlog.backend.comment.CommentRepository;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.flight.BatteryConnectionMode;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.maintenance.MaintenanceRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.model.BatteryCompatibilityRequest;
import com.flightlog.backend.model.ModelImage;
import com.flightlog.backend.model.ModelImageRepository;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=backup-admin",
        "flightlog.bootstrap-admin.password=SyntheticBackupAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-backup-export;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class BackupExportApiTest {
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();
    private static final String ADMIN_PASSWORD = "SyntheticBackupAdmin2026!";
    private static final String PILOT_PASSWORD = "SyntheticPilotPassword2026!";
    private static final String VIEWER_PASSWORD = "SyntheticViewerPassword2026!";
    private static final Instant SOURCE_TIME = Instant.parse("2025-02-03T04:05:06.789Z");
    private static final byte[] STORED_IMAGE = {0, 1, 0x7f, (byte) 0x80, (byte) 0xff};
    private static final List<String> BACKUP_COLLECTIONS = List.of(
            "users", "pilots", "models", "batteries", "airfields", "flights", "charges",
            "maintenanceEntries", "modelImages", "comments", "auditEntries", "historicalTargets");
    private static final Map<String, Integer> BACKUP_ROUTE_STATUS_TRIGGERS = Map.ofEntries(
            Map.entry("ADMIN accepts application/json", 200),
            Map.entry("missing bearer authentication", 401),
            Map.entry("invalid bearer authentication", 401),
            Map.entry("authenticated PILOT role", 403),
            Map.entry("authenticated VIEWER role", 403),
            Map.entry("Accept excludes application/json", 406),
            Map.entry("serialized backup exceeds 64 MiB", 413),
            Map.entry("live snapshot record lacks stable identity", 500));
    private final Set<String> observedBackupRouteTriggers = new HashSet<>();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private PilotRepository pilotRepository;

    @Autowired
    private AircraftModelRepository modelRepository;

    @Autowired
    private BatteryRepository batteryRepository;

    @Autowired
    private AirfieldRepository airfieldRepository;

    @Autowired
    private FlightRepository flightRepository;

    @Autowired
    private ChargeRepository chargeRepository;

    @Autowired
    private MaintenanceRepository maintenanceRepository;

    @Autowired
    private ModelImageRepository modelImageRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private AuditEntryRepository auditRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void exportsCompleteStableCoherentAndProtectedVersionOneSnapshot() throws Exception {
        UserAccount admin = userRepository.findByUsername("backup-admin").orElseThrow();
        admin.setTransferKey("user-admin");
        userRepository.saveAndFlush(admin);
        String adminToken = login("backup-admin", ADMIN_PASSWORD);
        assertEmptyOptionalCollections(adminToken);
        Fixture fixture = seedCompleteSyntheticInventory();
        String pilotToken = login("backup-pilot", PILOT_PASSWORD);
        String viewerToken = login("backup-viewer", VIEWER_PASSWORD);

        expectBackupStatus("missing bearer authentication",
                get("/api/data-transfers/backup").accept(MediaType.APPLICATION_JSON));
        expectBackupStatus("invalid bearer authentication",
                get("/api/data-transfers/backup").accept(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.synthetic.token"));
        expectBackupStatus("authenticated PILOT role",
                get("/api/data-transfers/backup").accept(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + pilotToken));
        expectBackupStatus("authenticated VIEWER role",
                get("/api/data-transfers/backup").accept(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken));
        MvcResult accepted = expectBackupStatus("ADMIN accepts application/json",
                get("/api/data-transfers/backup")
                        .accept(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken));
        assertEquals(MediaType.APPLICATION_JSON_VALUE, accepted.getResponse().getContentType());
        assertTrue(accepted.getResponse().getHeader(HttpHeaders.CACHE_CONTROL).contains("no-store"));
        String disposition = accepted.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION);
        assertNotNull(disposition);
        assertTrue(disposition.matches("attachment; filename=\"flightlog-backup-\\d{8}T\\d{6}Z\\.json\""));
        JsonNode backup = MAPPER.readTree(accepted.getResponse().getContentAsByteArray());
        assertCompleteInventory(backup, fixture);
        assertNoForbiddenProperties(backup);
        assertFalse(accepted.getResponse().getContentAsString().contains(ADMIN_PASSWORD));
        assertFalse(accepted.getResponse().getContentAsString().contains(PILOT_PASSWORD));

        expectBackupStatus("Accept excludes application/json",
                get("/api/data-transfers/backup").accept(MediaType.TEXT_PLAIN)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken));
        assertOpenApiContract();

        assertOversizedBackupFailsExplicitly(adminToken, fixture.model());
        assertIncompleteSnapshotFailsExplicitly(adminToken);
        assertEquals(BACKUP_ROUTE_STATUS_TRIGGERS.keySet(), observedBackupRouteTriggers,
                "The test-owned route/status trigger matrix must be complete.");
    }

    private Fixture seedCompleteSyntheticInventory() {
        UserAccount admin = userRepository.findByUsername("backup-admin").orElseThrow();
        admin.setTransferKey("user-admin");
        userRepository.saveAndFlush(admin);
        UserAccount pilotManager = new UserAccount("backup-pilot",
                passwordEncoder.encode(PILOT_PASSWORD), UserRole.PILOT);
        pilotManager.setTransferKey("user-pilot");
        pilotManager = userRepository.saveAndFlush(pilotManager);
        UserAccount secondManager = new UserAccount("backup-second-pilot",
                "synthetic-stored-hash-v1", UserRole.PILOT);
        secondManager.setTransferKey("user-second-pilot");
        secondManager = userRepository.saveAndFlush(secondManager);
        UserAccount viewer = new UserAccount("backup-viewer",
                passwordEncoder.encode(VIEWER_PASSWORD), UserRole.VIEWER);
        viewer.setTransferKey("user-viewer");
        viewer = userRepository.saveAndFlush(viewer);

        List<String> bulkUserKeys = new ArrayList<>();
        for (int index = 0; index < 101; index++) {
            String suffix = String.format("%03d", index);
            UserAccount account = new UserAccount("backup-bulk-" + suffix, "synthetic-bulk-hash-v1",
                    UserRole.VIEWER);
            account.setTransferKey("user-bulk-" + suffix);
            userRepository.save(account);
            bulkUserKeys.add(account.getTransferKey());
        }
        userRepository.flush();

        Pilot pilotA = new Pilot("Synthetic Ω pilot", "Private synthetic description", "SYN-001");
        pilotA.setTransferKey("pilot-primary");
        pilotA.getManagers().add(pilotManager);
        pilotA.getManagers().add(secondManager);
        pilotA = pilotRepository.saveAndFlush(pilotA);
        Pilot pilotB = new Pilot("Synthetic retired-history pilot", null, null);
        pilotB.setTransferKey("pilot-history");
        pilotB.getManagers().add(secondManager);
        pilotB = pilotRepository.saveAndFlush(pilotB);

        AircraftModel model = new AircraftModel(pilotA, "Synthetic Ω model", LocalDate.of(2024, 3, 4),
                ModelStatus.MAINTENANCE_NEEDED, ModelType.DRONE);
        model.setTransferKey("model-shared");
        model.addPilot(pilotB);
        model.setBatteryCompatibility(new BatteryCompatibilityRequest(
                new BigDecimal("2"), new BigDecimal("8"), new BigDecimal("900.00"),
                new BigDecimal("4000.00"), new BigDecimal("50.25"), new BigDecimal("500.75")));
        model = modelRepository.saveAndFlush(model);

        Battery batteryA = new Battery(pilotA, "Synthetic active pack", 3, new BigDecimal("2200.00"),
                new BigDecimal("45.00"));
        batteryA.setTransferKey("battery-active");
        batteryA.setPurchaseDate(LocalDate.of(2023, 4, 5));
        batteryA.setWeightGrams(new BigDecimal("123.45"));
        batteryA.initializeDevelopmentState(17, BatteryStatus.ACTIVE);
        batteryA = batteryRepository.saveAndFlush(batteryA);
        Battery retiredBattery = new Battery(pilotB, "Synthetic retired pack", 4, new BigDecimal("3000.00"),
                new BigDecimal("50.00"));
        retiredBattery.setTransferKey("battery-retired");
        retiredBattery.setPurchaseDate(LocalDate.of(2022, 6, 7));
        retiredBattery.setWeightGrams(new BigDecimal("234.56"));
        retiredBattery.initializeDevelopmentState(42, BatteryStatus.RETIRED);
        retiredBattery = batteryRepository.saveAndFlush(retiredBattery);

        Airfield airfield = airfieldRepository.saveAndFlush(new Airfield("Synthetic Ω field", 41.25, -72.5));
        airfield.setTransferKey("airfield-north");
        airfield = airfieldRepository.saveAndFlush(airfield);

        Flight historyFlight = new Flight(pilotB, airfield, model, Set.of(retiredBattery));
        historyFlight.setTransferKey("flight-retired-battery");
        historyFlight.setFlightDetails(SOURCE_TIME, 615, "Synthetic retained history", BatteryConnectionMode.SERIES);
        historyFlight = flightRepository.saveAndFlush(historyFlight);

        model.removePilot(pilotB);
        modelRepository.saveAndFlush(model);

        List<String> flightKeys = new ArrayList<>();
        flightKeys.add("flight-retired-battery");
        for (int index = 0; index < 101; index++) {
            String key = "flight-bulk-" + String.format("%03d", index);
            Flight flight = new Flight(pilotA, airfield, model, Set.of(batteryA));
            flight.setTransferKey(key);
            flight.setFlightDetails(SOURCE_TIME.plusSeconds(index + 1L), 60 + index,
                    "Synthetic paged flight " + index, index % 2 == 0
                            ? BatteryConnectionMode.PARALLEL : null);
            flightRepository.save(flight);
            flightKeys.add(key);
        }
        flightRepository.flush();

        List<String> chargeKeys = new ArrayList<>();
        Charge sourceCharge = new Charge(batteryA.getId(), SOURCE_TIME, new BigDecimal("1800.25"),
                List.of(new BigDecimal("3.72"), new BigDecimal("3.71"), new BigDecimal("3.73")),
                List.of(new BigDecimal("0.001"), new BigDecimal("0.002"), new BigDecimal("0.003")));
        sourceCharge.setTransferKey("charge-source");
        chargeRepository.saveAndFlush(sourceCharge);
        chargeKeys.add("charge-source");
        for (int index = 0; index < 101; index++) {
            String key = "charge-bulk-" + String.format("%03d", index);
            Charge charge = new Charge(batteryA.getId(), SOURCE_TIME.plusSeconds(index + 10L),
                    new BigDecimal("1000.00").add(BigDecimal.valueOf(index)),
                    List.of(new BigDecimal("3.70"), new BigDecimal("3.71"), new BigDecimal("3.72")), null);
            charge.setTransferKey(key);
            chargeRepository.save(charge);
            chargeKeys.add(key);
        }
        chargeRepository.flush();

        MaintenanceEntry maintenance = new MaintenanceEntry(model, LocalDate.of(2025, 1, 2), true);
        maintenance.setTransferKey("maintenance-inspection");
        maintenanceRepository.saveAndFlush(maintenance);

        ModelImage image = new ModelImage(model, STORED_IMAGE.clone());
        image.setTransferKey("image-normalized-bytes");
        modelImageRepository.saveAndFlush(image);

        List<String> commentKeys = new ArrayList<>();
        Comment sourceComment = new Comment(EntityType.FLIGHT, historyFlight.getId(), "backup-pilot",
                "Synthetic Ω private comment", SOURCE_TIME);
        sourceComment.setTransferKey("comment-source");
        commentRepository.saveAndFlush(sourceComment);
        commentKeys.add("comment-source");
        for (int index = 0; index < 101; index++) {
            String key = "comment-bulk-" + String.format("%03d", index);
            Comment comment = new Comment(EntityType.FLIGHT, historyFlight.getId(), "backup-second-pilot",
                    "Synthetic paged comment " + index, SOURCE_TIME.plusSeconds(index + 20L));
            comment.setTransferKey(key);
            commentRepository.save(comment);
            commentKeys.add(key);
        }
        commentRepository.flush();

        List<String> auditKeys = new ArrayList<>();
        AuditEntry sourceAudit = new AuditEntry(EntityType.USER, admin.getId(), "backup-admin",
                "SYNTHETIC_BACKUP_TEST", "Synthetic source actor and history");
        sourceAudit.setTransferKey("audit-user-source");
        sourceAudit = auditRepository.saveAndFlush(sourceAudit);
        auditKeys.add("audit-user-source");
        for (int index = 0; index < 101; index++) {
            String key = "audit-bulk-" + String.format("%03d", index);
            AuditEntry entry = new AuditEntry(EntityType.FLIGHT, historyFlight.getId(), "backup-second-pilot",
                    "SYNTHETIC_HISTORY", "Synthetic paged audit " + index);
            entry.setTransferKey(key);
            auditRepository.save(entry);
            auditKeys.add(key);
        }
        auditRepository.flush();

        return new Fixture(admin, pilotManager, secondManager, viewer, pilotA, pilotB, model, batteryA,
                retiredBattery, airfield, historyFlight, sourceAudit.getCreatedAt(), bulkUserKeys, flightKeys,
                chargeKeys, commentKeys, auditKeys);
    }

    private void assertEmptyOptionalCollections(String adminToken) throws Exception {
        JsonNode emptySnapshot = MAPPER.readTree(mockMvc.perform(get("/api/data-transfers/backup")
                        .accept(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
        assertEquals(1, emptySnapshot.path("users").size());
        for (String collection : BACKUP_COLLECTIONS) {
            if (!"users".equals(collection)) {
                assertTrue(emptySnapshot.path(collection).isArray(), collection + " must always be an array");
                assertEquals(0, emptySnapshot.path(collection).size(), collection + " starts empty");
            }
        }
    }

    private void assertCompleteInventory(JsonNode backup, Fixture fixture) throws Exception {
        assertEquals(1, backup.path("formatVersion").asInt());
        Set<String> expectedRootFields = new HashSet<>(BACKUP_COLLECTIONS);
        expectedRootFields.add("formatVersion");
        assertEquals(expectedRootFields, fieldNames(backup));
        assertEquals(userRepository.count(), backup.path("users").size());
        assertEquals(pilotRepository.count(), backup.path("pilots").size());
        assertEquals(modelRepository.count(), backup.path("models").size());
        assertEquals(batteryRepository.count(), backup.path("batteries").size());
        assertEquals(airfieldRepository.count(), backup.path("airfields").size());
        assertEquals(flightRepository.count(), backup.path("flights").size());
        assertEquals(chargeRepository.count(), backup.path("charges").size());
        assertEquals(maintenanceRepository.count(), backup.path("maintenanceEntries").size());
        assertEquals(modelImageRepository.count(), backup.path("modelImages").size());
        assertEquals(commentRepository.count(), backup.path("comments").size());
        assertEquals(auditRepository.count(), backup.path("auditEntries").size());
        assertEquals(0, backup.path("historicalTargets").size());

        Set<String> expectedUsers = new HashSet<>(fixture.bulkUserKeys());
        expectedUsers.addAll(Set.of("user-admin", "user-pilot", "user-second-pilot", "user-viewer"));
        assertEquals(expectedUsers, values(backup.path("users"), "key"));
        assertEquals(new HashSet<>(fixture.flightKeys()), values(backup.path("flights"), "key"));
        assertEquals(new HashSet<>(fixture.chargeKeys()), values(backup.path("charges"), "key"));
        assertEquals(new HashSet<>(fixture.commentKeys()), values(backup.path("comments"), "key"));
        assertEquals(new HashSet<>(fixture.auditKeys()), values(backup.path("auditEntries"), "key"));
        assertEquals(Set.of("pilot-primary", "pilot-history"), values(backup.path("pilots"), "key"));
        assertEquals(Set.of("model-shared"), values(backup.path("models"), "key"));
        assertEquals(Set.of("battery-active", "battery-retired"), values(backup.path("batteries"), "key"));
        assertEquals(Set.of("airfield-north"), values(backup.path("airfields"), "key"));
        assertEquals(Set.of("maintenance-inspection"), values(backup.path("maintenanceEntries"), "key"));
        assertEquals(Set.of("image-normalized-bytes"), values(backup.path("modelImages"), "key"));

        JsonNode pilot = find(backup.path("pilots"), "key", "pilot-primary");
        assertEquals("Synthetic Ω pilot", pilot.path("name").asText());
        assertEquals("Private synthetic description", pilot.path("description").asText());
        assertEquals("SYN-001", pilot.path("registration").asText());
        assertEquals(Set.of("user-pilot", "user-second-pilot"), values(pilot.path("managerKeys")));
        JsonNode pilotWithoutOptionalFields = find(backup.path("pilots"), "key", "pilot-history");
        assertTrue(pilotWithoutOptionalFields.path("description").isNull());
        assertTrue(pilotWithoutOptionalFields.path("registration").isNull());
        JsonNode model = find(backup.path("models"), "key", "model-shared");
        assertEquals("Synthetic Ω model", model.path("name").asText());
        assertEquals("2024-03-04", model.path("buildDate").asText());
        assertEquals("DRONE", model.path("type").asText());
        assertEquals("MAINTENANCE_NEEDED", model.path("status").asText());
        assertEquals(Set.of("pilot-primary"), values(model.path("pilotKeys")));
        assertTrue(model.path("batteryCompatibility").isObject());
        assertEquals(2, model.path("batteryCompatibility").path("minCells").asInt());
        assertEquals(8, model.path("batteryCompatibility").path("maxCells").asInt());
        assertJsonDecimal(new BigDecimal("900.00"), model.path("batteryCompatibility").path("minCapacity"));
        assertJsonDecimal(new BigDecimal("4000.00"), model.path("batteryCompatibility").path("maxCapacity"));
        assertJsonDecimal(new BigDecimal("50.25"), model.path("batteryCompatibility").path("minWeightGrams"));
        assertJsonDecimal(new BigDecimal("500.75"), model.path("batteryCompatibility").path("maxWeightGrams"));

        JsonNode retired = find(backup.path("batteries"), "key", "battery-retired");
        assertEquals("pilot-history", retired.path("pilotKey").asText());
        assertEquals("Synthetic retired pack", retired.path("name").asText());
        assertEquals(4, retired.path("cellCount").asInt());
        assertJsonDecimal(new BigDecimal("3000.00"), retired.path("capacity"));
        assertJsonDecimal(new BigDecimal("50.00"), retired.path("cRating"));
        assertEquals("RETIRED", retired.path("status").asText());
        assertEquals(42, retired.path("cycles").asInt());
        assertJsonDecimal(new BigDecimal("234.56"), retired.path("weightGrams"));
        assertEquals("2022-06-07", retired.path("purchaseDate").asText());
        JsonNode active = find(backup.path("batteries"), "key", "battery-active");
        assertEquals("pilot-primary", active.path("pilotKey").asText());
        assertEquals("Synthetic active pack", active.path("name").asText());
        assertEquals(3, active.path("cellCount").asInt());
        assertJsonDecimal(new BigDecimal("2200.00"), active.path("capacity"));
        assertJsonDecimal(new BigDecimal("45.00"), active.path("cRating"));
        assertEquals(17, active.path("cycles").asInt());
        assertEquals("2023-04-05", active.path("purchaseDate").asText());
        assertEquals("ACTIVE", active.path("status").asText());
        assertJsonDecimal(new BigDecimal("123.45"), active.path("weightGrams"));
        JsonNode exportedAirfield = find(backup.path("airfields"), "key", "airfield-north");
        assertEquals("Synthetic Ω field", exportedAirfield.path("name").asText());
        assertEquals(41.25, exportedAirfield.path("latitude").asDouble());
        assertEquals(-72.5, exportedAirfield.path("longitude").asDouble());
        JsonNode historicFlight = find(backup.path("flights"), "key", "flight-retired-battery");
        assertEquals("pilot-history", historicFlight.path("pilotKey").asText());
        assertEquals("model-shared", historicFlight.path("modelKey").asText());
        assertEquals("airfield-north", historicFlight.path("airfieldKey").asText());
        assertEquals(Set.of("battery-retired"), values(historicFlight.path("batteryKeys")));
        assertEquals("SERIES", historicFlight.path("batteryConnectionMode").asText());
        assertEquals("Synthetic retained history", historicFlight.path("event").asText());
        assertEquals(SOURCE_TIME, Instant.parse(historicFlight.path("takeoffAt").asText()));
        assertEquals(615, historicFlight.path("durationSeconds").asInt());
        JsonNode pagedFlight = find(backup.path("flights"), "key", "flight-bulk-000");
        assertEquals("pilot-primary", pagedFlight.path("pilotKey").asText());
        assertEquals("airfield-north", pagedFlight.path("airfieldKey").asText());
        assertEquals("model-shared", pagedFlight.path("modelKey").asText());
        assertEquals(Set.of("battery-active"), values(pagedFlight.path("batteryKeys")));
        assertTrue(find(backup.path("flights"), "key", "flight-bulk-001")
                .path("batteryConnectionMode").isNull());
        JsonNode maintenance = find(backup.path("maintenanceEntries"), "key", "maintenance-inspection");
        assertEquals("model-shared", maintenance.path("modelKey").asText());
        assertEquals("2025-01-02", maintenance.path("date").asText());
        assertTrue(maintenance.path("testEntry").asBoolean());

        JsonNode charge = find(backup.path("charges"), "key", "charge-source");
        assertEquals("battery-active", charge.path("batteryKey").asText());
        assertEquals(SOURCE_TIME, Instant.parse(charge.path("chargedAt").asText()));
        assertJsonDecimal(new BigDecimal("1800.25"), charge.path("capacityCharged"));
        assertEquals(List.of(new BigDecimal("3.72"), new BigDecimal("3.71"), new BigDecimal("3.73")),
                decimalValues(charge.path("cellVoltages")));
        assertEquals(List.of(new BigDecimal("0.001"), new BigDecimal("0.002"), new BigDecimal("0.003")),
                decimalValues(charge.path("cellResistances")));
        assertTrue(find(backup.path("charges"), "key", "charge-bulk-000").path("cellResistances").isNull());
        JsonNode image = find(backup.path("modelImages"), "key", "image-normalized-bytes");
        assertEquals("model-shared", image.path("modelKey").asText());
        assertTrue(java.util.Arrays.equals(STORED_IMAGE,
                Base64.getDecoder().decode(image.path("imageBase64").asText())));

        JsonNode comment = find(backup.path("comments"), "key", "comment-source");
        assertEquals("FLIGHT", comment.path("targetType").asText());
        assertEquals("flight-retired-battery", comment.path("targetKey").asText());
        assertEquals("backup-pilot", comment.path("authorUsername").asText());
        assertEquals("Synthetic Ω private comment", comment.path("text").asText());
        assertEquals(SOURCE_TIME, Instant.parse(comment.path("createdAt").asText()));
        JsonNode audit = find(backup.path("auditEntries"), "key", "audit-user-source");
        assertEquals("USER", audit.path("targetType").asText());
        assertEquals("user-admin", audit.path("targetKey").asText());
        assertEquals("backup-admin", audit.path("actorUsername").asText());
        assertEquals("SYNTHETIC_BACKUP_TEST", audit.path("action").asText());
        assertEquals("Synthetic source actor and history", audit.path("summary").asText());
        assertEquals(fixture.auditSourceTime(), Instant.parse(audit.path("createdAt").asText()));

        JsonNode admin = find(backup.path("users"), "key", "user-admin");
        assertEquals("backup-admin", admin.path("username").asText());
        String persistedHash = userRepository.findByUsername("backup-admin").orElseThrow().getPasswordHash();
        assertTrue(MessageDigest.isEqual(persistedHash.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                admin.path("passwordHash").asText().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertEquals("ADMIN", admin.path("role").asText());
        assertEquals("backup-pilot", find(backup.path("users"), "key", "user-pilot")
                .path("username").asText());
        assertEquals("PILOT", find(backup.path("users"), "key", "user-pilot").path("role").asText());
        assertEquals("VIEWER", find(backup.path("users"), "key", "user-viewer").path("role").asText());
        assertEquals(Set.of("key", "username", "passwordHash", "role"), fieldNames(admin));
        assertEquals(Set.of("key", "name", "description", "registration", "managerKeys"), fieldNames(pilot));
        assertEquals(Set.of("key", "name", "buildDate", "type", "status", "pilotKeys", "batteryCompatibility"),
                fieldNames(model));
        assertEquals(Set.of("key", "pilotKey", "name", "cellCount", "capacity", "cRating",
                "weightGrams", "cycles", "purchaseDate", "status"), fieldNames(retired));
        assertEquals(Set.of("key", "targetType", "targetKey", "authorUsername", "text", "createdAt"),
                fieldNames(comment));
    }

    private void assertNoForbiddenProperties(JsonNode root) {
        if (root.isObject()) {
            root.fieldNames().forEachRemaining(name -> {
                assertFalse(Set.of("password", "token", "jwt", "secret", "version", "sequence", "id").contains(name),
                        "Unexpected forbidden backup property: " + name);
                assertNoForbiddenProperties(root.get(name));
            });
        } else if (root.isArray()) {
            root.forEach(this::assertNoForbiddenProperties);
        }
    }

    private void assertOpenApiContract() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode openApi = MAPPER.readTree(document);
        JsonNode operation = openApi.at("/paths/~1api~1data-transfers~1backup/get");
        assertFalse(operation.isMissingNode());
        assertEquals("#/components/schemas/BackupDocument",
                operation.at("/responses/200/content/application~1json/schema/$ref").asText());
        JsonNode responseHeaders = operation.at("/responses/200/headers");
        assertEquals("string", responseHeaders.at("/Content-Disposition/schema/type").asText());
        assertTrue(responseHeaders.at("/Content-Disposition/description").asText().contains("timestamped"));
        assertEquals("no-store", responseHeaders.at("/Cache-Control/example").asText());
        Set<String> responses = new HashSet<>();
        operation.path("responses").fieldNames().forEachRemaining(responses::add);
        Set<String> expectedStatuses = BACKUP_ROUTE_STATUS_TRIGGERS.values().stream()
                .map(String::valueOf).collect(java.util.stream.Collectors.toSet());
        assertEquals(expectedStatuses, responses,
                "The route's documented statuses must equal the independent test-owned trigger matrix.");
        JsonNode schema = openApi.at("/components/schemas/BackupDocument");
        Set<String> expectedProperties = new HashSet<>(BACKUP_COLLECTIONS);
        expectedProperties.add("formatVersion");
        assertEquals(expectedProperties, fieldNames(schema.path("properties")));
        assertEquals(expectedProperties, values(schema.path("required")));
        assertEquals("integer", schema.at("/properties/formatVersion/type").asText());
        assertFalse(schema.at("/properties/formatVersion").has("enum"));
        JsonNode userSchema = openApi.at("/components/schemas/UserRecord");
        assertEquals("string", userSchema.at("/properties/passwordHash/type").asText());
        assertTrue(userSchema.at("/properties/passwordHash/description").asText()
                .contains("Stored password hash"));
        JsonNode nullableCompatibility = openApi.at(
                "/components/schemas/ModelRecord/properties/batteryCompatibility/anyOf");
        assertEquals("#/components/schemas/BatteryCompatibilityResponse",
                nullableCompatibility.get(0).path("$ref").asText());
        assertEquals("null", nullableCompatibility.get(1).path("type").asText());
        JsonNode historicalRemoved = openApi.at(
                "/components/schemas/HistoricalTargetRecord/properties/removed");
        assertEquals("boolean", historicalRemoved.path("type").asText());
        assertEquals(1, historicalRemoved.path("enum").size());
        assertTrue(historicalRemoved.path("enum").get(0).isBoolean());
        assertTrue(historicalRemoved.path("enum").get(0).asBoolean());
    }

    private void assertOversizedBackupFailsExplicitly(String adminToken, AircraftModel model) throws Exception {
        byte[] oversizedStoredImage = new byte[48 * 1024 * 1024];
        java.util.Arrays.fill(oversizedStoredImage, (byte) 0x5a);
        ModelImage image = modelImageRepository.findByModelId(model.getId()).orElseThrow();
        byte[] originalImage = image.getContent();
        image.setContent(oversizedStoredImage);
        modelImageRepository.saveAndFlush(image);
        try {
            MvcResult result = expectBackupStatus("serialized backup exceeds 64 MiB",
                    get("/api/data-transfers/backup").accept(MediaType.APPLICATION_JSON)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken));
            assertApiErrorResponse(result, 413);
        } finally {
            ModelImage restored = modelImageRepository.findByModelId(model.getId()).orElseThrow();
            restored.setContent(originalImage);
            modelImageRepository.saveAndFlush(restored);
        }
    }

    private void assertIncompleteSnapshotFailsExplicitly(String adminToken) throws Exception {
        UserAccount admin = userRepository.findByUsername("backup-admin").orElseThrow();
        String stableKey = admin.getTransferKey();
        jdbcTemplate.update("update users set transfer_key = null where id = ?", admin.getId());
        try {
            MvcResult result = expectBackupStatus("live snapshot record lacks stable identity",
                    get("/api/data-transfers/backup").accept(MediaType.APPLICATION_JSON)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken));
            assertApiErrorResponse(result, 500);
        } finally {
            jdbcTemplate.update("update users set transfer_key = ? where id = ?", stableKey, admin.getId());
        }
    }

    private MvcResult expectBackupStatus(String trigger, MockHttpServletRequestBuilder request) throws Exception {
        Integer expectedStatus = BACKUP_ROUTE_STATUS_TRIGGERS.get(trigger);
        assertNotNull(expectedStatus, "Unexpected test-owned backup route trigger: " + trigger);
        assertTrue(observedBackupRouteTriggers.add(trigger), "Duplicate backup route trigger: " + trigger);
        return mockMvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andReturn();
    }

    private void assertApiErrorResponse(MvcResult result, int expectedStatus) throws Exception {
        assertEquals(MediaType.APPLICATION_JSON_VALUE, result.getResponse().getContentType());
        JsonNode error = MAPPER.readTree(result.getResponse().getContentAsByteArray());
        assertEquals(Set.of("timestamp", "status", "error", "message", "fieldErrors"), fieldNames(error));
        assertTrue(error.path("timestamp").isTextual());
        assertTrue(error.path("status").isIntegralNumber());
        assertEquals(expectedStatus, error.path("status").asInt());
        assertTrue(error.path("error").isTextual());
        assertTrue(error.path("message").isTextual());
        assertTrue(error.path("fieldErrors").isObject());
        assertNotEquals(0, error.path("message").asText().length());
        for (String rootField : BACKUP_COLLECTIONS) {
            assertFalse(error.has(rootField), "Error response must not contain backup-root field " + rootField);
        }
        assertFalse(error.has("formatVersion"), "Error response must not contain a partial backup document.");
    }

    private String login(String username, String password) throws Exception {
        String request = MAPPER.writeValueAsString(java.util.Map.of("username", username, "password", password));
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("token").asText();
    }

    private JsonNode find(JsonNode records, String property, String value) {
        for (JsonNode record : records) {
            if (value.equals(record.path(property).asText())) {
                return record;
            }
        }
        throw new AssertionError("Expected synthetic backup record was not present.");
    }

    private Set<String> values(JsonNode records, String property) {
        Set<String> result = new HashSet<>();
        records.forEach(record -> result.add(record.path(property).asText()));
        return result;
    }

    private Set<String> values(JsonNode records) {
        Set<String> result = new HashSet<>();
        records.forEach(record -> result.add(record.asText()));
        return result;
    }

    private List<BigDecimal> decimalValues(JsonNode values) {
        List<BigDecimal> result = new ArrayList<>();
        values.forEach(value -> result.add(value.decimalValue()));
        return result;
    }

    private void assertJsonDecimal(BigDecimal expected, JsonNode actual) {
        assertTrue(actual.isNumber());
        assertEquals(0, expected.compareTo(actual.decimalValue()));
    }

    private Set<String> fieldNames(JsonNode object) {
        Set<String> result = new HashSet<>();
        object.fieldNames().forEachRemaining(result::add);
        return result;
    }

    private record Fixture(
            UserAccount admin,
            UserAccount pilotManager,
            UserAccount secondManager,
            UserAccount viewer,
            Pilot pilotA,
            Pilot pilotB,
            AircraftModel model,
            Battery batteryA,
            Battery retiredBattery,
            Airfield airfield,
            Flight historyFlight,
            Instant auditSourceTime,
            List<String> bulkUserKeys,
            List<String> flightKeys,
            List<String> chargeKeys,
            List<String> commentKeys,
            List<String> auditKeys) {
    }
}
