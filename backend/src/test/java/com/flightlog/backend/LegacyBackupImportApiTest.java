package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.battery.ChargeRepository;
import com.flightlog.backend.comment.Comment;
import com.flightlog.backend.comment.CommentRepository;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.maintenance.MaintenanceRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=legacy-admin",
        "flightlog.bootstrap-admin.password=LegacyAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:legacy-import-api;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class LegacyBackupImportApiTest {
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .addModule(new JavaTimeModule()).disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build();
    private static final String ADMIN_PASSWORD = "LegacyAdmin2026!";
    private static final String EMPTY_FILE = """
            {"users":[],"pilots":[],"models":[],"batteries":[],"airfields":[],"flights":[]}
            """;
    private static final String UPSERT_FILE = """
            {"users":[
              {"key":"legacy-admin-key","username":"legacy-admin","password":"LegacyAdmin2026!","role":"ADMIN"},
              {"key":"manager-new","username":"merge-manager","password":"MergeManager2026!","role":"PILOT"}
            ],
            "pilots":[
              {"key":"pilot-key","name":"Equal name","description":"Updated pilot","registration":"REG-OLD","managerKeys":["manager-new"]},
              {"key":"pilot-new","name":"Equal name","description":null,"registration":"REG-NEW","managerKeys":[]}
            ],
            "models":[
              {"key":"model-key","name":"Updated model","buildDate":"2024-01-02","status":"READY","type":"PLANE","pilotKeys":["pilot-key","pilot-new"]},
              {"key":"model-new","name":"New model","buildDate":null,"status":"BUILDING","type":"OTHER","pilotKeys":["pilot-new"]}
            ],
            "batteries":[
              {"key":"battery-key","pilotKey":"pilot-key","name":"Updated battery","cellCount":4,"capacity":3200,"cRating":50,"cycles":4,"purchaseDate":"2024-02-01","status":"ACTIVE"},
              {"key":"battery-new","pilotKey":"pilot-new","name":"New battery","cellCount":3,"capacity":2200,"cRating":30,"cycles":0,"purchaseDate":"2024-02-02","status":"ACTIVE"}
            ],
            "airfields":[
              {"key":"field-key","name":"Updated field","latitude":40.5,"longitude":-71.5},
              {"key":"field-new","name":"New field","latitude":41,"longitude":-72}
            ],
            "flights":[
              {"key":"flight-key","pilotKey":"pilot-key","airfieldKey":"field-key","modelKey":"model-key","batteryKeys":["battery-key"],"takeoffAt":"2025-01-02T03:04:05Z","durationSeconds":600,"event":"Updated flight"},
              {"key":"flight-new","pilotKey":"pilot-new","airfieldKey":"field-new","modelKey":"model-new","batteryKeys":["battery-new"],"takeoffAt":"2025-01-03T03:04:05Z","durationSeconds":300,"takeoffLandingCount":null,"event":null}
            ]}
            """;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserAccountRepository users;
    @Autowired
    private PilotRepository pilots;
    @Autowired
    private AircraftModelRepository models;
    @Autowired
    private BatteryRepository batteries;
    @Autowired
    private AirfieldRepository airfields;
    @Autowired
    private FlightRepository flights;
    @Autowired
    private ChargeRepository charges;
    @Autowired
    private MaintenanceRepository maintenance;
    @Autowired
    private CommentRepository comments;
    @Autowired
    private AuditEntryRepository audits;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void resetBootstrapAdmin() {
        UserAccount admin = users.findByUsername("legacy-admin").orElseThrow();
        admin.setTransferKey("legacy-admin-key");
        admin.updateLegacyIdentity("legacy-admin", passwordEncoder.encode(ADMIN_PASSWORD), UserRole.ADMIN);
        users.saveAndFlush(admin);
    }

    @Test
    void legacyMergeUpdatesUnknownRatingWithoutLosingMetadataOrHistory() throws Exception {
        String token = login("legacy-admin", ADMIN_PASSWORD);
        String suffix = UUID.randomUUID().toString();
        Pilot pilot = new Pilot("Legacy nullable rating pilot", null, null);
        pilot.setTransferKey("nullable-pilot-" + suffix);
        pilot = pilots.saveAndFlush(pilot);
        Battery battery = new Battery(pilot, "Legacy nullable pack", 1, new BigDecimal("1000"), null);
        battery.setTransferKey("nullable-battery-" + suffix);
        battery.setCycles(11);
        battery.setPurchaseDate(LocalDate.of(2024, 2, 3));
        battery.setMetadata("Maker", "custom", new BigDecimal("2"), new BigDecimal("80"));
        battery = batteries.saveAndFlush(battery);
        long id = battery.getId();
        assertTrue(batteries.findById(id).orElseThrow().getCRating() == null);
        Charge charge = charges.saveAndFlush(new Charge(id, Instant.parse("2025-01-01T10:00:00Z"),
                new BigDecimal("100"), List.of(new BigDecimal("3.8")), null));
        Map<String, List<Map<String, Object>>> historyBefore = snapshotHistory();
        String input = """
                {"users":[],"pilots":[],"models":[],"batteries":[
                {"key":"%s","pilotKey":"%s","name":"Legacy nullable pack","cellCount":1,
                 "capacity":1000,"cRating":40,"cycles":11,"purchaseDate":"2024-02-03","status":"ACTIVE"}
                ],"airfields":[],"flights":[]}
                """.formatted(battery.getTransferKey(), pilot.getTransferKey());
        preview(input.replace("\"cRating\":40", "\"cRating\":null"), token).andExpect(status().isBadRequest());
        JsonNode preview = json(preview(input, token).andExpect(status().isOk()).andReturn());
        assertCounts(preview.path("collections").path("batteries"), 0, 1, 0);
        assertEquals(historyBefore, snapshotHistory());
        JsonNode result = json(importFile(input, token, preview.path("previewToken").asText())
                .andExpect(status().isOk()).andReturn());
        assertCounts(result.path("collections").path("batteries"), 0, 1, 0);
        Battery restored = batteries.findById(id).orElseThrow();
        assertEquals(0, new BigDecimal("40").compareTo(restored.getCRating()));
        assertEquals("Maker", restored.getManufacturer());
        assertEquals("custom", restored.getBatteryType());
        assertEquals(0, new BigDecimal("2").compareTo(restored.getChargeCRating()));
        assertEquals(0, new BigDecimal("80").compareTo(restored.getMaxDischargeCRating()));
        assertEquals(11, restored.getCycles());
        assertEquals(LocalDate.of(2024, 2, 3), restored.getPurchaseDate());
        assertTrue(charges.findById(charge.getId()).isPresent());
        assertEquals(historyBefore, snapshotHistory());
    }

    @Test
    void legacyMergeUpsert() throws Exception {
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        SeededState before = seedExistingRecords();
        Battery metadata = batteries.findById(before.batteryId()).orElseThrow();
        metadata.setMetadata("Legacy destination maker", "custom", new BigDecimal("2"), new BigDecimal("80"));
        batteries.saveAndFlush(metadata);
        long auditCount = audits.count();
        long chargeCount = charges.count();
        long maintenanceCount = maintenance.count();
        long commentCount = comments.count();
        long usersCount = users.count();
        long pilotsCount = pilots.count();
        long modelsCount = models.count();
        long batteriesCount = batteries.count();
        long airfieldsCount = airfields.count();
        long flightsCount = flights.count();

        Map<String, List<Map<String, Object>>> beforePreview = snapshotState();
        MvcResult preview = preview(UPSERT_FILE, adminToken).andExpect(status().isOk()).andReturn();
        JsonNode previewBody = json(preview);
        assertCounts(previewBody.path("collections").path("users"), 1, 0, 1);
        assertCounts(previewBody.path("collections").path("pilots"), 1, 1, 0);
        assertCounts(previewBody.path("collections").path("models"), 1, 1, 0);
        assertCounts(previewBody.path("collections").path("batteries"), 1, 1, 0);
        assertCounts(previewBody.path("collections").path("airfields"), 1, 1, 0);
        assertCounts(previewBody.path("collections").path("flights"), 1, 1, 0);
        assertEquals(usersCount, users.count());
        assertEquals(pilotsCount, pilots.count());
        assertEquals(modelsCount, models.count());
        assertEquals(batteriesCount, batteries.count());
        assertEquals(airfieldsCount, airfields.count());
        assertEquals(flightsCount, flights.count());
        assertEquals(auditCount, audits.count());
        assertFalse(preview.getResponse().getContentAsString().contains("LegacyAdmin2026!"));
        assertEquals(beforePreview, snapshotState());

        MvcResult imported = importFile(UPSERT_FILE, adminToken, previewBody.path("previewToken").asText())
                .andExpect(status().isOk()).andReturn();
        JsonNode result = json(imported);
        assertFalse(result.path("currentUserMustReauthenticate").asBoolean());
        assertCounts(result.path("collections").path("users"), 1, 0, 1);
        assertCounts(result.path("collections").path("pilots"), 1, 1, 0);
        assertCounts(result.path("collections").path("models"), 1, 1, 0);
        assertCounts(result.path("collections").path("batteries"), 1, 1, 0);
        assertCounts(result.path("collections").path("airfields"), 1, 1, 0);
        assertCounts(result.path("collections").path("flights"), 1, 1, 0);
        assertEquals(before.pilotId(), pilots.findAll().stream()
                .filter(pilot -> pilot.getTransferKey().equals("pilot-key")).findFirst().orElseThrow().getId());
        assertEquals(before.modelId(), models.findAll().stream()
                .filter(model -> model.getTransferKey().equals("model-key")).findFirst().orElseThrow().getId());
        assertEquals(before.batteryId(), batteries.findAll().stream()
                .filter(battery -> battery.getTransferKey().equals("battery-key")).findFirst().orElseThrow().getId());
        Battery preservedMetadata = batteries.findById(before.batteryId()).orElseThrow();
        assertEquals("Legacy destination maker", preservedMetadata.getManufacturer());
        assertEquals("custom", preservedMetadata.getBatteryType());
        assertEquals(0, new BigDecimal("2").compareTo(preservedMetadata.getChargeCRating()));
        assertEquals(0, new BigDecimal("80").compareTo(preservedMetadata.getMaxDischargeCRating()));
        assertEquals(4, preservedMetadata.getCycles());
        assertEquals(before.airfieldId(), airfields.findAll().stream()
                .filter(field -> field.getTransferKey().equals("field-key")).findFirst().orElseThrow().getId());
        assertEquals(before.flightId(), flights.findAll().stream()
                .filter(flight -> flight.getTransferKey().equals("flight-key")).findFirst().orElseThrow().getId());
        assertEquals(before.absentPilotId(), pilots.findAll().stream()
                .filter(pilot -> pilot.getTransferKey().equals("pilot-absent")).findFirst().orElseThrow().getId());
        Pilot updatedPilot = pilots.findWithManagersById(before.pilotId()).orElseThrow();
        assertEquals(Set.of("manager-new"), transferKeys(updatedPilot.getManagers()));
        AircraftModel updatedModel = models.findWithPilotsById(before.modelId()).orElseThrow();
        assertEquals(Set.of("pilot-key", "pilot-new"), transferKeys(updatedModel.getPilots()));
        Flight updatedFlight = flights.findWithAssociationsById(before.flightId()).orElseThrow();
        assertEquals(Set.of("battery-key"), transferKeys(updatedFlight.getBatteries()));
        assertEquals(1, updatedFlight.getTakeoffLandingCount());
        Flight createdFlight = flights.findAll().stream()
                .filter(flight -> "flight-new".equals(flight.getTransferKey())).findFirst().orElseThrow();
        assertEquals(1, createdFlight.getTakeoffLandingCount());
        assertEquals(chargeCount, charges.count());
        assertEquals(maintenanceCount, maintenance.count());
        assertEquals(commentCount, comments.count());
        assertTrue(keys(users.findAll()).contains("manager-old"));
        assertTrue(keys(pilots.findAll()).contains("pilot-absent"));
        assertTrue(keys(models.findAll()).contains("model-absent"));
        assertTrue(keys(batteries.findAll()).contains("battery-old"));
        assertTrue(keys(airfields.findAll()).contains("field-absent"));
        assertTrue(keys(flights.findAll()).contains("flight-absent"));
        assertEquals(auditCount + 11, audits.count());
        assertTrue(audits.findAll().stream().filter(entry -> entry.getId() > before.auditMaxId())
                .allMatch(entry -> "legacy-admin".equals(entry.getActorUsername())
                        && entry.getAction().startsWith("LEGACY_MERGE_")));

        String explicitCountFile = UPSERT_FILE.replace(
                "\"durationSeconds\":600,\"event\":\"Updated flight\"",
                "\"durationSeconds\":600,\"takeoffLandingCount\":7,\"event\":\"Updated flight\"");
        long auditsBeforeCountCorrection = audits.count();
        Map<String, List<Map<String, Object>>> beforeCountPreview = snapshotState();
        MvcResult countPreview = preview(explicitCountFile, adminToken).andExpect(status().isOk()).andReturn();
        JsonNode countPreviewBody = json(countPreview);
        assertCounts(countPreviewBody.path("collections").path("flights"), 0, 1, 1);
        assertEquals(beforeCountPreview, snapshotState(), "legacy count-correction preview is read-only");
        JsonNode countImport = json(importFile(explicitCountFile, adminToken,
                countPreviewBody.path("previewToken").asText()).andExpect(status().isOk()).andReturn());
        assertCounts(countImport.path("collections").path("flights"), 0, 1, 1);
        assertEquals(7, flights.findWithAssociationsById(before.flightId()).orElseThrow()
                .getTakeoffLandingCount());
        MvcResult publicFlight = mockMvc.perform(get("/api/flights/{id}", before.flightId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk()).andReturn();
        assertEquals(7, json(publicFlight).path("takeoffLandingCount").intValue());
        List<AuditEntry> countCorrectionAudits = audits.findAll().stream()
                .filter(entry -> entry.getId() > auditsBeforeCountCorrection).toList();
        assertEquals(1, countCorrectionAudits.size());
        AuditEntry countCorrectionAudit = countCorrectionAudits.getFirst();
        assertEquals(EntityType.FLIGHT, countCorrectionAudit.getEntityType());
        assertEquals(before.flightId(), countCorrectionAudit.getEntityId());
        assertEquals("legacy-admin", countCorrectionAudit.getActorUsername());
        assertEquals("LEGACY_MERGE_UPDATED", countCorrectionAudit.getAction());

        String hash = users.findByUsername("legacy-admin").orElseThrow().getPasswordHash();
        long afterFirstAudit = audits.count();
        MvcResult repeatPreview = preview(explicitCountFile, adminToken).andExpect(status().isOk()).andReturn();
        JsonNode repeat = json(importFile(explicitCountFile, adminToken,
                json(repeatPreview).path("previewToken").asText()).andExpect(status().isOk()).andReturn());
        assertCounts(json(repeatPreview).path("collections").path("flights"), 0, 0, 2);
        assertCounts(repeat.path("collections").path("flights"), 0, 0, 2);
        assertEquals(7, flights.findWithAssociationsById(before.flightId()).orElseThrow()
                .getTakeoffLandingCount(), "repeated import preserves the explicit count");
        for (String collection : List.of("users", "pilots", "models", "batteries", "airfields", "flights")) {
            assertCounts(repeat.path("collections").path(collection), 0,
                    0, json(preview).path("collections").path(collection).path("create").asInt()
                            + json(preview).path("collections").path(collection).path("update").asInt()
                            + json(preview).path("collections").path(collection).path("noOp").asInt());
        }
        assertEquals(hash, users.findByUsername("legacy-admin").orElseThrow().getPasswordHash());
        assertEquals(afterFirstAudit, audits.count());

        Long versionBeforeCountMutation = jdbc.queryForObject(
                "select version from flights where id = ?", Long.class, before.flightId());
        String staleInput = UPSERT_FILE.replace(
                "\"durationSeconds\":600,\"event\":\"Updated flight\"",
                "\"durationSeconds\":600,\"takeoffLandingCount\":8,\"event\":\"Updated flight\"");
        MvcResult stalePreview = preview(staleInput, adminToken).andExpect(status().isOk()).andReturn();
        jdbc.update("update flights set takeoff_landing_count = ? where id = ?", 9, before.flightId());
        assertEquals(versionBeforeCountMutation, jdbc.queryForObject(
                "select version from flights where id = ?", Long.class, before.flightId()),
                "direct count mutation leaves JPA @Version unchanged");
        Map<String, List<Map<String, Object>>> stateAfterCountMutation = snapshotState();
        long auditsAfterCountMutation = audits.count();
        MvcResult changedCount = mockMvc.perform(get("/api/flights/{id}", before.flightId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk()).andReturn();
        assertEquals(9, json(changedCount).path("takeoffLandingCount").intValue());
        importFile(staleInput, adminToken, json(stalePreview).path("previewToken").asText())
                .andExpect(status().isConflict());
        assertEquals(stateAfterCountMutation, snapshotState(),
                "legacy count-only stale rejection preserves all post-mutation database state");
        assertEquals(auditsAfterCountMutation, audits.count(),
                "legacy count-only stale rejection emits no additional audit");

        List<Map<String, Object>> existingAudits = snapshotState().get("audit_entries").stream()
                .filter(row -> before.auditRows().stream().anyMatch(existing -> existing.get("id").equals(row.get("id"))))
                .toList();
        assertEquals(before.auditRows(), existingAudits);
        assertEquals(before.historyRows(), snapshotHistory());
    }

    @Test
    void legacyMergeValidationAndPreview() throws Exception {
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        String baseline = "{\"users\":" + users.count() + ",\"pilots\":" + pilots.count()
                + ",\"models\":" + models.count() + ",\"batteries\":" + batteries.count()
                + ",\"airfields\":" + airfields.count() + ",\"flights\":" + flights.count()
                + ",\"audits\":" + audits.count() + "}";

        badPreview("{\"formatVersion\":1," + EMPTY_FILE.substring(1), adminToken);
        badPreview(EMPTY_FILE.replace("\"flights\":[]", "\"flights\":[],\"charges\":[]"), adminToken);
        badPreview(EMPTY_FILE.replace("\"users\":[]", "\"users\":[{\"key\":\"dup\",\"username\":\"valid-user\",\"password\":\"ValidPassword2026!\",\"role\":\"PILOT\"},{\"key\":\"dup\",\"username\":\"valid-user2\",\"password\":\"ValidPassword2026!\",\"role\":\"PILOT\"}]"), adminToken);
        badPreview(EMPTY_FILE.replace("\"users\":[]", "\"users\":[{\"key\":\"bad-password\",\"username\":\"valid-user\",\"password\":\"😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀\",\"role\":\"PILOT\"}]"), adminToken);
        badPreview(EMPTY_FILE.replace("\"users\":[]", "\"users\":[{\"key\":\"unknown-field\",\"username\":\"valid-user\",\"password\":\"ValidPassword2026!\",\"role\":\"PILOT\",\"secret\":\"hidden\"}]"), adminToken);
        badPreview(EMPTY_FILE.replace("\"flights\":[]", "\"flights\":[{\"key\":\"dangling\",\"pilotKey\":\"missing\",\"airfieldKey\":\"missing\",\"modelKey\":\"missing\",\"batteryKeys\":[],\"takeoffAt\":\"2025-01-01T00:00:00Z\",\"durationSeconds\":1}]"), adminToken);
        assertEquals(200, preview(EMPTY_FILE.replace("\"users\":[]",
                "\"users\":[{\"key\":\"exact-password\",\"username\":\"exact-password\",\"password\":\""
                        + "x".repeat(72) + "\",\"role\":\"PILOT\"}]"), adminToken)
                .andReturn().getResponse().getStatus());
        mockMvc.perform(multipart("/api/data-transfers/backup/preview")
                        .file(file(EMPTY_FILE.replace("\"users\":[]", "\"users\":[{\"key\":\"x\",\"username\":\"legacy-admin\",\"password\":\"ValidPassword2026!\",\"role\":\"PILOT\"}]")))
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isConflict());
        pilots.saveAndFlush(new Pilot("Registration owner", null, "REG-HELD"));
        String conflictingRegistration = EMPTY_FILE.replace("\"pilots\":[]",
                "\"pilots\":[{\"key\":\"different-pilot-key\",\"name\":\"Other pilot\",\"description\":null,"
                        + "\"registration\":\"REG-HELD\",\"managerKeys\":[]}]");
        mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(conflictingRegistration))
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isConflict());
        mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(EMPTY_FILE))
                        .param("mode", "replace").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(EMPTY_FILE))
                        .param("mode", "replace").param("previewToken", "unused")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isBadRequest());

        MvcResult filePreview = preview(EMPTY_FILE, adminToken).andExpect(status().isOk()).andReturn();
        String token = json(filePreview).path("previewToken").asText();
        mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(EMPTY_FILE + " "))
                        .param("mode", "merge").param("previewToken", token)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isConflict());
        UserAccount otherAdmin = users.saveAndFlush(new UserAccount("other-legacy-admin",
                passwordEncoder.encode("OtherAdmin2026!"), UserRole.ADMIN));
        String otherToken = login("other-legacy-admin", "OtherAdmin2026!");
        MvcResult tokenForOther = preview(EMPTY_FILE, adminToken).andExpect(status().isOk()).andReturn();
        mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(EMPTY_FILE))
                        .param("mode", "merge")
                        .param("previewToken", json(tokenForOther).path("previewToken").asText())
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isConflict());
        MvcResult stalePreview = preview(EMPTY_FILE, adminToken).andExpect(status().isOk()).andReturn();
        airfields.saveAndFlush(new Airfield("Concurrent field", 1.0, 2.0));
        mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(EMPTY_FILE))
                        .param("mode", "merge")
                        .param("previewToken", json(stalePreview).path("previewToken").asText())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isConflict());
        Map<String, List<Map<String, Object>>> beforeFailedImport = snapshotState();
        MvcResult failedImport = importFile(EMPTY_FILE + " ",
                adminToken, json(stalePreview).path("previewToken").asText())
                .andExpect(status().isConflict()).andReturn();
        assertError(failedImport, 409);
        assertEquals(beforeFailedImport, snapshotState());

        String validThenInvalid = EMPTY_FILE
                .replace("\"users\":[]", "\"users\":[{\"key\":\"atomic-new\",\"username\":\"atomic-user\",\"password\":\"AtomicPassword2026!\",\"role\":\"PILOT\"}]")
                .replace("\"flights\":[]", "\"flights\":[{\"key\":\"invalid-flight\",\"pilotKey\":\"absent\",\"airfieldKey\":\"absent\",\"modelKey\":\"absent\",\"batteryKeys\":[],\"takeoffAt\":\"2025-01-01T00:00:00Z\",\"durationSeconds\":1}]");
        badPreview(validThenInvalid, adminToken);
        assertFalse(users.findByUsername("atomic-user").isPresent());
        assertEquals(UserRole.ADMIN, users.findById(otherAdmin.getId()).orElseThrow().getRole());
        assertNotNull(otherToken);
        assertEquals(baseline, "{\"users\":" + (users.count() - 1) + ",\"pilots\":" + (pilots.count() - 1)
                + ",\"models\":" + models.count() + ",\"batteries\":" + batteries.count()
                + ",\"airfields\":" + (airfields.count() - 1) + ",\"flights\":" + flights.count()
                + ",\"audits\":" + audits.count() + "}");
    }

    @Test
    void unsupportedModeIsBadRequestForPreviewAndImport() throws Exception {
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);

        MvcResult preview = mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(EMPTY_FILE))
                        .param("mode", "invalid").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isBadRequest()).andReturn();
        assertError(preview, 400);
        assertEquals("Mode must be merge or replace", json(preview).path("message").textValue());

        MvcResult imported = mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(EMPTY_FILE))
                        .param("mode", "invalid").param("previewToken", "unused")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isBadRequest()).andReturn();
        assertError(imported, 400);
        assertEquals("Mode must be merge or replace", json(imported).path("message").textValue());
    }

    @Test
    void omittedModeDefaultsToMergeForPreviewAndMatchingImport() throws Exception {
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        MvcResult preview = mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(EMPTY_FILE))
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk()).andReturn();
        JsonNode previewBody = json(preview);
        assertNoOpCounts(previewBody);
        assertTrue(previewBody.path("replacement").isObject());
        assertEquals(0, previewBody.path("replacement").size());

        MvcResult imported = mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(EMPTY_FILE))
                        .param("previewToken", previewBody.path("previewToken").asText())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk()).andReturn();
        assertNoOpCounts(json(imported));
    }

    @Test
    void legacyMergeAuthorizationAndSession() throws Exception {
        Map<String, List<Map<String, Object>>> beforeUnauthenticatedImport = snapshotState();
        MvcResult request = mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(EMPTY_FILE)))
                .andExpect(status().isUnauthorized()).andReturn();
        assertError(request, 401);
        MvcResult unauthenticatedImport = mockMvc.perform(multipart("/api/data-transfers/backup/import")
                        .file(file(EMPTY_FILE)).param("mode", "merge").param("previewToken", "unused"))
                .andExpect(status().isUnauthorized()).andReturn();
        assertError(unauthenticatedImport, 401);
        assertEquals(beforeUnauthenticatedImport, snapshotState());
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        users.saveAndFlush(new UserAccount("legacy-pilot-user",
                passwordEncoder.encode("LegacyPilot2026!"), UserRole.PILOT));
        users.saveAndFlush(new UserAccount("legacy-viewer-user",
                passwordEncoder.encode("LegacyViewer2026!"), UserRole.VIEWER));
        String pilotToken = login("legacy-pilot-user", "LegacyPilot2026!");
        String viewerToken = login("legacy-viewer-user", "LegacyViewer2026!");
        for (String token : List.of(pilotToken, viewerToken)) {
            MvcResult preview = mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(EMPTY_FILE))
                            .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                    .andExpect(status().isForbidden()).andReturn();
            assertError(preview, 403);
            MvcResult imported = mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(EMPTY_FILE))
                            .param("mode", "merge").param("previewToken", "invalid")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                    .andExpect(status().isForbidden()).andReturn();
            assertError(imported, 403);
        }
        assertEquals(200, mockMvc.perform(get("/api/pilots").header(HttpHeaders.AUTHORIZATION, bearer(pilotToken)))
                .andReturn().getResponse().getStatus());

        UserAccount identityUser = users.saveAndFlush(user("identity-key", "identity-before", UserRole.PILOT));
        String identityToken = login("identity-before", "ValidPassword2026!");
        String renamedIdentityFile = EMPTY_FILE.replace("\"users\":[]",
                "\"users\":[{\"key\":\"identity-key\",\"username\":\"identity-after\","
                        + "\"password\":\"ValidPassword2026!\",\"role\":\"PILOT\"}]");
        MvcResult identityPreview = preview(renamedIdentityFile, adminToken).andExpect(status().isOk()).andReturn();
        importFile(renamedIdentityFile, adminToken, json(identityPreview).path("previewToken").asText())
                .andExpect(status().isOk());
        assertEquals(401, mockMvc.perform(get("/api/pilots")
                .header(HttpHeaders.AUTHORIZATION, bearer(identityToken))).andReturn().getResponse().getStatus());
        assertEquals(identityUser.getId(),
                users.findByUsername("identity-after").orElseThrow().getId());
        assertEquals(200, mockMvc.perform(get("/api/pilots")
                .header(HttpHeaders.AUTHORIZATION, bearer(login("identity-after", "ValidPassword2026!"))))
                .andReturn().getResponse().getStatus());

        String rotateFile = EMPTY_FILE.replace("\"users\":[]",
                "\"users\":[{\"key\":\"rotate-key\",\"username\":\"rotated-name\",\"password\":\"OldPassword2026!\",\"role\":\"VIEWER\"}]");
        UserAccount rotating = new UserAccount("rotated-name", passwordEncoder.encode("OldPassword2026!"),
                UserRole.PILOT);
        rotating.setTransferKey("rotate-key");
        users.saveAndFlush(rotating);
        String oldUserToken = login("rotated-name", "OldPassword2026!");
        MvcResult rotatePreview = preview(rotateFile, adminToken).andExpect(status().isOk()).andReturn();
        JsonNode rotateResult = json(importFile(rotateFile, adminToken,
                json(rotatePreview).path("previewToken").asText()).andExpect(status().isOk()).andReturn());
        assertFalse(rotateResult.path("currentUserMustReauthenticate").asBoolean());
        assertEquals(401, mockMvc.perform(get("/api/pilots")
                .header(HttpHeaders.AUTHORIZATION, bearer(oldUserToken))).andReturn().getResponse().getStatus());
        assertEquals(200, mockMvc.perform(get("/api/pilots")
                .header(HttpHeaders.AUTHORIZATION, bearer(pilotToken))).andReturn().getResponse().getStatus());
        String newUserToken = login("rotated-name", "OldPassword2026!");
        assertEquals(403, mockMvc.perform(get("/api/users")
                .header(HttpHeaders.AUTHORIZATION, bearer(newUserToken))).andReturn().getResponse().getStatus());

        String changedAdminFile = EMPTY_FILE.replace("\"users\":[]",
                "\"users\":[{\"key\":\"legacy-admin-key\",\"username\":\"legacy-admin\",\"password\":\"RenewedAdmin2026!\",\"role\":\"ADMIN\"}]");
        MvcResult adminPreview = preview(changedAdminFile, adminToken).andExpect(status().isOk()).andReturn();
        JsonNode adminResult = json(importFile(changedAdminFile, adminToken,
                json(adminPreview).path("previewToken").asText()).andExpect(status().isOk()).andReturn());
        assertTrue(adminResult.path("currentUserMustReauthenticate").asBoolean());
        assertEquals(401, mockMvc.perform(get("/api/pilots")
                .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))).andReturn().getResponse().getStatus());
        assertNotNull(login("legacy-admin", "RenewedAdmin2026!"));
    }

    @Test
    void legacyMergeRejectsAccountRoleChangesThatInvalidatePreservedManagerRelationships() throws Exception {
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        UserAccount manager = users.saveAndFlush(user("preserved-manager-key", "preserved-manager", UserRole.PILOT));
        Pilot pilot = new Pilot("Preserved manager relationship", null, null);
        pilot.setTransferKey("preserved-manager-pilot-key");
        pilot.getManagers().add(manager);
        Pilot savedPilot = pilots.saveAndFlush(pilot);
        long auditCount = audits.count();
        String roleChange = EMPTY_FILE.replace("\"users\":[]",
                "\"users\":[{\"key\":\"preserved-manager-key\",\"username\":\"preserved-manager\","
                        + "\"password\":\"ValidPassword2026!\",\"role\":\"VIEWER\"}]");

        MvcResult rejected = preview(roleChange, adminToken).andExpect(status().isBadRequest()).andReturn();

        assertError(rejected, 400);
        assertEquals(UserRole.PILOT, users.findById(manager.getId()).orElseThrow().getRole());
        assertEquals(Set.of("preserved-manager-key"), transferKeys(
                pilots.findWithManagersById(savedPilot.getId()).orElseThrow().getManagers()));
        assertEquals(auditCount, audits.count());
    }

    @Test
    void legacyMergeRejectsModelChangesThatInvalidateAnOmittedFlight() throws Exception {
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        PreservedFlightGraph graph = seedPreservedFlightGraph("model");
        String change = "{\"users\":[],\"pilots\":[],\"models\":[{\"key\":\"" + graph.modelKey()
                + "\",\"name\":\"Changed model\",\"buildDate\":null,\"status\":\"READY\","
                + "\"type\":\"PLANE\",\"pilotKeys\":[\"" + graph.otherPilotKey()
                + "\"]}],\"batteries\":[],\"airfields\":[],\"flights\":[]}";

        assertRejectedWithoutWrites(change, adminToken);
    }

    @Test
    void legacyMergeRejectsBatteryOwnerChangesThatInvalidateAnOmittedFlight() throws Exception {
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        PreservedFlightGraph graph = seedPreservedFlightGraph("owner");
        String change = "{\"users\":[],\"pilots\":[],\"models\":[],\"batteries\":[{\"key\":\""
                + graph.batteryKey() + "\",\"pilotKey\":\"" + graph.otherPilotKey()
                + "\",\"name\":\"Changed battery\",\"cellCount\":4,\"capacity\":3000,\"cRating\":40,"
                + "\"cycles\":0,\"purchaseDate\":\"2023-01-01\",\"status\":\"ACTIVE\"}],"
                + "\"airfields\":[],\"flights\":[]}";

        assertRejectedWithoutWrites(change, adminToken);
    }

    @Test
    void legacyMergeRejectsRetiringABatteryUsedByAnOmittedFlight() throws Exception {
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        PreservedFlightGraph graph = seedPreservedFlightGraph("status");
        String change = "{\"users\":[],\"pilots\":[],\"models\":[],\"batteries\":[{\"key\":\""
                + graph.batteryKey() + "\",\"pilotKey\":\"" + graph.pilotKey()
                + "\",\"name\":\"Changed battery\",\"cellCount\":4,\"capacity\":3000,\"cRating\":40,"
                + "\"cycles\":0,\"purchaseDate\":\"2023-01-01\",\"status\":\"RETIRED\"}],"
                + "\"airfields\":[],\"flights\":[]}";

        assertRejectedWithoutWrites(change, adminToken);
    }

    @Test
    void legacyMergePreservesHistoricalFlightRelationshipsOnEmptyImport() throws Exception {
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        HistoricalFlightGraph graph = seedHistoricalFlightState();
        Map<String, List<Map<String, Object>>> before = snapshotState();

        MvcResult preview = preview(EMPTY_FILE, adminToken).andExpect(status().isOk()).andReturn();
        JsonNode previewBody = json(preview);
        assertNoOpCounts(previewBody);
        assertEquals(before, snapshotState());

        MvcResult imported = importFile(EMPTY_FILE, adminToken, previewBody.path("previewToken").asText())
                .andExpect(status().isOk()).andReturn();
        assertNoOpCounts(json(imported));
        assertEquals(before, snapshotState());

        Flight persistedFlight = flights.findWithAssociationsById(graph.flightId()).orElseThrow();
        assertEquals(graph.flightKey(), persistedFlight.getTransferKey());
        assertEquals(graph.historicalPilotKey(), persistedFlight.getPilot().getTransferKey());
        assertEquals(graph.modelKey(), persistedFlight.getModel().getTransferKey());
        assertEquals(Set.of(graph.batteryKey()), transferKeys(persistedFlight.getBatteries()));
        AircraftModel persistedModel = models.findWithPilotsById(graph.modelId()).orElseThrow();
        assertEquals(graph.modelKey(), persistedModel.getTransferKey());
        assertEquals(Set.of(graph.currentPilotKey()), transferKeys(persistedModel.getPilots()));
        assertFalse(transferKeys(persistedModel.getPilots()).contains(graph.historicalPilotKey()));
        Battery persistedBattery = batteries.findById(graph.batteryId()).orElseThrow();
        assertEquals(graph.batteryKey(), persistedBattery.getTransferKey());
        assertEquals(persistedFlight.getPilot().getId(), persistedBattery.getPilot().getId());
        assertEquals(com.flightlog.backend.battery.BatteryStatus.RETIRED, persistedBattery.getStatus());
    }

    @Test
    void legacyBackupRejectsSameModelOverlapsForMergeAndReplaceAtomically() throws Exception {
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        JsonNode input = MAPPER.readTree(UPSERT_FILE);
        JsonNode duplicate = input.path("flights").get(0).deepCopy();
        ((ObjectNode) duplicate).put("key", "synthetic-overlap-flight");
        ((ArrayNode) input.path("flights")).add(duplicate);
        String conflicting = MAPPER.writeValueAsString(input);
        JsonNode before = exportedSnapshot(adminToken);
        long auditCount = audits.count();

        MvcResult rejectedMergePreview = preview(conflicting, adminToken).andExpect(status().isConflict()).andReturn();
        assertError(rejectedMergePreview, 409);
        importFile(conflicting, adminToken, "unused-preview-token").andExpect(status().isConflict());

        MvcResult rejectedReplacePreview = mockMvc.perform(multipart("/api/data-transfers/backup/preview")
                        .file(file(conflicting)).param("mode", "replace")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isConflict()).andReturn();
        assertError(rejectedReplacePreview, 409);
        mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(conflicting))
                        .param("mode", "replace").param("previewToken", "unused-preview-token")
                        .param("confirmReplace", "true").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isConflict());
        assertEquals(before, exportedSnapshot(adminToken),
                "legacy Merge and Replace overlap rejection preserves every exported collection");
        assertEquals(auditCount, audits.count(), "failed legacy transfers do not change audits");
    }

    @Test
    void legacyBackupMalformedFlightIntervalsAreBadRequestsInMergeAndReplace() throws Exception {
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        JsonNode before = exportedSnapshot(adminToken);
        for (String invalidField : List.of("missing-duration", "null-duration", "missing-takeoff")) {
            ObjectNode malformedRoot = (ObjectNode) MAPPER.readTree(UPSERT_FILE);
            ObjectNode flight = (ObjectNode) malformedRoot.path("flights").get(0);
            if (invalidField.equals("missing-duration")) {
                flight.remove("durationSeconds");
            } else if (invalidField.equals("null-duration")) {
                flight.putNull("durationSeconds");
            } else {
                flight.remove("takeoffAt");
            }
            String content = MAPPER.writeValueAsString(malformedRoot);
            for (String mode : List.of("merge", "replace")) {
                MvcResult rejected = mockMvc.perform(multipart("/api/data-transfers/backup/preview")
                                .file(file(content)).param("mode", mode)
                                .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                        .andExpect(status().isBadRequest()).andReturn();
                assertError(rejected, 400);
                assertEquals(before, exportedSnapshot(adminToken),
                        invalidField + " " + mode + " writes no state");
            }
        }
    }

    @Test
    void legacyBackupMergeSerializesWithCreateAndReplacementValidatesAgainstRemovedRows() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String pilotKey = "race-pilot-" + suffix;
        String modelKey = "race-model-" + suffix;
        String fieldKey = "race-field-" + suffix;
        Pilot pilot = new Pilot("Race Pilot " + suffix, null, null);
        pilot.setTransferKey(pilotKey);
        Pilot savedPilot = pilots.saveAndFlush(pilot);
        AircraftModel model = new AircraftModel(savedPilot, "Race Model " + suffix, null,
                ModelStatus.READY, ModelType.PLANE);
        model.setTransferKey(modelKey);
        AircraftModel savedModel = models.saveAndFlush(model);
        Airfield field = new Airfield("Race Field " + suffix, 1.0, 2.0);
        field.setTransferKey(fieldKey);
        Airfield savedField = airfields.saveAndFlush(field);
        Battery historyBattery = batteries.saveAndFlush(battery("race-battery-" + suffix, savedPilot,
                "Race battery " + suffix, 3));
        charges.saveAndFlush(new Charge(historyBattery.getId(), Instant.parse("2040-03-31T09:00:00Z"),
                new BigDecimal("1700"), List.of(new BigDecimal("4.0"), new BigDecimal("4.0"),
                        new BigDecimal("4.0"), new BigDecimal("4.0")), null));
        String storedKey = "stored-flight-" + suffix;
        String stored = legacyRaceDocument(suffix, storedKey, "2040-04-01T10:00:00Z", false);
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        String initialPreview = json(preview(stored, adminToken).andExpect(status().isOk()).andReturn())
                .path("previewToken").asText();
        importFile(stored, adminToken, initialPreview).andExpect(status().isOk());
        long storedFlightId = flights.findAll().stream()
                .filter(flight -> storedKey.equals(flight.getTransferKey()))
                .map(Flight::getId).findFirst().orElseThrow();
        comments.saveAndFlush(new Comment(EntityType.FLIGHT, storedFlightId, "legacy-admin",
                "Existing history around conflict", Instant.parse("2040-04-01T10:11:00Z")));
        assertEquals(3, batteries.findById(historyBattery.getId()).orElseThrow().getCycles());
        assertEquals(1, charges.findByBatteryId(historyBattery.getId(),
                org.springframework.data.domain.PageRequest.of(0, 10)).getTotalElements());
        assertEquals(1, comments.findAllByEntityTypeAndEntityIdAndHistoricalTargetKeyIsNull(
                EntityType.FLIGHT, storedFlightId).size());

        JsonNode beforeRetainedConflict = exportedSnapshot(adminToken);
        assertTrue(java.util.stream.StreamSupport.stream(
                        beforeRetainedConflict.path("comments").spliterator(), false)
                .anyMatch(comment -> "Existing history around conflict".equals(comment.path("text").asText())));
        assertTrue(java.util.stream.StreamSupport.stream(
                        beforeRetainedConflict.path("charges").spliterator(), false)
                .anyMatch(charge -> historyBattery.getTransferKey().equals(charge.path("batteryKey").asText())));
        String retainedConflict = legacyRaceDocument(suffix, "retained-conflict-" + suffix,
                "2040-04-01T10:00:00Z", false);
        MvcResult retainedResponse = preview(retainedConflict, adminToken)
                .andExpect(status().isConflict()).andReturn();
        assertError(retainedResponse, 409);
        assertEquals(beforeRetainedConflict, exportedSnapshot(adminToken),
                "Legacy Merge rejects conflict with a retained stored flight atomically");

        String raceFlightKey = "racing-backup-flight-" + suffix;
        String racingDocument = legacyRaceDocument(suffix, raceFlightKey, "2040-04-01T12:00:00Z", false);
        String racingToken = json(preview(racingDocument, adminToken).andExpect(status().isOk()).andReturn())
                .path("previewToken").asText();
        String raceAdminToken = adminToken;
        JsonNode beforeRace = exportedSnapshot(adminToken);
        CountDownLatch writeComplete = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);
        AtomicReference<Integer> writerSession = new AtomicReference<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<LegacyRaceResult> created = executor.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        try {
                            writerSession.set(jdbc.queryForObject("select session_id()", Integer.class));
                            MvcResult response = mockMvc.perform(post("/api/flights")
                                            .header(HttpHeaders.AUTHORIZATION, bearer(raceAdminToken))
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(MAPPER.writeValueAsBytes(Map.of("pilotId", savedPilot.getId(),
                                                    "airfieldId", savedField.getId(), "modelId", savedModel.getId(),
                                                    "batteryIds", List.of(), "takeoffAt", "2040-04-01T12:00:00Z",
                                                    "durationSeconds", 600, "event", "racing legacy backup create"))))
                                    .andReturn();
                            assertEquals(201, response.getResponse().getStatus());
                            Long id = jsonFromString(response.getResponse().getContentAsString()).path("id").longValue();
                            writeComplete.countDown();
                            if (!releaseLock.await(30, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("Winning write was not released");
                            }
                            return new LegacyRaceResult(201, response.getResponse().getContentAsString(), id);
                        } catch (Exception exception) {
                            throw new IllegalStateException(exception);
                        }
                    }));
            assertTrue(writeComplete.await(10, TimeUnit.SECONDS));
            Future<LegacyRaceResult> imported = executor.submit(() -> {
                MvcResult response = importFile(racingDocument, raceAdminToken, racingToken).andReturn();
                return new LegacyRaceResult(response.getResponse().getStatus(),
                        response.getResponse().getContentAsString(), null);
            });
            awaitH2LockWait(writerSession.get(), "legacy backup import");
            releaseLock.countDown();
            LegacyRaceResult createResult = created.get(30, TimeUnit.SECONDS);
            LegacyRaceResult importResult = imported.get(30, TimeUnit.SECONDS);
            assertEquals(201, createResult.status());
            assertEquals(409, importResult.status());
            JsonNode error = jsonFromString(importResult.body());
            assertErrorShape(error, 409);
            assertEquals("Preview token is invalid or expired", error.path("message").asText(),
                    "Legacy token verification precedes overlap planning");
            JsonNode afterRace = exportedSnapshot(adminToken);
            assertEquals(beforeRace.path("flights").size() + 1, afterRace.path("flights").size());
            assertEquals(beforeRace.path("auditEntries").size() + 1, afterRace.path("auditEntries").size());
            String winnerKey = jdbc.queryForObject("select transfer_key from flights where id = ?",
                    String.class, createResult.flightId());
            assertEquals(beforeRace, withoutFlightAndAudit(afterRace, winnerKey),
                    "The losing legacy import or create adds no flight, audit, or history");
        } finally {
            releaseLock.countDown();
            executor.shutdownNow();
        }

        String staleFlightKey = "stale-token-flight-" + suffix;
        String staleDocument = legacyRaceDocument(suffix, staleFlightKey, "2040-04-01T14:00:00Z", false);
        String stalePreview = json(preview(staleDocument, adminToken).andExpect(status().isOk()).andReturn())
                .path("previewToken").asText();
        mockMvc.perform(post("/api/flights").header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(MAPPER.writeValueAsBytes(Map.of(
                                "pilotId", savedPilot.getId(), "airfieldId", savedField.getId(),
                                "modelId", savedModel.getId(), "batteryIds", List.of(),
                                "takeoffAt", "2040-04-01T14:00:00Z", "durationSeconds", 600,
                                "event", "state changed after legacy preview"))))
                .andExpect(status().isCreated());
        JsonNode beforeStaleCommit = exportedSnapshot(adminToken);
        MvcResult staleCommit = importFile(staleDocument, adminToken, stalePreview)
                .andExpect(status().isConflict()).andReturn();
        assertEquals("Preview token is invalid or expired", json(staleCommit).path("message").asText());
        assertEquals(beforeStaleCommit, exportedSnapshot(adminToken),
                "Legacy token rejection happens before overlap planning and changes no state");

        String replacementKey = "replacement-flight-" + suffix;
        String replacement = legacyRaceDocument(suffix, replacementKey, "2040-04-01T10:00:00Z", true);
        MvcResult replacementPreview = mockMvc.perform(multipart("/api/data-transfers/backup/preview")
                        .file(file(replacement)).param("mode", "replace")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk()).andReturn();
        JsonNode replacementBody = json(replacementPreview);
        mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(replacement))
                        .param("mode", "replace").param("previewToken", replacementBody.path("previewToken").asText())
                        .param("confirmReplace", "true").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk());
        adminToken = login("legacy-admin", ADMIN_PASSWORD);
        JsonNode replaced = exportedSnapshot(adminToken);
        assertEquals(1, replaced.path("flights").size());
        assertEquals(replacementKey, replaced.path("flights").get(0).path("key").asText(),
                "Replace accepts a flight whose sole prior conflict is removed by Replace");
    }

    private String legacyRaceDocument(String suffix, String flightKey, String takeoffAt, boolean includeAdmin) {
        String usersJson = includeAdmin
                ? "{\"key\":\"legacy-admin-key\",\"username\":\"legacy-admin\","
                        + "\"password\":\"" + ADMIN_PASSWORD + "\",\"role\":\"ADMIN\"}" : "";
        return "{\"users\":[" + usersJson + "],"
                + "\"pilots\":[{\"key\":\"race-pilot-" + suffix + "\",\"name\":\"Race Pilot " + suffix
                + "\",\"description\":null,\"registration\":null,\"managerKeys\":[]}],"
                + "\"models\":[{\"key\":\"race-model-" + suffix + "\",\"name\":\"Race Model " + suffix
                + "\",\"buildDate\":null,\"status\":\"READY\",\"type\":\"PLANE\",\"pilotKeys\":[\"race-pilot-"
                + suffix + "\"]}],\"batteries\":[],"
                + "\"airfields\":[{\"key\":\"race-field-" + suffix + "\",\"name\":\"Race Field " + suffix
                + "\",\"latitude\":1.0,\"longitude\":2.0}],"
                + "\"flights\":[{\"key\":\"" + flightKey + "\",\"pilotKey\":\"race-pilot-" + suffix
                + "\",\"airfieldKey\":\"race-field-" + suffix + "\",\"modelKey\":\"race-model-" + suffix
                + "\",\"batteryKeys\":[],\"takeoffAt\":\"" + takeoffAt
                + "\",\"durationSeconds\":600,\"event\":\"race flight\"}]}";
    }

    private void awaitH2LockWait(int writerSession, String operation) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            Integer waiting = jdbc.queryForObject(
                    "select count(*) from information_schema.sessions where blocker_id = ? "
                            + "and lower(executing_statement) like '%models%' "
                            + "and lower(executing_statement) like '%for update%'",
                    Integer.class, writerSession);
            if (waiting != null && waiting == 1) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError(operation + " did not wait for the writer's model-row lock");
    }

    private JsonNode withoutFlightAndAudit(JsonNode snapshot, String flightKey) {
        ObjectNode result = snapshot.deepCopy();
        for (String collection : List.of("flights", "auditEntries")) {
            ArrayNode records = (ArrayNode) result.path(collection);
            for (int index = records.size() - 1; index >= 0; index--) {
                JsonNode record = records.get(index);
                if (flightKey.equals(record.path("key").asText())
                        || flightKey.equals(record.path("targetKey").asText())) {
                    records.remove(index);
                }
            }
        }
        return result;
    }

    private JsonNode jsonFromString(String content) throws Exception {
        return MAPPER.readTree(content);
    }

    private void assertErrorShape(JsonNode body, int expectedStatus) {
        assertTrue(body.path("timestamp").isTextual());
        assertEquals(expectedStatus, body.path("status").intValue());
        assertTrue(body.path("error").isTextual());
        assertTrue(body.path("message").isTextual());
        assertTrue(body.path("fieldErrors").isObject());
    }

    private record LegacyRaceResult(int status, String body, Long flightId) {
    }

    private PreservedFlightGraph seedPreservedFlightGraph(String suffix) {
        Pilot pilot = new Pilot("Preserved pilot " + suffix, null, null);
        pilot.setTransferKey("flight-pilot-" + suffix);
        Pilot savedPilot = pilots.saveAndFlush(pilot);
        Pilot otherPilot = new Pilot("Other pilot " + suffix, null, null);
        otherPilot.setTransferKey("other-pilot-" + suffix);
        Pilot savedOtherPilot = pilots.saveAndFlush(otherPilot);
        AircraftModel model = new AircraftModel(savedPilot, "Preserved model " + suffix, null,
                ModelStatus.READY, ModelType.PLANE);
        model.setTransferKey("flight-model-" + suffix);
        model.addPilot(savedOtherPilot);
        AircraftModel savedModel = models.saveAndFlush(model);
        Battery battery = battery("flight-battery-" + suffix, savedPilot, "Preserved battery " + suffix, 0);
        Battery savedBattery = batteries.saveAndFlush(battery);
        Airfield field = new Airfield("Preserved field " + suffix, 1.0, 2.0);
        field.setTransferKey("flight-field-" + suffix);
        Airfield savedField = airfields.saveAndFlush(field);
        Flight flight = new Flight(savedPilot, savedField, savedModel, Set.of(savedBattery));
        flight.setTransferKey("omitted-flight-" + suffix);
        flight.setFlightDetails(Instant.parse("2024-01-01T00:00:00Z"), 60, "Preserved", null);
        flights.saveAndFlush(flight);
        return new PreservedFlightGraph(savedPilot.getTransferKey(), savedOtherPilot.getTransferKey(),
                savedModel.getTransferKey(), savedBattery.getTransferKey());
    }

    private HistoricalFlightGraph seedHistoricalFlightState() {
        Pilot historicalPilot = new Pilot("Historical pilot", null, null);
        historicalPilot.setTransferKey("historical-flight-pilot");
        Pilot savedHistoricalPilot = pilots.saveAndFlush(historicalPilot);
        Pilot currentPilot = new Pilot("Current model pilot", null, null);
        currentPilot.setTransferKey("current-model-pilot");
        Pilot savedCurrentPilot = pilots.saveAndFlush(currentPilot);

        AircraftModel model = new AircraftModel(savedCurrentPilot, "Historical flight model", null,
                ModelStatus.READY, ModelType.PLANE);
        model.setTransferKey("historical-flight-model");
        model.addPilot(savedHistoricalPilot);
        AircraftModel savedModel = models.saveAndFlush(model);

        Battery retiredBattery = battery("historical-retired-battery", savedHistoricalPilot,
                "Historical retired battery", 5);
        retiredBattery.initializeDevelopmentState(5, com.flightlog.backend.battery.BatteryStatus.RETIRED);
        Battery savedBattery = batteries.saveAndFlush(retiredBattery);

        Airfield field = new Airfield("Historical flight field", 10.0, 20.0);
        field.setTransferKey("historical-flight-field");
        Airfield savedField = airfields.saveAndFlush(field);
        Flight flight = new Flight(savedHistoricalPilot, savedField, savedModel, Set.of(savedBattery));
        flight.setTransferKey("historical-flight");
        flight.setFlightDetails(Instant.parse("2024-02-01T00:00:00Z"), 120, "Retained history", null);
        Flight savedFlight = flights.saveAndFlush(flight);
        charges.saveAndFlush(new Charge(savedBattery.getId(), Instant.parse("2024-02-02T00:00:00Z"),
                new BigDecimal("900"), List.of(new BigDecimal("3.7")), null));
        maintenance.saveAndFlush(new MaintenanceEntry(savedModel, LocalDate.of(2024, 2, 3), false));
        comments.saveAndFlush(new Comment(EntityType.FLIGHT, savedFlight.getId(), "legacy-admin",
                "Historical flight comment", Instant.parse("2024-02-04T00:00:00Z")));
        audits.saveAndFlush(new AuditEntry(EntityType.FLIGHT, savedFlight.getId(), "legacy-admin",
                "FLIGHT_RECORDED", "Historical flight audit"));

        savedModel.removePilot(savedHistoricalPilot);
        models.saveAndFlush(savedModel);
        return new HistoricalFlightGraph(savedHistoricalPilot.getTransferKey(), savedCurrentPilot.getTransferKey(),
                savedModel.getTransferKey(), savedModel.getId(), savedBattery.getTransferKey(),
                savedBattery.getId(), savedFlight.getTransferKey(), savedFlight.getId());
    }

    private void assertRejectedWithoutWrites(String content, String adminToken) throws Exception {
        Map<String, List<Map<String, Object>>> before = snapshotState();
        MvcResult rejected = preview(content, adminToken).andExpect(status().isBadRequest()).andReturn();
        assertError(rejected, 400);
        assertEquals("Legacy seed data failed validation", json(rejected).path("message").asText());
        assertEquals(before, snapshotState());
    }

    private void assertNoOpCounts(JsonNode body) {
        JsonNode collections = body.path("collections");
        for (String collection : List.of("users", "pilots", "models", "batteries", "airfields", "flights")) {
            assertCounts(collections.path(collection), 0, 0, 0);
        }
    }

    @Test
    void legacyMergeAcceptsInclusive64MiBAndRejectsLargerFiles() throws Exception {
        String adminToken = login("legacy-admin", ADMIN_PASSWORD);
        byte[] prefix = EMPTY_FILE.getBytes(StandardCharsets.UTF_8);
        byte[] exactlyLimit = Arrays.copyOf(prefix, 64 * 1024 * 1024);
        Arrays.fill(exactlyLimit, prefix.length, exactlyLimit.length, (byte) ' ');
        mockMvc.perform(multipart("/api/data-transfers/backup/preview")
                        .file(new MockMultipartFile("file", "legacy.json", "application/json", exactlyLimit))
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk());
        byte[] overLimit = Arrays.copyOf(exactlyLimit, exactlyLimit.length + 1);
        mockMvc.perform(multipart("/api/data-transfers/backup/preview")
                        .file(new MockMultipartFile("file", "legacy.json", "application/json", overLimit))
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isBadRequest());
    }

    private SeededState seedExistingRecords() {
        UserAccount admin = users.findByUsername("legacy-admin").orElseThrow();
        UserAccount oldManager = user("manager-old", "merge-old-manager", UserRole.PILOT);
        UserAccount savedOldManager = users.saveAndFlush(oldManager);
        Pilot pilot = new Pilot("Equal name", "Original pilot", "REG-OLD");
        pilot.setTransferKey("pilot-key");
        pilot.getManagers().add(savedOldManager);
        Pilot savedPilot = pilots.saveAndFlush(pilot);
        Pilot absentPilot = new Pilot("Absent pilot", null, null);
        absentPilot.setTransferKey("pilot-absent");
        Pilot savedAbsentPilot = pilots.saveAndFlush(absentPilot);
        Pilot oldAssociated = new Pilot("Old associated", null, null);
        oldAssociated.setTransferKey("pilot-old-associated");
        Pilot savedOldAssociated = pilots.saveAndFlush(oldAssociated);
        AircraftModel model = new AircraftModel(savedPilot, "Equal model", LocalDate.of(2020, 1, 1),
                ModelStatus.BUILDING, ModelType.OTHER);
        model.setTransferKey("model-key");
        model.addPilot(savedOldAssociated);
        AircraftModel savedModel = models.saveAndFlush(model);
        AircraftModel absentModel = new AircraftModel(savedAbsentPilot, "Absent model", null,
                ModelStatus.READY, ModelType.PLANE);
        absentModel.setTransferKey("model-absent");
        models.saveAndFlush(absentModel);
        Battery battery = battery("battery-key", savedPilot, "Original battery", 3);
        Battery savedBattery = batteries.saveAndFlush(battery);
        Battery oldBattery = battery("battery-old", savedPilot, "Old battery", 1);
        Battery savedOldBattery = batteries.saveAndFlush(oldBattery);
        Airfield field = new Airfield("Original field", 1.0, 2.0);
        field.setTransferKey("field-key");
        Airfield savedField = airfields.saveAndFlush(field);
        Airfield absentField = new Airfield("Absent field", 2.0, 3.0);
        absentField.setTransferKey("field-absent");
        airfields.saveAndFlush(absentField);
        Flight flight = new Flight(savedPilot, savedField, savedModel, Set.of(savedOldBattery));
        flight.setTransferKey("flight-key");
        flight.setFlightDetails(Instant.parse("2024-01-01T00:00:00Z"), 60, "Original flight", null);
        Flight savedFlight = flights.saveAndFlush(flight);
        Flight absentFlight = new Flight(savedPilot, savedField, savedModel, Set.of(savedOldBattery));
        absentFlight.setTransferKey("flight-absent");
        absentFlight.setFlightDetails(Instant.parse("2024-01-05T00:00:00Z"), 90, "Absent flight", null);
        flights.saveAndFlush(absentFlight);
        charges.saveAndFlush(new Charge(savedOldBattery.getId(), Instant.parse("2024-01-02T00:00:00Z"),
                new BigDecimal("1000"), List.of(new BigDecimal("3.7")), null));
        maintenance.saveAndFlush(new MaintenanceEntry(savedModel, LocalDate.of(2024, 1, 3), false));
        comments.saveAndFlush(new Comment(EntityType.PILOT, savedPilot.getId(), "legacy-admin",
                "Existing history", Instant.parse("2024-01-04T00:00:00Z")));
        audits.saveAndFlush(new AuditEntry(EntityType.PILOT, savedPilot.getId(), "legacy-admin",
                "EXISTING", "Preserved audit"));
        long maxAuditId = audits.findAll().stream().mapToLong(AuditEntry::getId).max().orElse(0);
        assertNotNull(admin);
        Map<String, List<Map<String, Object>>> initialSnapshot = snapshotState();
        return new SeededState(savedPilot.getId(), savedModel.getId(), savedBattery.getId(), savedField.getId(),
                savedFlight.getId(), savedAbsentPilot.getId(), maxAuditId, snapshotHistory(),
                initialSnapshot.get("audit_entries"));
    }

    private Map<String, List<Map<String, Object>>> snapshotState() {
        Map<String, List<Map<String, Object>>> snapshot = new LinkedHashMap<>();
        for (String table : List.of("users", "pilots", "pilot_managers", "models", "model_pilots",
                "batteries", "airfields", "flights", "flight_batteries", "charges", "maintenance_entries",
                "comments", "audit_entries")) {
            List<Map<String, Object>> rows = jdbc.queryForList("select * from " + table).stream()
                    .map(row -> {
                        Map<String, Object> normalized = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                        normalized.putAll(row);
                        return normalized;
                    })
                    .sorted(Comparator.comparing(Object::toString))
                    .map(row -> (Map<String, Object>) row).toList();
            snapshot.put(table, rows);
        }
        return snapshot;
    }

    private Map<String, List<Map<String, Object>>> snapshotHistory() {
        Map<String, List<Map<String, Object>>> snapshot = snapshotState();
        return Map.of("charges", snapshot.get("charges"),
                "maintenance_entries", snapshot.get("maintenance_entries"),
                "comments", snapshot.get("comments"));
    }

    private Set<String> keys(List<? extends com.flightlog.backend.common.persistence.BaseEntity> rows) {
        return rows.stream().map(com.flightlog.backend.common.persistence.BaseEntity::getTransferKey)
                .collect(java.util.stream.Collectors.toSet());
    }

    private UserAccount user(String key, String username, UserRole role) {
        UserAccount user = new UserAccount(username, passwordEncoder.encode("ValidPassword2026!"), role);
        user.setTransferKey(key);
        return user;
    }

    private Battery battery(String key, Pilot owner, String name, int cycles) {
        Battery battery = new Battery(owner, name, 4, new BigDecimal("3000"), new BigDecimal("40"));
        battery.setTransferKey(key);
        battery.initializeDevelopmentState(cycles, com.flightlog.backend.battery.BatteryStatus.ACTIVE);
        battery.setPurchaseDate(LocalDate.of(2023, 1, 1));
        return battery;
    }

    private void badPreview(String content, String token) throws Exception {
        MvcResult result = preview(content, token).andExpect(status().isBadRequest()).andReturn();
        assertError(result, 400);
        assertFalse(result.getResponse().getContentAsString().contains("ValidPassword2026!"));
    }

    private org.springframework.test.web.servlet.ResultActions preview(String content, String token) throws Exception {
        return mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(content))
                .param("mode", "merge").header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private org.springframework.test.web.servlet.ResultActions importFile(String content, String token,
            String previewToken) throws Exception {
        return mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(content))
                .param("mode", "merge").param("previewToken", previewToken)
                .header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private MockMultipartFile file(String content) {
        return new MockMultipartFile("file", "seed.json", MediaType.APPLICATION_JSON_VALUE,
                content.getBytes(StandardCharsets.UTF_8));
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsBytes(java.util.Map.of(
                                "username", username, "password", password))))
                .andExpect(status().isOk()).andReturn();
        return json(result).path("token").asText();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return MAPPER.readTree(result.getResponse().getContentAsByteArray());
    }

    private JsonNode exportedSnapshot(String token) throws Exception {
        return MAPPER.readTree(mockMvc.perform(get("/api/data-transfers/backup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
    }

    private void assertError(MvcResult result, int statusCode) throws Exception {
        JsonNode body = json(result);
        assertTrue(body.path("timestamp").isTextual());
        assertTrue(body.path("status").isIntegralNumber());
        assertEquals(statusCode, body.path("status").asInt());
        assertTrue(body.path("error").isTextual());
        assertTrue(body.path("message").isTextual());
        assertTrue(body.path("fieldErrors").isObject());
    }

    private void assertCounts(JsonNode counts, int create, int update, int noOp) {
        assertTrue(counts.path("create").isIntegralNumber());
        assertTrue(counts.path("update").isIntegralNumber());
        assertTrue(counts.path("noOp").isIntegralNumber());
        assertEquals(create, counts.path("create").asInt());
        assertEquals(update, counts.path("update").asInt());
        assertEquals(noOp, counts.path("noOp").asInt());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private Set<String> transferKeys(Set<? extends com.flightlog.backend.common.persistence.BaseEntity> rows) {
        return rows.stream().map(com.flightlog.backend.common.persistence.BaseEntity::getTransferKey)
                .collect(java.util.stream.Collectors.toCollection(HashSet::new));
    }

    private record SeededState(Long pilotId, Long modelId, Long batteryId, Long airfieldId, Long flightId,
            Long absentPilotId, long auditMaxId, Map<String, List<Map<String, Object>>> historyRows,
            List<Map<String, Object>> auditRows) {
    }

    private record PreservedFlightGraph(String pilotKey, String otherPilotKey, String modelKey, String batteryKey) {
    }

    private record HistoricalFlightGraph(String historicalPilotKey, String currentPilotKey, String modelKey,
            Long modelId, String batteryKey, Long batteryId, String flightKey, Long flightId) {
    }
}
