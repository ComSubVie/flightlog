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
import com.flightlog.backend.flight.FlightContext;
import com.flightlog.backend.flight.FlightPurpose;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.flight.WeatherCategory;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.maintenance.MaintenanceRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.model.BatteryCompatibilityRequest;
import com.flightlog.backend.model.ModelImage;
import com.flightlog.backend.model.ModelImageProcessor;
import com.flightlog.backend.model.ModelImageRepository;
import com.flightlog.backend.model.ModelMetadata;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotImage;
import com.flightlog.backend.pilot.PilotImageRepository;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.function.Predicate;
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
            "maintenanceEntries", "modelImages", "pilotImages", "comments", "auditEntries",
            "historicalTargets");
    private static final List<AcceptCase> ADMIN_ACCEPT_MATRIX = List.of(
            new AcceptCase("ADMIN Accept absent", null, 200),
            new AcceptCase("ADMIN Accept application/json", "application/json", 200),
            new AcceptCase("ADMIN Accept application/json;q=0.7", "application/json;q=0.7", 200),
            new AcceptCase("ADMIN Accept */*", "*/*", 200),
            new AcceptCase("ADMIN Accept application/*", "application/*", 200),
            new AcceptCase("ADMIN Accept specific positive quality beats wildcard exclusion",
                    "application/json;q=0.7, */*;q=0", 200),
            new AcceptCase("ADMIN Accept specific exclusion beats wildcard positive quality",
                    "application/json;q=0, */*;q=1", 406),
            new AcceptCase("ADMIN Accept text/plain", "text/plain", 406),
            new AcceptCase("ADMIN Accept unmatched profile",
                    "application/json;profile=\"https://example.test/other\"", 406),
            new AcceptCase("ADMIN Accept unmatched profile cannot override matching q=0",
                    "application/json;profile=\"https://example.test/other\";q=1, application/json;q=0", 406),
            new AcceptCase("ADMIN Accept q above one", "application/json;q=1.5", 406),
            new AcceptCase("ADMIN Accept nonnumeric q", "application/json;q=not-a-number", 406));
    private static final List<SecurityAcceptCase> SECURITY_ACCEPT_MATRIX = List.of(
            new SecurityAcceptCase("missing bearer with application/json", "missing bearer",
                    "application/json", 401),
            new SecurityAcceptCase("missing bearer with text/plain", "missing bearer", "text/plain", 401),
            new SecurityAcceptCase("missing bearer with other profile", "missing bearer",
                    "application/json;profile=\"https://example.test/other\"", 401),
            new SecurityAcceptCase("missing bearer with other profile and matching q=0", "missing bearer",
                    "application/json;profile=\"https://example.test/other\";q=1, application/json;q=0", 401),
            new SecurityAcceptCase("invalid bearer with application/json", "invalid bearer",
                    "application/json", 401),
            new SecurityAcceptCase("invalid bearer with text/plain", "invalid bearer", "text/plain", 401),
            new SecurityAcceptCase("invalid bearer with other profile", "invalid bearer",
                    "application/json;profile=\"https://example.test/other\"", 401),
            new SecurityAcceptCase("invalid bearer with other profile and matching q=0", "invalid bearer",
                    "application/json;profile=\"https://example.test/other\";q=1, application/json;q=0", 401),
            new SecurityAcceptCase("PILOT with application/json", "PILOT", "application/json", 403),
            new SecurityAcceptCase("PILOT with text/plain", "PILOT", "text/plain", 403),
            new SecurityAcceptCase("PILOT with other profile", "PILOT",
                    "application/json;profile=\"https://example.test/other\"", 403),
            new SecurityAcceptCase("PILOT with other profile and matching q=0", "PILOT",
                    "application/json;profile=\"https://example.test/other\";q=1, application/json;q=0", 403),
            new SecurityAcceptCase("VIEWER with application/json", "VIEWER", "application/json", 403),
            new SecurityAcceptCase("VIEWER with text/plain", "VIEWER", "text/plain", 403),
            new SecurityAcceptCase("VIEWER with other profile", "VIEWER",
                    "application/json;profile=\"https://example.test/other\"", 403),
            new SecurityAcceptCase("VIEWER with other profile and matching q=0", "VIEWER",
                    "application/json;profile=\"https://example.test/other\";q=1, application/json;q=0", 403));
    private static final Map<String, Integer> BACKUP_ROUTE_STATUS_TRIGGERS = buildBackupRouteStatusTriggers();
    private static final Map<String, BackupResponseExpectation> BACKUP_RESPONSE_EXPECTATIONS = Map.of(
            "200", new BackupResponseExpectation("Complete version-1 JSON backup",
                    MediaType.APPLICATION_JSON_VALUE, "#/components/schemas/BackupDocument", true),
            "401", new BackupResponseExpectation("Missing or invalid credentials",
                    MediaType.APPLICATION_JSON_VALUE, "#/components/schemas/ApiErrorResponse", true),
            "403", new BackupResponseExpectation("Insufficient authorization",
                    MediaType.APPLICATION_JSON_VALUE, "#/components/schemas/ApiErrorResponse", true),
            "406", new BackupResponseExpectation(
                    "An otherwise-valid ADMIN request does not accept application/json", null, null, false),
            "413", new BackupResponseExpectation("Complete backup exceeds 64 MiB",
                    MediaType.APPLICATION_JSON_VALUE, "#/components/schemas/ApiErrorResponse", true),
            "500", new BackupResponseExpectation("The complete snapshot could not be produced",
                    MediaType.APPLICATION_JSON_VALUE, "#/components/schemas/ApiErrorResponse", true));
    private final Set<String> observedBackupRouteTriggers = new HashSet<>();
    private final Map<String, MvcResult> observedBackupResponses = new java.util.HashMap<>();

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
    private PilotImageRepository pilotImageRepository;

    @Autowired
    private ModelImageProcessor imageProcessor;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private AuditEntryRepository auditRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void exportsCompleteSnapshotAndEnforcesLiteralAcceptMatrixAndSecurityPrecedence() throws Exception {
        UserAccount admin = userRepository.findByUsername("backup-admin").orElseThrow();
        admin.setTransferKey("user-admin");
        userRepository.saveAndFlush(admin);
        String adminToken = login("backup-admin", ADMIN_PASSWORD);
        assertEmptyOptionalCollections(adminToken);
        Fixture fixture = seedCompleteSyntheticInventory();
        String pilotToken = login("backup-pilot", PILOT_PASSWORD);
        String viewerToken = login("backup-viewer", VIEWER_PASSWORD);

        for (SecurityAcceptCase acceptCase : SECURITY_ACCEPT_MATRIX) {
            MockHttpServletRequestBuilder request = get("/api/data-transfers/backup")
                    .header(HttpHeaders.ACCEPT, acceptCase.acceptHeader());
            switch (acceptCase.actor()) {
                case "invalid bearer" -> request.header(HttpHeaders.AUTHORIZATION, "Bearer invalid.synthetic.token");
                case "PILOT" -> request.header(HttpHeaders.AUTHORIZATION, "Bearer " + pilotToken);
                case "VIEWER" -> request.header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken);
                default -> assertEquals("missing bearer", acceptCase.actor());
            }
            MvcResult result = expectBackupStatus(acceptCase.trigger(), request);
            assertApiErrorResponse(result, acceptCase.expectedStatus());
        }

        MvcResult accepted = null;
        for (AcceptCase acceptCase : ADMIN_ACCEPT_MATRIX) {
            MockHttpServletRequestBuilder request = get("/api/data-transfers/backup")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken);
            if (acceptCase.acceptHeader() != null) {
                request.header(HttpHeaders.ACCEPT, acceptCase.acceptHeader());
            }
            MvcResult result = expectBackupStatus(acceptCase.trigger(), request);
            if (acceptCase.expectedStatus() == 406) {
                assertBodylessNotAcceptable(result);
            } else {
                assertEquals(MediaType.APPLICATION_JSON_VALUE, result.getResponse().getContentType(),
                        "Every accepted literal Accept case must receive the parameter-free JSON representation.");
            }
            if ("application/json".equals(acceptCase.acceptHeader())) {
                accepted = result;
            }
        }
        assertNotNull(accepted);
        assertTrue(accepted.getResponse().getHeader(HttpHeaders.CACHE_CONTROL).contains("no-store"));
        String disposition = accepted.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION);
        assertNotNull(disposition);
        assertTrue(disposition.matches("attachment; filename=\"flightlog-backup-\\d{8}T\\d{6}Z\\.json\""));
        JsonNode backup = MAPPER.readTree(accepted.getResponse().getContentAsByteArray());
        assertCompleteInventory(backup, fixture);
        assertNoForbiddenProperties(backup);
        assertFalse(accepted.getResponse().getContentAsString().contains(ADMIN_PASSWORD));
        assertFalse(accepted.getResponse().getContentAsString().contains(PILOT_PASSWORD));

        assertOtherEndpointAcceptBehavior(adminToken);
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
        model.setMetadata(new ModelMetadata.Values(1500, 900, new BigDecimal("1234.5678"),
                "Synthetic maker", "https://example.test/models/synthetic", "Synthetic notes\nSecond line"));
        model = modelRepository.saveAndFlush(model);

        AircraftModel emptyModel = new AircraftModel(pilotA, "Synthetic metadata-free model", null,
                ModelStatus.BUILDING, ModelType.OTHER);
        emptyModel.setTransferKey("model-empty");
        modelRepository.saveAndFlush(emptyModel);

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
        historyFlight.setFlightDetails(SOURCE_TIME, 615, 5, "Synthetic retained history",
                BatteryConnectionMode.SERIES);
        historyFlight.setFlightContext(new FlightContext.Values(FlightPurpose.COMPETITION, "Light crosswind",
                new BigDecimal("12.50"), new BigDecimal("15.25"), new BigDecimal("22.75"), 180,
                new BigDecimal("1013.20"), new BigDecimal("55.50"), 124, WeatherCategory.CLOUDY,
                new BigDecimal("123.4500"),
                new BigDecimal("12.50"), 45));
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
        PilotImage pilotImage = new PilotImage(pilotA, normalizedPilotImageBytes());
        pilotImage.setTransferKey("pilot-image-normalized-bytes");
        pilotImageRepository.saveAndFlush(pilotImage);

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
        sourceAudit = auditRepository.findById(sourceAudit.getId()).orElseThrow();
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
        assertTrue(backup.isObject(), "The populated backup root must be a JSON object.");
        assertJsonType(backup, "formatVersion", JsonNode::isIntegralNumber);
        assertEquals(1, backup.get("formatVersion").intValue());
        Set<String> expectedRootFields = new HashSet<>(BACKUP_COLLECTIONS);
        expectedRootFields.add("formatVersion");
        assertEquals(expectedRootFields, fieldNames(backup));
        for (String collection : BACKUP_COLLECTIONS) {
            JsonNode records = backup.get(collection);
            assertTrue(records != null && records.isArray(), collection + " must be a JSON array.");
            records.forEach(record -> {
                assertTrue(record.isObject(), collection + " members must be JSON objects.");
                assertRecordTypes(collection, record);
            });
        }
        assertEquals(userRepository.count(), backup.path("users").size());
        assertEquals(pilotRepository.count(), backup.path("pilots").size());
        assertEquals(modelRepository.count(), backup.path("models").size());
        assertEquals(batteryRepository.count(), backup.path("batteries").size());
        assertEquals(airfieldRepository.count(), backup.path("airfields").size());
        assertEquals(flightRepository.count(), backup.path("flights").size());
        assertEquals(chargeRepository.count(), backup.path("charges").size());
        assertEquals(maintenanceRepository.count(), backup.path("maintenanceEntries").size());
        assertEquals(modelImageRepository.count(), backup.path("modelImages").size());
        assertEquals(pilotImageRepository.count(), backup.path("pilotImages").size());
        assertEquals(commentRepository.count(), backup.path("comments").size());
        assertEquals(auditRepository.count(), backup.path("auditEntries").size());
        assertEquals(0, backup.get("historicalTargets").size());

        Set<String> expectedUsers = new HashSet<>(fixture.bulkUserKeys());
        expectedUsers.addAll(Set.of("user-admin", "user-pilot", "user-second-pilot", "user-viewer"));
        assertEquals(expectedUsers, values(backup.path("users"), "key"));
        assertEquals(new HashSet<>(fixture.flightKeys()), values(backup.path("flights"), "key"));
        assertEquals(new HashSet<>(fixture.chargeKeys()), values(backup.path("charges"), "key"));
        assertEquals(new HashSet<>(fixture.commentKeys()), values(backup.path("comments"), "key"));
        assertEquals(new HashSet<>(fixture.auditKeys()), values(backup.path("auditEntries"), "key"));
        assertEquals(Set.of("pilot-primary", "pilot-history"), values(backup.path("pilots"), "key"));
        assertEquals(Set.of("model-shared", "model-empty"), values(backup.path("models"), "key"));
        assertEquals(Set.of("battery-active", "battery-retired"), values(backup.path("batteries"), "key"));
        assertEquals(Set.of("airfield-north"), values(backup.path("airfields"), "key"));
        assertEquals(Set.of("maintenance-inspection"), values(backup.path("maintenanceEntries"), "key"));
        assertEquals(Set.of("image-normalized-bytes"), values(backup.path("modelImages"), "key"));
        assertEquals(Set.of("pilot-image-normalized-bytes"), values(backup.path("pilotImages"), "key"));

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
        assertEquals(1500, model.path("wingspanMm").asInt());
        assertEquals(900, model.path("lengthMm").asInt());
        assertEquals(new BigDecimal("1234.5678"), model.path("weightGrams").decimalValue());
        assertEquals(4, model.path("weightGrams").decimalValue().scale());
        assertEquals("Synthetic maker", model.path("manufacturer").asText());
        assertEquals("https://example.test/models/synthetic", model.path("sourceUrl").asText());
        assertEquals("Synthetic notes\nSecond line", model.path("notes").asText());
        JsonNode emptyModel = find(backup.path("models"), "key", "model-empty");
        for (String field : List.of("wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl",
                "notes")) {
            assertTrue(emptyModel.has(field), "Exported model must include " + field);
            assertTrue(emptyModel.get(field).isNull(), "Unset model metadata must be explicit null: " + field);
        }

        JsonNode retired = find(backup.path("batteries"), "key", "battery-retired");
        assertEquals(Set.of("pilot-history"), values(retired.path("pilotKeys")));
        assertFalse(retired.has("pilotKey"));
        assertEquals("Synthetic retired pack", retired.path("name").asText());
        assertEquals(4, retired.path("cellCount").asInt());
        assertJsonDecimal(new BigDecimal("3000.00"), retired.path("capacity"));
        assertJsonDecimal(new BigDecimal("50.00"), retired.path("cRating"));
        assertEquals("RETIRED", retired.path("status").asText());
        assertEquals(42, retired.path("cycles").asInt());
        assertJsonDecimal(new BigDecimal("234.56"), retired.path("weightGrams"));
        assertEquals("2022-06-07", retired.path("purchaseDate").asText());
        JsonNode active = find(backup.path("batteries"), "key", "battery-active");
        assertEquals(Set.of("pilot-primary"), values(active.path("pilotKeys")));
        assertFalse(active.has("pilotKey"));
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
        assertTrue(historicFlight.path("takeoffLandingCount").isIntegralNumber());
        assertEquals(5, historicFlight.path("takeoffLandingCount").intValue());
        assertEquals("COMPETITION", historicFlight.path("purpose").asText());
        assertEquals("Light crosswind", historicFlight.path("weather").asText());
        assertJsonDecimal(new BigDecimal("12.50"), historicFlight.path("temperatureCelsius"));
        assertJsonDecimal(new BigDecimal("15.25"), historicFlight.path("windSpeedKmh"));
        assertJsonDecimal(new BigDecimal("22.75"), historicFlight.path("windGustKmh"));
        assertEquals(180, historicFlight.path("windDirectionDegrees").intValue());
        assertJsonDecimal(new BigDecimal("1013.20"), historicFlight.path("airPressureHpa"));
        assertJsonDecimal(new BigDecimal("55.50"), historicFlight.path("humidityPercent"));
        assertEquals(124, historicFlight.path("sunDurationSeconds").intValue());
        assertEquals("CLOUDY", historicFlight.path("weatherCategory").asText());
        assertJsonDecimal(new BigDecimal("123.4500"), historicFlight.path("energyUsedWh"));
        assertJsonDecimal(new BigDecimal("12.50"), historicFlight.path("fuelUsedMl"));
        assertEquals(45, historicFlight.path("motorRunTimeSeconds").intValue());
        JsonNode pagedFlight = find(backup.path("flights"), "key", "flight-bulk-000");
        assertEquals("pilot-primary", pagedFlight.path("pilotKey").asText());
        assertEquals("airfield-north", pagedFlight.path("airfieldKey").asText());
        assertEquals("model-shared", pagedFlight.path("modelKey").asText());
        assertEquals(Set.of("battery-active"), values(pagedFlight.path("batteryKeys")));
        JsonNode flightWithoutContext = find(backup.path("flights"), "key", "flight-bulk-001");
        assertTrue(flightWithoutContext.path("batteryConnectionMode").isNull());
        for (String field : List.of("purpose", "weather", "temperatureCelsius", "windSpeedKmh", "windGustKmh",
                "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds",
                "weatherCategory", "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds")) {
            assertTrue(flightWithoutContext.has(field), "Unset flight context must be present: " + field);
            assertTrue(flightWithoutContext.path(field).isNull(), "Unset flight context must be explicit null: "
                    + field);
        }
        JsonNode maintenance = find(backup.path("maintenanceEntries"), "key", "maintenance-inspection");
        assertEquals("model-shared", maintenance.path("modelKey").asText());
        assertEquals("2025-01-02", maintenance.path("date").asText());
        assertTrue(maintenance.get("testEntry").booleanValue());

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
        JsonNode pilotImage = find(backup.path("pilotImages"), "key", "pilot-image-normalized-bytes");
        assertEquals("pilot-primary", pilotImage.path("pilotKey").asText());
        assertTrue(pilotImage.path("pilotKey").isTextual());
        assertTrue(java.util.Arrays.equals(normalizedPilotImageBytes(),
                Base64.getDecoder().decode(pilotImage.path("imageBase64").asText())));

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
        assertEquals(Set.of("key", "username", "name", "email", "passwordHash", "role"), fieldNames(admin));
        assertEquals(Set.of("key", "name", "description", "registration", "managerKeys"), fieldNames(pilot));
        assertEquals(Set.of("key", "name", "buildDate", "type", "status", "pilotKeys", "batteryCompatibility",
                "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes"),
                fieldNames(model));
        assertEquals(Set.of("key", "pilotKeys", "name", "cellCount", "capacity", "cRating",
                "chargeCRating", "maxDischargeCRating", "manufacturer", "batteryType",
                "weightGrams", "cycles", "purchaseDate", "status"), fieldNames(retired));
        assertEquals(Set.of("key", "targetType", "targetKey", "authorUsername", "text", "createdAt"),
                fieldNames(comment));
    }

    private byte[] normalizedPilotImageBytes() {
        return imageProcessor.normalize(Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/fXcAAAAASUVORK5CYII="));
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

    @Test
    void backupOpenApiRequiresAllExportedAirfieldMetadata() throws Exception {
        JsonNode openApi = MAPPER.readTree(mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertBackupAirfieldMetadataSchema(openApi);
    }

    private void assertBackupAirfieldMetadataSchema(JsonNode openApi) {
        JsonNode airfieldRecord = openApi.at("/components/schemas/AirfieldRecord");
        Set<String> airfieldProperties = Set.of(
                "key", "name", "latitude", "longitude", "elevationMeters", "types", "websiteUrl", "madbId",
                "ownerPilotKey", "visibility", "sharedPilotKeys", "aeroclub");
        assertEquals(airfieldProperties, fieldNames(airfieldRecord.path("properties")));
        assertEquals(airfieldProperties, values(airfieldRecord.path("required")));
        assertEquals("array", airfieldRecord.at("/properties/sharedPilotKeys/type").asText());
        assertFalse(airfieldRecord.at("/properties/sharedPilotKeys").has("nullable"));
        for (String field : List.of("websiteUrl", "madbId")) {
            assertEquals(Set.of("string", "null"), values(airfieldRecord.at("/properties/" + field + "/type")),
                    "The exported " + field + " scalar must remain nullable.");
        }
        assertEquals(Set.of("number", "null"), values(airfieldRecord.at("/properties/elevationMeters/type")));
        assertEquals(Set.of("string", "null"),
                values(airfieldRecord.at("/properties/ownerPilotKey/type")));
        assertEquals(Set.of("PRIVATE", "PUBLIC"),
                values(airfieldRecord.at("/properties/visibility/enum")));
        JsonNode exportedTypes = airfieldRecord.at("/properties/types");
        assertEquals("array", exportedTypes.path("type").asText());
        assertFalse(exportedTypes.has("nullable"));
        assertEquals("string", exportedTypes.at("/items/type").asText());
        JsonNode madbId = airfieldRecord.at("/properties/madbId");
        assertTrue(madbId.path("pattern").isTextual());
        assertEquals(200, madbId.path("maxLength").asInt());
        assertFalse(madbId.has("format"), "MA-DB references are not all URLs.");
        Pattern madbPattern = Pattern.compile(madbId.path("pattern").asText());
        for (String accepted : List.of("4238", "AT4238", "DE4238", "https://ma-db.com/airfield/4238")) {
            assertTrue(madbPattern.matcher(accepted).matches(),
                    "The export response pattern must represent each trimmed nonblank form.");
        }
        for (String padded : List.of(" 4238 ", "\tAT4238", "https://ma-db.com/airfield/4238 ")) {
            assertFalse(madbPattern.matcher(padded).matches(),
                    "The export response pattern must reject padded values: " + padded);
        }
        for (String rejected : List.of("", ".", "..", "arbitrary text",
                "https://ma-db.com/airfield/not-decimal")) {
            assertFalse(madbPattern.matcher(rejected).matches(),
                    "The export response pattern must reject " + rejected);
        }
    }

    private void assertBackupModelMetadataSchema(JsonNode openApi) {
        JsonNode modelRecord = openApi.at("/components/schemas/ModelRecord");
        Set<String> modelProperties = Set.of(
                "key", "name", "buildDate", "type", "status", "pilotKeys", "batteryCompatibility",
                "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes");
        assertEquals(modelProperties, fieldNames(modelRecord.path("properties")));
        assertEquals(modelProperties, values(modelRecord.path("required")));
        for (String field : List.of("wingspanMm", "lengthMm")) {
            JsonNode property = modelRecord.at("/properties/" + field);
            assertEquals(Set.of("integer", "null"), values(property.path("type")), field);
            assertEquals("int32", property.path("format").asText(), field);
            assertEquals(1, property.path("minimum").asInt(), field);
            assertEquals(2147483647L, property.path("maximum").asLong(), field);
            String expectedDescription = "wingspanMm".equals(field)
                    ? "Wingspan in whole millimetres, from 1 through 2147483647, or null when not recorded."
                    : "Length in whole millimetres, from 1 through 2147483647, or null when not recorded.";
            assertEquals(expectedDescription, property.path("description").asText(), field);
        }
        JsonNode weight = modelRecord.at("/properties/weightGrams");
        assertEquals(2, weight.path("anyOf").size());
        assertEquals("number", weight.at("/anyOf/0/type").asText());
        assertTrue(weight.at("/anyOf/0/not").has("maximum"));
        assertEquals(0, weight.at("/anyOf/0/not/maximum").asInt());
        assertEquals("null", weight.at("/anyOf/1/type").asText());
        assertEquals(0, weight.path("minimum").asInt());
        assertEquals("Empty weight in grams, greater than zero, or null when not recorded; it excludes the "
                + "battery and uses an empty fuel tank for IC engines.", weight.path("description").asText());
        assertNullableModelTextSchema(modelRecord, "manufacturer", 120, null,
                "Trimmed manufacturer or 3D-print designer, or null when not recorded.");
        assertNullableModelTextSchema(modelRecord, "sourceUrl", 2048, "uri",
                "Trimmed source product page URL, or null when not recorded.");
        assertNullableModelTextSchema(modelRecord, "notes", 2000, null,
                "Trimmed free-text notes, or null when not recorded.");
    }

    private void assertNullableModelTextSchema(JsonNode modelRecord, String field, int maxLength, String format,
            String description) {
        JsonNode property = modelRecord.at("/properties/" + field);
        assertEquals(Set.of("string", "null"), values(property.path("type")), field);
        assertEquals(maxLength, property.path("maxLength").asInt(), field);
        assertEquals(description, property.path("description").asText(), field);
        if (format == null) {
            assertFalse(property.has("format"), field + " must not declare a format.");
        } else {
            assertEquals(format, property.path("format").asText(), field);
        }
    }

    private void assertOpenApiContract() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode openApi = MAPPER.readTree(document);
        JsonNode operation = openApi.at("/paths/~1api~1data-transfers~1backup/get");
        assertFalse(operation.isMissingNode());
        assertTrue(operation.path("description").asText()
                .contains("otherwise-valid authorized ADMIN request"));
        JsonNode acceptParameter = null;
        JsonNode parameters = operation.path("parameters");
        assertTrue(parameters.isArray());
        for (JsonNode parameter : parameters) {
            if ("Accept".equals(parameter.path("name").asText())) {
                acceptParameter = parameter;
                break;
            }
        }
        assertNotNull(acceptParameter, "The explicit Accept input must appear in the generated API contract.");
        assertEquals("header", acceptParameter.path("in").asText());
        assertTrue(acceptParameter.has("required"));
        assertTrue(acceptParameter.get("required").isBoolean());
        assertFalse(acceptParameter.get("required").booleanValue());
        assertEquals("string", acceptParameter.at("/schema/type").asText());
        assertEquals("#/components/schemas/BackupDocument",
                operation.at("/responses/200/content/application~1json/schema/$ref").asText());
        JsonNode responseHeaders = operation.at("/responses/200/headers");
        assertEquals("string", responseHeaders.at("/Content-Disposition/schema/type").asText());
        assertTrue(responseHeaders.at("/Content-Disposition/description").asText().contains("timestamped"));
        assertEquals("no-store", responseHeaders.at("/Cache-Control/example").asText());
        JsonNode documentedResponses = operation.path("responses");
        Set<String> responses = new HashSet<>();
        documentedResponses.fieldNames().forEachRemaining(responses::add);
        Set<String> expectedStatuses = BACKUP_RESPONSE_EXPECTATIONS.keySet();
        Set<String> triggerStatuses = BACKUP_ROUTE_STATUS_TRIGGERS.values().stream()
                .map(String::valueOf).collect(java.util.stream.Collectors.toSet());
        assertEquals(triggerStatuses, expectedStatuses,
                "Each test-owned status trigger must have one semantic response expectation.");
        assertEquals(expectedStatuses, responses,
                "The route's documented statuses must equal the independent test-owned trigger matrix.");
        for (Map.Entry<String, BackupResponseExpectation> entry : BACKUP_RESPONSE_EXPECTATIONS.entrySet()) {
            JsonNode response = documentedResponses.path(entry.getKey());
            BackupResponseExpectation expected = entry.getValue();
            assertEquals(expected.description(), response.path("description").asText(),
                    "Response description for " + entry.getKey());
            if (expected.hasBody()) {
                assertEquals(Set.of(expected.mediaType()), fieldNames(response.path("content")),
                        "Response media types for " + entry.getKey());
                assertEquals(expected.schemaReference(),
                        response.at("/content/application~1json/schema/$ref").asText(),
                        "Response schema for " + entry.getKey());
            } else {
                assertTrue(response.path("content").isMissingNode() || response.path("content").isEmpty(),
                        "A bodyless response must not advertise content for " + entry.getKey());
            }
        }
        JsonNode schema = openApi.at("/components/schemas/BackupDocument");
        Set<String> expectedProperties = new HashSet<>(BACKUP_COLLECTIONS);
        expectedProperties.add("formatVersion");
        assertEquals(expectedProperties.size() + 1, fieldNames(schema.path("properties")).size());
        Set<String> withPrecondition = new HashSet<>(expectedProperties);
        withPrecondition.add("airfieldMergePrecondition");
        assertEquals(withPrecondition, fieldNames(schema.path("properties")));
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
        assertBackupModelMetadataSchema(openApi);
        JsonNode historicalRemoved = openApi.at(
                "/components/schemas/HistoricalTargetRecord/properties/removed");
        assertEquals("boolean", historicalRemoved.path("type").asText());
        assertEquals(1, historicalRemoved.path("enum").size());
        assertTrue(historicalRemoved.path("enum").get(0).isBoolean());
        assertTrue(historicalRemoved.path("enum").get(0).asBoolean());
        assertBackupAirfieldMetadataSchema(openApi);
    }

    private void assertOversizedBackupFailsExplicitly(String adminToken, AircraftModel model) throws Exception {
        byte[] oversizedStoredImage = new byte[48 * 1024 * 1024];
        java.util.Arrays.fill(oversizedStoredImage, (byte) 0x5a);
        ModelImage image = modelImageRepository.findByModelId(model.getId()).orElseThrow();
        byte[] originalImage = image.getContent();
        image.setContent(oversizedStoredImage);
        modelImageRepository.saveAndFlush(image);
        try {
            MvcResult result = expectBackupStatus(
                    "serialized backup exceeds 64 MiB with application/json",
                    get("/api/data-transfers/backup").accept(MediaType.APPLICATION_JSON)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken));
            assertApiErrorResponse(result, 413);
            MvcResult unacceptable = expectBackupStatus("serialized backup exceeds 64 MiB with text/plain",
                    get("/api/data-transfers/backup").accept(MediaType.TEXT_PLAIN)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken));
            assertApiErrorResponse(unacceptable, 413);
        } finally {
            ModelImage restored = modelImageRepository.findByModelId(model.getId()).orElseThrow();
            restored.setContent(originalImage);
            modelImageRepository.saveAndFlush(restored);
        }
    }

    private void assertOtherEndpointAcceptBehavior(String adminToken) throws Exception {
        MvcResult authenticated = mockMvc.perform(get("/api/pilots").accept(MediaType.TEXT_PLAIN)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andReturn();
        assertEquals(406, authenticated.getResponse().getStatus(),
                "The backup-specific Accept exception must not change other endpoint negotiation.");

        MvcResult unauthenticated = mockMvc.perform(get("/api/pilots").accept(MediaType.TEXT_PLAIN))
                .andReturn();
        assertApiErrorResponse(unauthenticated, 401);
    }

    private void assertIncompleteSnapshotFailsExplicitly(String adminToken) throws Exception {
        UserAccount admin = userRepository.findByUsername("backup-admin").orElseThrow();
        String stableKey = admin.getTransferKey();
        jdbcTemplate.update("update users set transfer_key = null where id = ?", admin.getId());
        try {
            MvcResult result = expectBackupStatus("live snapshot record lacks stable identity with application/json",
                    get("/api/data-transfers/backup").accept(MediaType.APPLICATION_JSON)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken));
            assertApiErrorResponse(result, 500);
            MvcResult unacceptable = expectBackupStatus(
                    "live snapshot record lacks stable identity with text/plain",
                    get("/api/data-transfers/backup").accept(MediaType.TEXT_PLAIN)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken));
            assertApiErrorResponse(unacceptable, 500);
        } finally {
            jdbcTemplate.update("update users set transfer_key = ? where id = ?", stableKey, admin.getId());
        }
    }

    private static Map<String, Integer> buildBackupRouteStatusTriggers() {
        Map<String, Integer> triggers = new HashMap<>();
        for (AcceptCase acceptCase : ADMIN_ACCEPT_MATRIX) {
            triggers.put(acceptCase.trigger(), acceptCase.expectedStatus());
        }
        for (SecurityAcceptCase acceptCase : SECURITY_ACCEPT_MATRIX) {
            triggers.put(acceptCase.trigger(), acceptCase.expectedStatus());
        }
        triggers.put("serialized backup exceeds 64 MiB with application/json", 413);
        triggers.put("serialized backup exceeds 64 MiB with text/plain", 413);
        triggers.put("live snapshot record lacks stable identity with application/json", 500);
        triggers.put("live snapshot record lacks stable identity with text/plain", 500);
        return Map.copyOf(triggers);
    }

    private MvcResult expectBackupStatus(String trigger, MockHttpServletRequestBuilder request) throws Exception {
        Integer expectedStatus = BACKUP_ROUTE_STATUS_TRIGGERS.get(trigger);
        assertNotNull(expectedStatus, "Unexpected test-owned backup route trigger: " + trigger);
        assertTrue(observedBackupRouteTriggers.add(trigger), "Duplicate backup route trigger: " + trigger);
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andReturn();
        observedBackupResponses.put(trigger, result);
        return result;
    }

    private void assertApiErrorResponse(MvcResult result, int expectedStatus) throws Exception {
        assertTrue(MediaType.APPLICATION_JSON.isCompatibleWith(
                        MediaType.parseMediaType(result.getResponse().getContentType())),
                "API errors must use application/json.");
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

    private void assertBodylessNotAcceptable(MvcResult result) throws Exception {
        assertEquals(0, result.getResponse().getContentAsByteArray().length,
                "406 must be bodyless when the client accepts no response representation.");
        assertEquals(null, result.getResponse().getContentType());
        assertNoPartialBackup(result);
    }

    private void assertNoPartialBackup(MvcResult result) throws Exception {
        byte[] body = result.getResponse().getContentAsByteArray();
        if (body.length == 0) {
            return;
        }
        JsonNode response = MAPPER.readTree(body);
        for (String rootField : BACKUP_COLLECTIONS) {
            assertFalse(response.has(rootField), "Error response must not contain backup-root field " + rootField);
        }
        assertFalse(response.has("formatVersion"), "Error response must not contain a partial backup document.");
    }

    private MvcResult observedResponse(String trigger) {
        MvcResult result = observedBackupResponses.get(trigger);
        assertNotNull(result, "No response was retained for route trigger " + trigger);
        return result;
    }

    private void assertRecordTypes(String collection, JsonNode record) {
        switch (collection) {
            case "users" -> {
                assertExactFields(record, Set.of("key", "username", "name", "email", "passwordHash", "role"));
                assertTextFields(record, "key", "username", "name", "passwordHash", "role");
                assertTextOrNull(record, "email");
            }
            case "pilots" -> {
                assertExactFields(record, Set.of("key", "name", "description", "registration", "managerKeys"));
                assertTextFields(record, "key", "name");
                assertTextOrNull(record, "description");
                assertTextOrNull(record, "registration");
                assertStringArray(record, "managerKeys");
            }
            case "models" -> {
                assertExactFields(record, Set.of(
                        "key", "name", "buildDate", "type", "status", "pilotKeys", "batteryCompatibility",
                        "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes"));
                assertTextFields(record, "key", "name", "type", "status");
                assertTextOrNull(record, "buildDate");
                assertStringArray(record, "pilotKeys");
                assertIntegerOrNull(record, "wingspanMm");
                assertIntegerOrNull(record, "lengthMm");
                assertNumberOrNull(record, "weightGrams");
                assertTextOrNull(record, "manufacturer");
                assertTextOrNull(record, "sourceUrl");
                assertTextOrNull(record, "notes");
                JsonNode guide = record.get("batteryCompatibility");
                assertTrue(guide != null && (guide.isObject() || guide.isNull()),
                        "batteryCompatibility must be an object or null.");
                if (guide.isObject()) {
                    Set<String> guideFields = Set.of(
                            "minCells", "maxCells", "minCapacity", "maxCapacity", "minWeightGrams",
                            "maxWeightGrams");
                    assertExactFields(guide, guideFields);
                    for (String field : guideFields) {
                        assertNumberOrNull(guide, field);
                    }
                    assertIntegerOrNull(guide, "minCells");
                    assertIntegerOrNull(guide, "maxCells");
                }
            }
            case "batteries" -> {
                assertExactFields(record, Set.of(
                        "key", "pilotKeys", "name", "cellCount", "capacity", "cRating", "weightGrams",
                        "chargeCRating", "maxDischargeCRating", "manufacturer", "batteryType",
                        "cycles", "purchaseDate", "status"));
                assertTextFields(record, "key", "name", "status");
                assertStringArray(record, "pilotKeys");
                List<String> pilotKeys = new java.util.ArrayList<>();
                record.path("pilotKeys").forEach(value -> pilotKeys.add(value.asText()));
                assertFalse(pilotKeys.isEmpty(), "Exported battery pilotKeys must be nonempty");
                assertEquals(pilotKeys.stream().sorted().toList(), pilotKeys,
                        "Exported battery pilotKeys must be sorted");
                assertInteger(record, "cellCount");
                assertNumber(record, "capacity");
                assertNumberOrNull(record, "cRating");
                assertNumberOrNull(record, "chargeCRating");
                assertNumberOrNull(record, "maxDischargeCRating");
                assertTextOrNull(record, "manufacturer");
                assertTextOrNull(record, "batteryType");
                assertNumberOrNull(record, "weightGrams");
                assertIntegerOrNull(record, "cycles");
                assertTextOrNull(record, "purchaseDate");
            }
            case "airfields" -> {
                assertExactFields(record, Set.of(
                        "key", "name", "latitude", "longitude", "elevationMeters", "types", "websiteUrl", "madbId",
                        "ownerPilotKey", "visibility", "sharedPilotKeys", "aeroclub"));
                assertTextFields(record, "key", "name");
                assertNumber(record, "latitude");
                assertNumber(record, "longitude");
                assertNumberOrNull(record, "elevationMeters");
                assertStringArray(record, "types");
                assertTextOrNull(record, "websiteUrl");
                assertTextOrNull(record, "madbId");
                assertTextOrNull(record, "ownerPilotKey");
                assertTrue(Set.of("PRIVATE", "PUBLIC").contains(record.path("visibility").asText()));
                assertStringArray(record, "sharedPilotKeys");
                assertTrue(record.path("aeroclub").isNull() || record.path("aeroclub").isObject());
            }
            case "flights" -> {
                assertExactFields(record, Set.of(
                        "key", "pilotKey", "airfieldKey", "modelKey", "batteryKeys", "takeoffAt",
                        "durationSeconds", "takeoffLandingCount", "event", "batteryConnectionMode", "purpose",
                        "weather", "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees",
                        "airPressureHpa", "humidityPercent", "sunDurationSeconds", "weatherCategory",
                        "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds"));
                assertTextFields(record, "key", "pilotKey", "airfieldKey", "modelKey", "takeoffAt");
                assertStringArray(record, "batteryKeys");
                assertInteger(record, "durationSeconds");
                assertInteger(record, "takeoffLandingCount");
                assertTrue(record.path("takeoffLandingCount").intValue() > 0);
                assertTextOrNull(record, "event");
                assertTextOrNull(record, "batteryConnectionMode");
                assertTextOrNull(record, "purpose");
                assertTextOrNull(record, "weather");
                assertNumberOrNull(record, "temperatureCelsius");
                assertNumberOrNull(record, "windSpeedKmh");
                assertNumberOrNull(record, "windGustKmh");
                assertIntegerOrNull(record, "windDirectionDegrees");
                assertNumberOrNull(record, "airPressureHpa");
                assertNumberOrNull(record, "humidityPercent");
                assertIntegerOrNull(record, "sunDurationSeconds");
                assertTextOrNull(record, "weatherCategory");
                assertNumberOrNull(record, "energyUsedWh");
                assertNumberOrNull(record, "fuelUsedMl");
                assertIntegerOrNull(record, "motorRunTimeSeconds");
            }
            case "charges" -> {
                assertExactFields(record, Set.of(
                        "key", "batteryKey", "chargedAt", "capacityCharged", "cellVoltages", "cellResistances"));
                assertTextFields(record, "key", "batteryKey", "chargedAt");
                assertNumber(record, "capacityCharged");
                assertNumberArray(record, "cellVoltages");
                assertNumberArrayOrNull(record, "cellResistances");
            }
            case "maintenanceEntries" -> {
                assertExactFields(record, Set.of("key", "modelKey", "date", "testEntry"));
                assertTextFields(record, "key", "modelKey", "date");
                assertJsonType(record, "testEntry", JsonNode::isBoolean);
            }
            case "modelImages" -> {
                assertExactFields(record, Set.of("key", "modelKey", "imageBase64"));
                assertTextFields(record, "key", "modelKey", "imageBase64");
            }
            case "pilotImages" -> {
                assertExactFields(record, Set.of("key", "pilotKey", "imageBase64"));
                assertTextFields(record, "key", "pilotKey", "imageBase64");
            }
            case "comments" -> {
                assertExactFields(record, Set.of(
                        "key", "targetType", "targetKey", "authorUsername", "text", "createdAt"));
                assertTextFields(record, "key", "targetType", "targetKey", "authorUsername", "text", "createdAt");
            }
            case "auditEntries" -> {
                assertExactFields(record, Set.of(
                        "key", "targetType", "targetKey", "actorUsername", "action", "summary", "createdAt"));
                assertTextFields(record, "key", "targetType", "targetKey", "actorUsername", "action", "summary",
                        "createdAt");
            }
            case "historicalTargets" -> {
                assertExactFields(record, Set.of("type", "key", "removed"));
                assertTextFields(record, "type", "key");
                assertJsonType(record, "removed", JsonNode::isBoolean);
            }
            default -> throw new AssertionError("Unexpected backup collection " + collection);
        }
    }

    private void assertExactFields(JsonNode object, Set<String> expectedFields) {
        assertTrue(object.isObject(), "Expected an object before checking its fields.");
        assertEquals(expectedFields, fieldNames(object));
    }

    private void assertTextFields(JsonNode object, String... fields) {
        for (String field : fields) {
            assertJsonType(object, field, JsonNode::isTextual);
        }
    }

    private void assertTextOrNull(JsonNode object, String field) {
        assertJsonType(object, field, node -> node.isTextual() || node.isNull());
    }

    private void assertInteger(JsonNode object, String field) {
        assertJsonType(object, field, JsonNode::isIntegralNumber);
    }

    private void assertIntegerOrNull(JsonNode object, String field) {
        assertJsonType(object, field, node -> node.isIntegralNumber() || node.isNull());
    }

    private void assertNumber(JsonNode object, String field) {
        assertJsonType(object, field, JsonNode::isNumber);
    }

    private void assertNumberOrNull(JsonNode object, String field) {
        assertJsonType(object, field, node -> node.isNumber() || node.isNull());
    }

    private void assertStringArray(JsonNode object, String field) {
        assertArray(object, field, JsonNode::isTextual);
    }

    private void assertNumberArray(JsonNode object, String field) {
        assertArray(object, field, JsonNode::isNumber);
    }

    private void assertNumberArrayOrNull(JsonNode object, String field) {
        JsonNode values = requiredField(object, field);
        assertTrue(values.isNull() || values.isArray(),
                field + " must be an array or null.");
        if (values.isArray()) {
            values.forEach(value -> assertTrue(value.isNumber(), field + " members must be numbers."));
        }
    }

    private void assertArray(JsonNode object, String field, Predicate<JsonNode> memberType) {
        JsonNode values = requiredField(object, field);
        assertTrue(values.isArray(), field + " must be an array.");
        values.forEach(value -> assertTrue(memberType.test(value), field + " members have the wrong JSON type."));
    }

    private void assertJsonType(JsonNode object, String field, Predicate<JsonNode> expectedType) {
        JsonNode value = requiredField(object, field);
        assertTrue(expectedType.test(value), field + " has the wrong JSON type.");
    }

    private JsonNode requiredField(JsonNode object, String field) {
        assertTrue(object.isObject(), "Expected an object before reading " + field);
        assertTrue(object.has(field), "Required JSON field is missing: " + field);
        return object.get(field);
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

    private record BackupResponseExpectation(
            String description, String mediaType, String schemaReference, boolean hasBody) {
    }

    private record AcceptCase(String trigger, String acceptHeader, int expectedStatus) {
    }

    private record SecurityAcceptCase(String trigger, String actor, String acceptHeader, int expectedStatus) {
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
