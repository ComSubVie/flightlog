package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.flightlog.backend.flight.FlightImportFixtures;
import com.flightlog.backend.model.AircraftModelRepository;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=import-admin",
        "flightlog.bootstrap-admin.password=StrongImportPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flight-import-tests;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class FlightImportApiTest {
    private static final String HEADER =
            "\"key\",\"pilotKey\",\"airfieldKey\",\"modelKey\",\"batteryKeys\",\"takeoffAt\","
                    + "\"durationSeconds\",\"takeoffLandingCount\",\"event\",\"eventIsNull\","
                    + "\"batteryConnectionMode\",\"pilotName\",\"airfieldName\",\"modelName\",\"batteryNames\"\r\n";
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AtomicLong flightStartSequence = new AtomicLong();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AircraftModelRepository models;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void previewBindsExactFileAndImportUpdatesMatchingFlightAtomically() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        String pilot = registerPilot("source");
        long pilotId = create(pilot, "/api/pilots", Map.of("name", "Import Pilot"));
        long modelId = create(pilot, "/api/models", Map.of("pilotId", pilotId, "name", "Import Model",
                "buildDate", "2025-01-01", "status", "READY", "type", "PLANE"));
        long airfieldId = create(admin, "/api/airfields", Map.of("name", "Import Field",
                "latitude", 0, "longitude", 0));
        long batteryId = create(pilot, "/api/batteries", Map.of("pilotId", pilotId, "name", "Import Battery",
                "cellCount", 3, "capacity", 2200, "cRating", 45, "purchaseDate", "2025-01-01"));
        String originalEvent = "synthetic-import-original";
        String created = mockMvc.perform(authenticated(post("/api/flights"), pilot).content(json(Map.of(
                        "pilotId", pilotId, "airfieldId", airfieldId, "modelId", modelId,
                        "batteryIds", List.of(batteryId), "takeoffAt", "2026-03-01T10:00:00Z",
                        "durationSeconds", 480, "event", originalEvent, "batteryConnectionMode", "SERIES"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long flightId = ((Number) JsonPath.read(created, "$.id")).longValue();
        String flightKey = jdbcTemplate.queryForObject("select transfer_key from flights where id = ?",
                String.class, flightId);
        String pilotKey = key("pilots", pilotId);
        String modelKey = key("models", modelId);
        String airfieldKey = key("airfields", airfieldId);
        String batteryKey = key("batteries", batteryId);
        String csv = row(flightKey, pilotKey, airfieldKey, modelKey, "[\"" + batteryKey + "\"]",
                "2026-03-01T10:00:00Z", "481", "synthetic-import-updated", "false", "SERIES",
                "Import Pilot", "Import Field", "Import Model", "[\"Import Battery\"]");
        byte[] fileBytes = (HEADER + csv).getBytes(StandardCharsets.UTF_8);
        int auditBefore = auditCount(flightId);

        String preview = preview(admin, fileBytes, "csv").andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.create").value(0))
                .andExpect(jsonPath("$.flights.update").value(1))
                .andExpect(jsonPath("$.flights.noOp").value(0))
                .andReturn().getResponse().getContentAsString();
        assertEquals("merge", JsonPath.read(preview, "$.mode"));
        assertNull(JsonPath.read(preview, "$.scope"), "merge preview keeps its required scope null");
        String token = JsonPath.read(preview, "$.previewToken");
        byte[] changedFile = (HEADER + row(flightKey, pilotKey, airfieldKey, modelKey,
                "[\"" + batteryKey + "\"]", "2026-03-01T10:00:00Z", "482", "different file",
                "false", "SERIES", "Import Pilot", "Import Field", "Import Model",
                "[\"Import Battery\"]")).getBytes(StandardCharsets.UTF_8);
        mockMvc.perform(importRequest(admin, changedFile, "csv", token)).andExpect(status().isConflict());
        TestPilot otherAdminAccount = registerPilotAccount("other-admin");
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", otherAdminAccount.userId()), admin)
                        .content(json(Map.of("role", "ADMIN"))))
                .andExpect(status().isOk());
        String otherAdmin = login(otherAdminAccount.username(), "PilotPassword123!");
        mockMvc.perform(importRequest(otherAdmin, fileBytes, "csv", token)).andExpect(status().isConflict());
        mockMvc.perform(authenticated(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/airfields/{id}", airfieldId), admin)
                        .content(json(Map.of("name", "Import Field Updated", "latitude", 0, "longitude", 0))))
                .andExpect(status().isOk());
        mockMvc.perform(importRequest(admin, fileBytes, "csv", token)).andExpect(status().isConflict());
        String freshPreview = preview(admin, fileBytes, "csv").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        token = JsonPath.read(freshPreview, "$.previewToken");
        mockMvc.perform(importRequest(admin, fileBytes, "csv", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.update").value(1));
        mockMvc.perform(get("/api/flights/{id}", flightId).header("Authorization", bearer(pilot)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.event").value("synthetic-import-updated"))
                .andExpect(jsonPath("$.id").value(flightId));
        assertEquals(auditBefore + 1, auditCount(flightId));
        assertEquals("import-admin", jdbcTemplate.queryForObject(
                "select actor_username from audit_entries where entity_type = 'FLIGHT' and entity_id = ? "
                        + "order by id desc limit 1", String.class, flightId));
        mockMvc.perform(importRequest(admin, fileBytes, "csv", token)).andExpect(status().isConflict());
    }

    @Test
    void rejectsReplaceViewerAndMixedInvalidRowsWithoutPartialWrites() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        String viewerUsername = "viewer-" + UUID.randomUUID().toString().replace("-", "");
        String accountResponse = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", viewerUsername, "username", viewerUsername, "email",
                                "synthetic-" + viewerUsername + "@example.org", "password", "PilotPassword123!"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long viewerId = ((Number) JsonPath.read(accountResponse, "$.userId")).longValue();
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", viewerId), admin)
                        .content(json(Map.of("role", "VIEWER"))))
                .andExpect(status().isOk());
        String viewer = login(viewerUsername, "PilotPassword123!");
        byte[] invalid = (HEADER + row("missing-flight", "unknown-pilot", "unknown-field", "unknown-model",
                "[]", "2026-03-01T10:00:00Z", "480", "", "true", "", "P", "F", "M", "[]"))
                .getBytes(StandardCharsets.UTF_8);
        int flightsBefore = jdbcTemplate.queryForObject("select count(*) from flights", Integer.class);
        preview(admin, invalid, "csv", "merge").andExpect(status().isBadRequest());
        preview(admin, invalid, "csv", "replace").andExpect(status().isBadRequest());
        preview(viewer, invalid, "csv").andExpect(status().isForbidden());
        preview(null, invalid, "csv").andExpect(status().isUnauthorized());
        assertEquals(flightsBefore, jdbcTemplate.queryForObject("select count(*) from flights", Integer.class));
    }

    @Test
    void flightImportTreatsCountOnlyChangesAsUpdatesAndRejectsInvalidCountsAtomically() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture fixture = fixture(admin);
        String event = "count-only import baseline";
        long flightId = create(fixture.owner().token(), "/api/flights", Map.of(
                "pilotId", fixture.pilot(), "airfieldId", fixture.field(), "modelId", fixture.model(),
                "batteryIds", List.of(fixture.firstBattery(), fixture.secondBattery()),
                "takeoffAt", "2026-03-01T10:00:00Z", "durationSeconds", 480,
                "event", event, "batteryConnectionMode", "SERIES"));
        String flightKey = key("flights", flightId);
        List<String> changed = new ArrayList<>(cells(fixture, flightKey, event, true));
        changed.set(7, "9");
        byte[] source = FlightImportFixtures.csv(List.of(changed), false);
        JsonNode before = snapshot(admin);
        int auditBefore = auditCount(flightId);
        String preview = preview(admin, source, "csv").andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.create").value(0))
                .andExpect(jsonPath("$.flights.update").value(1))
                .andExpect(jsonPath("$.flights.noOp").value(0))
                .andReturn().getResponse().getContentAsString();
        assertEquals(before, snapshot(admin), "count-only preview is read-only");
        mockMvc.perform(importRequest(admin, source, "csv", JsonPath.read(preview, "$.previewToken")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.flights.update").value(1));
        mockMvc.perform(get("/api/flights/{id}", flightId).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.takeoffLandingCount").value(9));
        assertEquals(auditBefore + 1, auditCount(flightId));
        assertEquals("FLIGHT_CORRECTED", jdbcTemplate.queryForObject(
                "select action from audit_entries where entity_type = 'FLIGHT' and entity_id = ? "
                        + "order by id desc limit 1", String.class, flightId));

        JsonNode beforeInvalid = snapshot(admin);
        int auditBeforeInvalid = auditCount(flightId);
        for (String invalid : List.of("0", "-1", "1.5", "2147483648")) {
            List<String> invalidRow = new ArrayList<>(changed);
            invalidRow.set(7, invalid);
            byte[] invalidFile = FlightImportFixtures.csv(List.of(invalidRow), false);
            preview(admin, invalidFile, "csv").andExpect(status().isBadRequest());
            assertEquals(beforeInvalid, snapshot(admin), "invalid count " + invalid + " makes no changes");
            assertEquals(auditBeforeInvalid, auditCount(flightId));
        }

        List<String> fractionalXlsxRow = new ArrayList<>(changed);
        fractionalXlsxRow.set(7, "1.5");
        byte[] fractionalXlsx = FlightImportFixtures.zip(FlightImportFixtures.workbook(
                List.of(fractionalXlsxRow), false));
        preview(admin, fractionalXlsx, "xlsx").andExpect(status().isBadRequest());
        assertEquals(beforeInvalid, snapshot(admin),
                "fractional numeric XLSX count cell is rejected without changing public state");
        assertEquals(auditBeforeInvalid, auditCount(flightId),
                "fractional numeric XLSX count cell emits no audit");
    }

    @Test
    void flightImportPreviewRejectsCountOnlyDatabaseChangeWithoutVersionChange() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture fixture = fixture(admin);
        String event = "preview count-binding baseline";
        long flightId = create(fixture.owner().token(), "/api/flights", Map.of(
                "pilotId", fixture.pilot(), "airfieldId", fixture.field(), "modelId", fixture.model(),
                "batteryIds", List.of(), "takeoffAt", "2026-03-01T10:00:00Z",
                "durationSeconds", 480, "event", event, "batteryConnectionMode", "SERIES"));
        String flightKey = key("flights", flightId);
        List<String> incomingRow = new ArrayList<>(cells(fixture, flightKey, event, false));
        incomingRow.set(7, "2");
        byte[] input = FlightImportFixtures.csv(List.of(incomingRow), false);
        String preview = preview(admin, input, "csv").andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.update").value(1))
                .andExpect(jsonPath("$.flights.noOp").value(0))
                .andReturn().getResponse().getContentAsString();
        String previewToken = JsonPath.read(preview, "$.previewToken");

        Long versionBeforeCountMutation = jdbcTemplate.queryForObject(
                "select version from flights where id = ?", Long.class, flightId);
        jdbcTemplate.update("update flights set takeoff_landing_count = ? where id = ?", 3, flightId);
        assertEquals(versionBeforeCountMutation, jdbcTemplate.queryForObject(
                "select version from flights where id = ?", Long.class, flightId),
                "direct count mutation leaves JPA @Version unchanged");
        JsonNode stateAfterCountMutation = snapshot(admin);
        int auditCountAfterCountMutation = auditCount(flightId);
        mockMvc.perform(get("/api/flights/{id}", flightId).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.takeoffLandingCount").value(3));

        mockMvc.perform(importRequest(admin, input, "csv", previewToken)).andExpect(status().isConflict());
        assertEquals(stateAfterCountMutation, snapshot(admin),
                "count-only stale rejection leaves post-mutation public state unchanged");
        assertEquals(auditCountAfterCountMutation, auditCount(flightId),
                "count-only stale rejection emits no additional audit");
    }

    @Test
    void flightImportDefaultsEmptyNewCountsAndLegacyFourteenColumnCsvAndXlsxToOne() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture fixture = fixture(admin);
        List<String> legacyHeaders = FlightImportFixtures.HEADERS.stream()
                .filter(header -> !"takeoffLandingCount".equals(header)).toList();
        for (String format : List.of("csv", "xlsx")) {
            List<String> emptyCount = new ArrayList<>(cells(fixture, UUID.randomUUID().toString(),
                    "empty count " + format, false));
            emptyCount.set(7, "");
            byte[] emptyCountFile = "csv".equals(format)
                    ? FlightImportFixtures.csv(List.of(emptyCount), false)
                    : FlightImportFixtures.zip(FlightImportFixtures.workbook(List.of(emptyCount), false));
            importCountDefault(admin, format, emptyCountFile, "empty count " + format);

            List<String> legacyRow = new ArrayList<>(cells(fixture, UUID.randomUUID().toString(),
                    "legacy count " + format, false));
            legacyRow.remove(7);
            byte[] legacyFile = "csv".equals(format)
                    ? FlightImportFixtures.csv(legacyHeaders, List.of(legacyRow), false)
                    : FlightImportFixtures.zip(FlightImportFixtures.workbook(legacyHeaders, List.of(legacyRow), false));
            importCountDefault(admin, format, legacyFile, "legacy count " + format);
        }
    }

    private void importCountDefault(String admin, String format, byte[] file, String event) throws Exception {
        String preview = preview(admin, file, format).andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.create").value(1))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(importRequest(admin, file, format, JsonPath.read(preview, "$.previewToken")))
                .andExpect(status().isOk());
        long id = jdbcTemplate.queryForObject("select id from flights where event = ?", Long.class, event);
        mockMvc.perform(get("/api/flights/{id}", id).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.takeoffLandingCount").value(1));
    }

    @Test
    void managedPilotCanUpdateCreatorFlightsAndMixedForeignPilotImportIsAtomic() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        TestPilot owner = registerPilotAccount("owner");
        TestPilot manager = registerPilotAccount("manager");
        TestPilot foreignOwner = registerPilotAccount("foreign");
        long pilotId = create(owner.token(), "/api/pilots", Map.of("name", "Managed Import Pilot"));
        long foreignPilotId = create(foreignOwner.token(), "/api/pilots", Map.of("name", "Foreign Import Pilot"));
        mockMvc.perform(authenticated(post("/api/pilots/{id}/managers", pilotId), admin)
                        .content(json(Map.of("userId", manager.userId()))))
                .andExpect(status().isOk());
        long modelId = create(owner.token(), "/api/models", Map.of("pilotId", pilotId,
                "name", "Managed Import Model", "buildDate", "2025-01-01", "status", "READY", "type", "PLANE"));
        long foreignModelId = create(foreignOwner.token(), "/api/models", Map.of("pilotId", foreignPilotId,
                "name", "Foreign Import Model", "buildDate", "2025-01-01", "status", "READY", "type", "PLANE"));
        long airfieldId = create(admin, "/api/airfields", Map.of("name", "Managed Import Field",
                "latitude", 0, "longitude", 0));
        long managedFlightId = createFlight(owner.token(), pilotId, airfieldId, modelId, "creator-owned flight");
        long foreignFlightId = createFlight(foreignOwner.token(), foreignPilotId, airfieldId,
                foreignModelId, "foreign control flight");
        String managedKey = key("flights", managedFlightId);
        String foreignKey = key("flights", foreignFlightId);
        String pilotKey = key("pilots", pilotId);
        String foreignPilotKey = key("pilots", foreignPilotId);
        String modelKey = key("models", modelId);
        String foreignModelKey = key("models", foreignModelId);
        String airfieldKey = key("airfields", airfieldId);

        byte[] validThenInvalid = (HEADER
                + row(managedKey, pilotKey, airfieldKey, modelKey, "[]", "2026-03-01T10:00:00Z",
                        "481", "valid first row", "false", "", "context", "context", "context", "[]")
                + row(UUID.randomUUID().toString(), "missing-pilot", airfieldKey, modelKey, "[]",
                        "2026-03-01T10:00:00Z", "480", "invalid second row", "false", "",
                        "context", "context", "context", "[]")).getBytes(StandardCharsets.UTF_8);
        int flightCountBeforeInvalid = jdbcTemplate.queryForObject("select count(*) from flights", Integer.class);
        int auditBeforeInvalid = auditCount(managedFlightId);
        preview(manager.token(), validThenInvalid, "csv").andExpect(status().isBadRequest());
        assertEquals(flightCountBeforeInvalid,
                jdbcTemplate.queryForObject("select count(*) from flights", Integer.class));
        assertEquals(auditBeforeInvalid, auditCount(managedFlightId));

        byte[] permitted = (HEADER + row(managedKey, pilotKey, airfieldKey, modelKey, "[]",
                "2026-03-01T10:00:00Z", "481", "managed correction", "false", "",
                "display only", "display only", "display only", "[]")).getBytes(StandardCharsets.UTF_8);
        String preview = preview(manager.token(), permitted, "csv").andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.update").value(1))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(preview, "$.previewToken");
        int auditBefore = auditCount(managedFlightId);
        mockMvc.perform(importRequest(manager.token(), permitted, "csv", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.flights.update").value(1));
        mockMvc.perform(get("/api/flights/{id}", managedFlightId).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.event").value("managed correction"));
        assertEquals(auditBefore + 1, auditCount(managedFlightId));
        assertEquals(manager.username(), jdbcTemplate.queryForObject(
                "select actor_username from audit_entries where entity_type = 'FLIGHT' and entity_id = ? "
                        + "order by id desc limit 1", String.class, managedFlightId));

        byte[] mixed = (HEADER
                + row(managedKey, pilotKey, airfieldKey, modelKey, "[]", "2026-03-01T10:00:00Z",
                        "482", "must not apply", "false", "", "context", "context", "context", "[]")
                + row(foreignKey, foreignPilotKey, airfieldKey, foreignModelKey, "[]", "2026-03-01T10:00:00Z",
                        "480", "foreign control flight", "false", "", "context", "context", "context", "[]"))
                .getBytes(StandardCharsets.UTF_8);
        String allowedPreview = preview(manager.token(), permitted, "csv").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String allowedToken = JsonPath.read(allowedPreview, "$.previewToken");
        int managedAuditBeforeDenial = auditCount(managedFlightId);
        int foreignAuditBeforeDenial = auditCount(foreignFlightId);
        int flightCountBeforeDenial = jdbcTemplate.queryForObject("select count(*) from flights", Integer.class);
        mockMvc.perform(importRequest(manager.token(), mixed, "csv", allowedToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/flights/{id}", managedFlightId).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.event").value("managed correction"));
        mockMvc.perform(get("/api/flights/{id}", foreignFlightId).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.event").value("foreign control flight"));
        assertEquals(managedAuditBeforeDenial, auditCount(managedFlightId));
        assertEquals(foreignAuditBeforeDenial, auditCount(foreignFlightId));
        assertEquals(flightCountBeforeDenial, jdbcTemplate.queryForObject("select count(*) from flights", Integer.class));
        assertNotEquals(owner.userId(), manager.userId());
    }

    @Test
    void flightMergeFormatRoundtripAcrossMoreThanOneMaximumPagePreservesExactStateAndHistory() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture first = fixture(admin);
        ImportFixture second = fixture(admin);
        List<List<String>> expected = new ArrayList<>();
        List<String> events = java.util.Arrays.asList(null, "", "雪,\"quote\"\r\nline\uFEFF", "'literal",
                "''double", "=formula", "+plus", "-minus", "@at", "\ttab", "\rcarriage", "'=literal");
        for (int i = 0; i < 101; i++) {
            List<String> row = new ArrayList<>(cells(i % 2 == 0 ? first : second, UUID.randomUUID().toString(),
                    events.get(i % events.size()), i % 3 != 0));
            row.set(7, Integer.toString(i % 3 == 0 ? 1 : i + 1));
            expected.add(row);
        }
        JsonNode before = snapshot(admin);
        byte[] source = FlightImportFixtures.csv(expected, false);
        String token = previewToken(admin, source, "csv", 101, 0, 0);
        assertEquals(before, snapshot(admin), "preview makes no writes in any collection");
        mockMvc.perform(importRequest(admin, source, "csv", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.create").value(101));
        Map<String, Long> publicIds = new java.util.HashMap<>();
        for (List<String> row : expected) {
            long id = jdbcTemplate.queryForObject("select id from flights where transfer_key = ?", Long.class, row.get(0));
            publicIds.put(row.get(0), id);
            assertEquals(1, auditCount(id));
            assertEquals("FLIGHT_RECORDED:import-admin", jdbcTemplate.queryForObject(
                    "select action || ':' || actor_username from audit_entries "
                            + "where entity_type = 'FLIGHT' and entity_id = ?", String.class, id));
            JsonNode persisted = objectMapper.readTree(mockMvc.perform(get("/api/flights/{id}", id)
                            .header("Authorization", bearer(admin))).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString());
            assertTrue(persisted.get("id").isIntegralNumber());
            assertEquals(id, persisted.get("id").longValue());
            assertTrue(persisted.get("durationSeconds").isIntegralNumber());
            assertEquals(480, persisted.get("durationSeconds").intValue());
            assertTrue(persisted.get("takeoffLandingCount").isIntegralNumber());
            assertEquals(Integer.parseInt(row.get(7)), persisted.get("takeoffLandingCount").intValue());
            assertEquals(Instant.parse(row.get(5)), Instant.parse(persisted.get("takeoffAt").textValue()));
            if ("true".equals(row.get(9))) assertTrue(persisted.get("event").isNull());
            else assertEquals(row.get(8), persisted.get("event").textValue());
        }
        long commentFlight = publicIds.get(expected.getFirst().getFirst());
        mockMvc.perform(authenticated(post("/api/flights/{id}/comments", commentFlight), admin)
                        .content(json(Map.of("text", "retained roundtrip history")))).andExpect(status().isCreated());
        JsonNode afterCreate = snapshot(admin);
        // The only non-flight changes permitted are the actual local flight audit records.
        for (String collection : List.of("users", "pilots", "models", "batteries", "airfields", "charges",
                "maintenanceEntries", "modelImages", "pilotImages")) {
            assertEquals(before.get(collection), afterCreate.get(collection), collection);
        }
        for (String format : List.of("csv", "xlsx")) {
            for (boolean bom : "csv".equals(format) ? List.of(false, true) : List.of(false)) {
                byte[] exported = mockMvc.perform(get("/api/flight-transfers/export")
                                .param("format", format).param("bom", Boolean.toString(bom))
                                .header("Authorization", bearer(admin)))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
                var decoded = FlightImportFixtures.readExport(exported, format);
                assertEquals(FlightImportFixtures.HEADERS, decoded.getFirst());
                Map<String, List<String>> actual = new java.util.HashMap<>();
                for (List<String> row : decoded.subList(1, decoded.size())) {
                    if (publicIds.containsKey(row.getFirst())) {
                        row = new ArrayList<>(row);
                        row.set(5, java.time.OffsetDateTime.parse(row.get(5)).toInstant().toString());
                        assertEquals(null, actual.put(row.getFirst(), row), "no duplicate flight keys");
                    }
                }
                assertEquals(expected.size(), actual.size());
                for (List<String> expectedRow : expected) {
                    assertEquals(expectedRow, actual.get(expectedRow.getFirst()), format + " BOM=" + bom);
                }
                int allFlightCount = jdbcTemplate.queryForObject("select count(*) from flights", Integer.class);
                String preview = previewToken(admin, exported, format, 0, 0, allFlightCount);
                assertEquals(afterCreate, snapshot(admin));
                mockMvc.perform(importRequest(admin, exported, format, preview)).andExpect(status().isOk());
                assertEquals(afterCreate, snapshot(admin), "exported no-op preserves every collection and audit");
            }
        }
        for (boolean shared : List.of(false, true)) {
            byte[] workbook = FlightImportFixtures.zip(FlightImportFixtures.workbook(expected, shared));
            String preview = previewToken(admin, workbook, "xlsx", 0, 0, 101);
            mockMvc.perform(importRequest(admin, workbook, "xlsx", preview)).andExpect(status().isOk());
            assertEquals(afterCreate, snapshot(admin), "independent workbook no-op preserves history, IDs and cycles");
        }
        for (var entry : publicIds.entrySet()) {
            assertEquals(entry.getValue(), jdbcTemplate.queryForObject(
                    "select id from flights where transfer_key = ?", Long.class, entry.getKey()));
        }
        // ADMIN updates rows belonging to both actual pilots without replacing unrelated collections.
        List<List<String>> updates = expected.stream().limit(2).map(row -> {
            var changed = new ArrayList<>(row);
            if (expected.getFirst() == row) {
                changed.set(7, "27"); // Count-only change must be a real correction.
            } else {
                changed.set(6, "481");
            }
            return (List<String>) changed;
        }).toList();
        byte[] update = FlightImportFixtures.csv(updates, false);
        String updateToken = previewToken(admin, update, "csv", 0, 2, 0);
        mockMvc.perform(importRequest(admin, update, "csv", updateToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.update").value(2));
        long countOnlyFlight = jdbcTemplate.queryForObject("select id from flights where transfer_key = ?",
                Long.class, expected.getFirst().getFirst());
        assertEquals(27, jdbcTemplate.queryForObject(
                "select takeoff_landing_count from flights where id = ?", Integer.class, countOnlyFlight));
        assertEquals(3, auditCount(countOnlyFlight), "creation, comment, and count-only correction remain audited");
        assertEquals("FLIGHT_CORRECTED", jdbcTemplate.queryForObject(
                "select action from audit_entries where entity_type = 'FLIGHT' and entity_id = ? "
                        + "order by id desc limit 1", String.class, countOnlyFlight));
        JsonNode afterUpdate = snapshot(admin);
        for (String collection : List.of("users", "pilots", "models", "batteries", "airfields", "charges",
                "maintenanceEntries", "modelImages", "pilotImages", "comments")) {
            assertEquals(afterCreate.get(collection), afterUpdate.get(collection), collection);
        }
    }

    @Test
    void flightMergeWriteMatrixReassignmentRevocationSharedModelAndValidationAreAtomic() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture first = fixture(admin);
        ImportFixture foreign = fixture(admin);
        TestPilot manager = registerPilotAccount("matrix-manager");
        manage(admin, first.pilot(), manager.userId());
        List<String> managed = cells(first, UUID.randomUUID().toString(), "managed", true);
        List<String> unmanaged = cells(foreign, UUID.randomUUID().toString(), "foreign", false);
        commit(admin, List.of(managed, unmanaged), 2, 0, 0);
        // Shared-model management is real but never grants rights to its other actual pilot.
        mockMvc.perform(authenticated(post("/api/models/{id}/pilots", first.model()), admin)
                        .content(json(Map.of("pilotId", foreign.pilot())))).andExpect(status().isOk());
        var foreignOnShared = new ArrayList<>(unmanaged);
        foreignOnShared.set(3, key("models", first.model()));
        byte[] shared = FlightImportFixtures.csv(List.of(foreignOnShared), false);
        JsonNode sharedBefore = snapshot(admin);
        preview(manager.token(), shared, "csv").andExpect(status().isForbidden());
        mockMvc.perform(importRequest(manager.token(), shared, "csv", "untrusted")).andExpect(status().isForbidden());
        assertEquals(sharedBefore, snapshot(admin));
        byte[] mixedDenied = FlightImportFixtures.csv(List.of(managed, foreignOnShared), false);
        preview(manager.token(), mixedDenied, "csv").andExpect(status().isForbidden());
        mockMvc.perform(importRequest(manager.token(), mixedDenied, "csv", "untrusted")).andExpect(status().isForbidden());
        assertEquals(sharedBefore, snapshot(admin));
        // A genuine creator who is no longer a manager also lacks permission.
        long creatorFlight = createFlight(first.owner().token(), first.pilot(), first.field(), first.model(), "created by owner");
        mockMvc.perform(authenticated(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/pilots/{id}/managers/{user}", first.pilot(), first.owner().userId()), admin))
                .andExpect(status().isOk());
        byte[] creatorFile = FlightImportFixtures.csv(List.of(cells(first, key("flights", creatorFlight),
                "creator may not edit now", false)), false);
        JsonNode creatorBefore = snapshot(admin);
        preview(first.owner().token(), creatorFile, "csv").andExpect(status().isForbidden());
        mockMvc.perform(importRequest(first.owner().token(), creatorFile, "csv", "untrusted"))
                .andExpect(status().isForbidden());
        assertEquals(creatorBefore, snapshot(admin));
        // Both directions use valid destination associations and empty batteries: only old/new authority differs.
        var toForeign = new ArrayList<>(unmanaged);
        toForeign.set(0, managed.getFirst());
        toForeign.set(5, "2026-03-01T10:30:00Z");
        var fromForeign = new ArrayList<>(managed);
        fromForeign.set(0, unmanaged.getFirst());
        fromForeign.set(4, "[]");
        fromForeign.set(14, "[]");
        for (List<String> denied : List.of(toForeign, fromForeign)) {
            byte[] file = FlightImportFixtures.csv(List.of(denied), false);
            JsonNode before = snapshot(admin);
            preview(manager.token(), file, "csv").andExpect(status().isForbidden());
            mockMvc.perform(importRequest(manager.token(), file, "csv", "untrusted")).andExpect(status().isForbidden());
            assertEquals(before, snapshot(admin));
        }
        manage(admin, foreign.pilot(), manager.userId());
        commit(manager.token(), List.of(toForeign), 0, 1, 0);
        long reassigned = jdbcTemplate.queryForObject("select id from flights where transfer_key = ?",
                Long.class, managed.getFirst());
        assertEquals(foreign.pilot(), jdbcTemplate.queryForObject(
                "select pilot_id from flights where id = ?", Long.class, reassigned));
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from flight_batteries where flight_id = ?", Integer.class, reassigned));
        String validToken = previewToken(manager.token(), FlightImportFixtures.csv(List.of(toForeign), false),
                "csv", 0, 0, 1);
        mockMvc.perform(authenticated(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/pilots/{id}/managers/{user}", foreign.pilot(), manager.userId()), admin))
                .andExpect(status().isOk());
        JsonNode revoked = snapshot(admin);
        mockMvc.perform(importRequest(manager.token(), FlightImportFixtures.csv(List.of(toForeign), false),
                "csv", validToken)).andExpect(status().isForbidden());
        assertEquals(revoked, snapshot(admin), "revoked authority is checked again at commit");

        var wrongOwner = new ArrayList<>(unmanaged);
        wrongOwner.set(0, UUID.randomUUID().toString());
        wrongOwner.set(4, managed.get(4)); // otherwise valid foreign model/pilot, foreign caller is ADMIN
        var wrongModel = new ArrayList<>(managed);
        wrongModel.set(3, key("models", foreign.model())); // otherwise valid pilot and batteries
        var duplicate = List.of(unmanaged, unmanaged);
        for (List<List<String>> rows : List.<List<List<String>>>of(List.of(wrongOwner), List.of(wrongModel), duplicate)) {
            byte[] invalid = FlightImportFixtures.csv(rows, false);
            JsonNode before = snapshot(admin);
            preview(admin, invalid, "csv").andExpect(status().isBadRequest());
            mockMvc.perform(importRequest(admin, invalid, "csv", "untrusted")).andExpect(status().isBadRequest());
            assertEquals(before, snapshot(admin), "invalid associations/duplicate keys write no data or audits");
        }
        var validFirst = new ArrayList<>(unmanaged);
        validFirst.set(8, "must never be partially applied");
        byte[] mixedInvalid = FlightImportFixtures.csv(List.of(validFirst, wrongOwner), false);
        JsonNode before = snapshot(admin);
        preview(admin, mixedInvalid, "csv").andExpect(status().isBadRequest());
        mockMvc.perform(importRequest(admin, mixedInvalid, "csv", "untrusted")).andExpect(status().isBadRequest());
        assertEquals(before, snapshot(admin));
    }

    @Test
    void unassociatedModelPreviewNamesResolvedModelAndActualPilotWithoutWrites() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        TestPilot owner = registerPilotAccount("association-owner");
        String ownerPilotName = "Association Owner Pilot";
        long ownerPilotId = create(owner.token(), "/api/pilots", Map.of("name", ownerPilotName));
        String modelName = "Association Owner Model";
        long modelId = create(owner.token(), "/api/models", Map.of("pilotId", ownerPilotId,
                "name", modelName, "buildDate", "2025-01-01", "status", "READY", "type", "PLANE"));
        String actualPilotName = "Association Actual Pilot";
        long actualPilotId = create(admin, "/api/pilots", Map.of("name", actualPilotName));
        long airfieldId = create(admin, "/api/airfields", Map.of("name", "Association Field",
                "latitude", 0, "longitude", 0));
        byte[] bytes = (HEADER + row(UUID.randomUUID().toString(), key("pilots", actualPilotId),
                key("airfields", airfieldId), key("models", modelId), "[]", "2026-04-01T10:00:00Z",
                "480", "1", "unassociated model error", "false", "SERIES",
                "Context Pilot Name", "Context Field Name", "Context Model Name", "[]"))
                .getBytes(StandardCharsets.UTF_8);
        JsonNode before = snapshot(admin);
        int flightsBefore = jdbcTemplate.queryForObject("select count(*) from flights", Integer.class);
        int auditsBefore = jdbcTemplate.queryForObject("select count(*) from audit_entries", Integer.class);
        preview(admin, bytes, "csv")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("The model \"" + modelName
                        + "\" is not associated with the selected actual pilot \"" + actualPilotName + "\""));
        assertEquals(before, snapshot(admin), "unassociated model preview writes no state");
        assertEquals(flightsBefore, jdbcTemplate.queryForObject("select count(*) from flights", Integer.class));
        assertEquals(auditsBefore, jdbcTemplate.queryForObject("select count(*) from audit_entries", Integer.class));
        assertEquals(ownerPilotId, jdbcTemplate.queryForObject(
                "select pilot_id from models where id = ?", Long.class, modelId),
                "the model stays associated only with the first pilot");
    }

    @Test
    void unassociatedBatteryPreviewNamesResolvedBatteryAndActualPilotWithoutWrites() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        TestPilot owner = registerPilotAccount("battery-association-owner");
        long ownerPilotId = create(owner.token(), "/api/pilots", Map.of("name", "Battery Owner Pilot"));
        String batteryName = "Association Owner Battery";
        long batteryId = create(owner.token(), "/api/batteries", Map.of("pilotId", ownerPilotId,
                "name", batteryName, "cellCount", 3, "capacity", 2200, "cRating", 45,
                "purchaseDate", "2025-01-01"));
        String actualPilotName = "Association Battery Actual Pilot";
        long actualPilotId = create(admin, "/api/pilots", Map.of("name", actualPilotName));
        long modelId = create(admin, "/api/models", Map.of("pilotId", actualPilotId,
                "name", "Association Battery Model", "buildDate", "2025-01-01",
                "status", "READY", "type", "PLANE"));
        long airfieldId = create(admin, "/api/airfields", Map.of("name", "Association Battery Field",
                "latitude", 0, "longitude", 0, "ownerPilotId", actualPilotId));
        byte[] bytes = (HEADER + row(UUID.randomUUID().toString(), key("pilots", actualPilotId),
                key("airfields", airfieldId), key("models", modelId),
                json(List.of(key("batteries", batteryId))), "2026-04-01T10:00:00Z",
                "480", "1", "unassociated battery error", "false", "SERIES",
                "Context Pilot Name", "Context Field Name", "Context Model Name",
                json(List.of("Context Battery Name"))))
                .getBytes(StandardCharsets.UTF_8);
        String expected = "The battery \"" + batteryName
                + "\" is not associated with the selected actual pilot \"" + actualPilotName + "\"";
        JsonNode before = snapshot(admin);
        int flightsBefore = jdbcTemplate.queryForObject("select count(*) from flights", Integer.class);
        int auditsBefore = jdbcTemplate.queryForObject("select count(*) from audit_entries", Integer.class);
        preview(admin, bytes, "csv")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(expected));
        assertEquals(before, snapshot(admin), "unassociated battery preview writes no state");
        assertEquals(flightsBefore, jdbcTemplate.queryForObject("select count(*) from flights", Integer.class));
        assertEquals(auditsBefore, jdbcTemplate.queryForObject("select count(*) from audit_entries", Integer.class));
        mockMvc.perform(importRequest(admin, bytes, "csv", "untrusted"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(expected));
        assertEquals(before, snapshot(admin), "unassociated battery import writes no state");
        assertEquals(flightsBefore, jdbcTemplate.queryForObject("select count(*) from flights", Integer.class));
        assertEquals(auditsBefore, jdbcTemplate.queryForObject("select count(*) from audit_entries", Integer.class));
    }

    @Test
    void multipleAssociationMismatchesAreCollectedAcrossRowsWithExactCombinedMessage() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        TestPilot owner = registerPilotAccount("multi-association-owner");
        long ownerPilotId = create(owner.token(), "/api/pilots", Map.of("name", "Multi Owner Pilot"));
        String unassociatedModelName = "Multi Unassociated Model";
        long unassociatedModelId = create(owner.token(), "/api/models", Map.of("pilotId", ownerPilotId,
                "name", unassociatedModelName, "buildDate", "2025-01-01", "status", "READY", "type", "PLANE"));
        String actualPilotName = "Multi Actual Pilot";
        long actualPilotId = create(admin, "/api/pilots", Map.of("name", actualPilotName));
        String associatedModelName = "Multi Associated Model";
        long associatedModelId = create(admin, "/api/models", Map.of("pilotId", actualPilotId,
                "name", associatedModelName, "buildDate", "2025-01-01", "status", "READY", "type", "PLANE"));
        long airfieldId = create(admin, "/api/airfields", Map.of("name", "Multi Association Field",
                "latitude", 0, "longitude", 0));
        String alphaBatteryName = "Alpha Repeated Battery";
        long alphaBatteryId = create(owner.token(), "/api/batteries", Map.of("pilotId", ownerPilotId,
                "name", alphaBatteryName, "cellCount", 3, "capacity", 2200, "cRating", 45,
                "purchaseDate", "2025-01-01"));
        String zuluBatteryName = "Zulu Row One Battery";
        long zuluBatteryId = create(owner.token(), "/api/batteries", Map.of("pilotId", ownerPilotId,
                "name", zuluBatteryName, "cellCount", 3, "capacity", 2200, "cRating", 45,
                "purchaseDate", "2025-01-01"));
        String bravoBatteryName = "Bravo Row Two Battery";
        long bravoBatteryId = create(owner.token(), "/api/batteries", Map.of("pilotId", ownerPilotId,
                "name", bravoBatteryName, "cellCount", 3, "capacity", 2200, "cRating", 45,
                "purchaseDate", "2025-01-01"));
        String retiredBatteryName = "Retired Row Three Battery";
        long retiredBatteryId = create(admin, "/api/batteries", Map.of("pilotId", actualPilotId,
                "name", retiredBatteryName, "cellCount", 3, "capacity", 2200, "cRating", 45,
                "purchaseDate", "2025-01-01"));
        mockMvc.perform(authenticated(post("/api/batteries/{id}/retire", retiredBatteryId), admin))
                .andExpect(status().isNoContent());
        // Battery keys are reversed from creation and name order: zulu (higher key) before alpha.
        List<String> rowOneBatteryKeys = List.of(key("batteries", zuluBatteryId),
                key("batteries", alphaBatteryId));
        byte[] bytes = (HEADER
                + row(UUID.randomUUID().toString(), key("pilots", actualPilotId), key("airfields", airfieldId),
                        key("models", associatedModelId), json(rowOneBatteryKeys), "2026-04-01T10:00:00Z",
                        "480", "1", "multi mismatch row one", "false", "SERIES",
                        "Context Row One Pilot", "Context Row One Field", "Context Row One Model",
                        json(List.of("Context Zulu Battery", "Context Alpha Battery")))
                + row(UUID.randomUUID().toString(), key("pilots", actualPilotId), key("airfields", airfieldId),
                        key("models", unassociatedModelId), json(List.of(key("batteries", bravoBatteryId))),
                        "2026-04-01T12:00:00Z", "480", "1", "multi mismatch row two", "false", "SERIES",
                        "Context Row Two Pilot", "Context Row Two Field", "Context Row Two Model",
                        json(List.of("Context Bravo Battery")))
                + row(UUID.randomUUID().toString(), key("pilots", actualPilotId), key("airfields", airfieldId),
                        key("models", associatedModelId),
                        json(List.of(key("batteries", alphaBatteryId), key("batteries", retiredBatteryId))),
                        "2026-04-01T14:00:00Z", "480", "1", "multi mismatch row three", "false", "SERIES",
                        "Context Row Three Pilot", "Context Row Three Field", "Context Row Three Model",
                        json(List.of("Context Alpha Battery", "Context Retired Battery"))))
                .getBytes(StandardCharsets.UTF_8);
        String batteryMismatchPrefix = "\" is not associated with the selected actual pilot \""
                + actualPilotName + "\"";
        String expected = "Flight import has 5 association errors: The battery \"" + zuluBatteryName
                + batteryMismatchPrefix + " (data row 1); The battery \"" + alphaBatteryName
                + batteryMismatchPrefix + " (data rows 1, 3); The model \"" + unassociatedModelName
                + "\" is not associated with the selected actual pilot \"" + actualPilotName
                + "\" (data row 2); The battery \"" + bravoBatteryName + batteryMismatchPrefix
                + " (data row 2); The battery \"" + retiredBatteryName
                + "\" is retired and cannot be used for flights (data row 3)";
        JsonNode before = snapshot(admin);
        int flightsBefore = jdbcTemplate.queryForObject("select count(*) from flights", Integer.class);
        int auditsBefore = jdbcTemplate.queryForObject("select count(*) from audit_entries", Integer.class);
        preview(admin, bytes, "csv")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(expected));
        assertEquals(before, snapshot(admin), "multiple association mismatches preview writes no state");
        assertEquals(flightsBefore, jdbcTemplate.queryForObject("select count(*) from flights", Integer.class));
        assertEquals(auditsBefore, jdbcTemplate.queryForObject("select count(*) from audit_entries", Integer.class));
        mockMvc.perform(importRequest(admin, bytes, "csv", "untrusted"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(expected));
        assertEquals(before, snapshot(admin), "multiple association mismatches import writes no state");
        assertEquals(flightsBefore, jdbcTemplate.queryForObject("select count(*) from flights", Integer.class));
        assertEquals(auditsBefore, jdbcTemplate.queryForObject("select count(*) from audit_entries", Integer.class));
    }

    @Test
    void singleAssociationMismatchAcrossRowsKeepsIndividualMessageWithoutPrefix() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        TestPilot owner = registerPilotAccount("single-mismatch-owner");
        long ownerPilotId = create(owner.token(), "/api/pilots", Map.of("name", "Single Owner Pilot"));
        String unassociatedModelName = "Single Unassociated Model";
        long unassociatedModelId = create(owner.token(), "/api/models", Map.of("pilotId", ownerPilotId,
                "name", unassociatedModelName, "buildDate", "2025-01-01", "status", "READY", "type", "PLANE"));
        String actualPilotName = "Single Actual Pilot";
        long actualPilotId = create(admin, "/api/pilots", Map.of("name", actualPilotName));
        long associatedModelId = create(admin, "/api/models", Map.of("pilotId", actualPilotId,
                "name", "Single Associated Model", "buildDate", "2025-01-01", "status", "READY", "type", "PLANE"));
        long airfieldId = create(admin, "/api/airfields", Map.of("name", "Single Mismatch Field",
                "latitude", 0, "longitude", 0));
        byte[] bytes = (HEADER
                + row(UUID.randomUUID().toString(), key("pilots", actualPilotId), key("airfields", airfieldId),
                        key("models", unassociatedModelId), "[]", "2026-05-01T10:00:00Z", "480", "1",
                        "single mismatch row one", "false", "SERIES", "Context Single Pilot One",
                        "Context Single Field One", "Context Single Model One", "[]")
                + row(UUID.randomUUID().toString(), key("pilots", actualPilotId), key("airfields", airfieldId),
                        key("models", unassociatedModelId), "[]", "2026-05-01T12:00:00Z", "480", "1",
                        "single mismatch row two", "false", "SERIES", "Context Single Pilot Two",
                        "Context Single Field Two", "Context Single Model Two", "[]")
                + row(UUID.randomUUID().toString(), key("pilots", actualPilotId), key("airfields", airfieldId),
                        key("models", associatedModelId), "[]", "2026-05-01T14:00:00Z", "480", "1",
                        "valid row three", "false", "SERIES", "Context Single Pilot Three",
                        "Context Single Field Three", "Context Single Model Three", "[]"))
                .getBytes(StandardCharsets.UTF_8);
        String expected = "The model \"" + unassociatedModelName
                + "\" is not associated with the selected actual pilot \"" + actualPilotName + "\"";
        JsonNode before = snapshot(admin);
        int flightsBefore = jdbcTemplate.queryForObject("select count(*) from flights", Integer.class);
        int auditsBefore = jdbcTemplate.queryForObject("select count(*) from audit_entries", Integer.class);
        preview(admin, bytes, "csv")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(expected));
        mockMvc.perform(importRequest(admin, bytes, "csv", "untrusted"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(expected));
        assertEquals(before, snapshot(admin), "single association mismatch writes no state");
        assertEquals(flightsBefore, jdbcTemplate.queryForObject("select count(*) from flights", Integer.class));
        assertEquals(auditsBefore, jdbcTemplate.queryForObject("select count(*) from audit_entries", Integer.class));
    }

    @Test
    void flightMergeHistoricalEdgesCanRemainWhileOtherAssociationsChange() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture fixture = fixture(admin);
        ImportFixture other = fixture(admin);
        List<String> original = cells(fixture, UUID.randomUUID().toString(), null, true);
        commit(admin, List.of(original), 1, 0, 0);
        mockMvc.perform(authenticated(post("/api/batteries/{id}/retire", fixture.firstBattery()), admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(authenticated(post("/api/models/{id}/pilots", fixture.model()), admin)
                        .content(json(Map.of("pilotId", other.pilot())))).andExpect(status().isOk());
        mockMvc.perform(authenticated(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/models/{id}/pilots/{pilot}", fixture.model(), fixture.pilot()), admin))
                .andExpect(status().isNoContent());
        JsonNode historical = snapshot(admin);
        commit(admin, List.of(original), 0, 0, 1);
        assertEquals(historical, snapshot(admin));
        // Removing the other battery leaves the old retired battery and old model edge unchanged.
        var changed = new ArrayList<>(original);
        changed.set(4, json(List.of(key("batteries", fixture.firstBattery()))));
        changed.set(14, json(List.of("First battery")));
        changed.set(8, "");
        changed.set(9, "false");
        commit(admin, List.of(changed), 0, 1, 0);
        long flight = jdbcTemplate.queryForObject("select id from flights where transfer_key = ?",
                Long.class, original.getFirst());
        assertEquals("", jdbcTemplate.queryForObject("select event from flights where id = ?", String.class, flight));
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from flight_batteries where flight_id = ?",
                Integer.class, flight));
        var newFlight = new ArrayList<>(changed);
        newFlight.set(0, UUID.randomUUID().toString());
        byte[] invalid = FlightImportFixtures.csv(List.of(newFlight), false);
        JsonNode before = snapshot(admin);
        preview(admin, invalid, "csv").andExpect(status().isBadRequest());
        assertEquals(before, snapshot(admin));
        // Restore only the model edge, isolating the new retired-battery prohibition.
        mockMvc.perform(authenticated(post("/api/models/{id}/pilots", fixture.model()), admin)
                        .content(json(Map.of("pilotId", fixture.pilot())))).andExpect(status().isOk());
        JsonNode retiredBefore = snapshot(admin);
        String retiredBatteryName = jdbcTemplate.queryForObject("select name from batteries where id = ?",
                String.class, fixture.firstBattery());
        String retiredMessage = "The battery \"" + retiredBatteryName
                + "\" is retired and cannot be used for flights";
        preview(admin, invalid, "csv").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(retiredMessage));
        mockMvc.perform(importRequest(admin, invalid, "csv", "untrusted")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(retiredMessage));
        assertEquals(retiredBefore, snapshot(admin));
    }

    @Test
    void sameModelOverlapsAreRejectedAcrossCsvXlsxMergeAndScopedReplaceAtomically() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        for (String format : List.of("csv", "xlsx")) {
            ImportFixture incomingPairFixture = fixture(admin);
            Instant pairStart = Instant.parse("2036-04-01T10:00:00Z");
            byte[] overlappingRows = file(format, List.of(
                    rowAt(incomingPairFixture, UUID.randomUUID().toString(), "incoming one", pairStart.toString(), false),
                    rowAt(incomingPairFixture, UUID.randomUUID().toString(), "incoming two",
                            pairStart.plusSeconds(60).toString(), false)));
            JsonNode beforePairPreview = snapshot(admin);
            preview(admin, overlappingRows, format).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.error").value("Conflict"));
            assertEquals(beforePairPreview, snapshot(admin), format + " preview checks incoming rows without writes");

            ImportFixture replacePairFixture = fixture(admin);
            Instant replacePairStart = Instant.parse("2036-04-06T10:00:00Z");
            byte[] replaceOverlappingRows = file(format, List.of(
                    rowAt(replacePairFixture, UUID.randomUUID().toString(), "replace incoming one",
                            replacePairStart.toString(), false),
                    rowAt(replacePairFixture, UUID.randomUUID().toString(), "replace incoming two",
                            replacePairStart.plusSeconds(60).toString(), false)));
            JsonNode beforeReplacePair = snapshot(admin);
            previewScoped(admin, replaceOverlappingRows, format, "replace",
                            List.of(key("pilots", replacePairFixture.pilot())), "2036-04-06", "2036-04-06")
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
            assertEquals(beforeReplacePair, snapshot(admin),
                    format + " scoped Replace rejects conflicts among incoming rows without writes");

            ImportFixture retainedFixture = fixture(admin);
            Instant retainedStart = Instant.parse("2036-04-02T10:00:00Z");
            createFlightAt(retainedFixture.owner().token(), retainedFixture, "retained overlap",
                    retainedStart.toString());
            byte[] retainedConflict = file(format, List.of(rowAt(retainedFixture,
                    UUID.randomUUID().toString(), "conflicts with retained", retainedStart.plusSeconds(60).toString(),
                    false)));
            JsonNode beforeRetainedPreview = snapshot(admin);
            preview(admin, retainedConflict, format).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409));
            assertEquals(beforeRetainedPreview, snapshot(admin),
                    format + " merge preview includes retained flights in overlap checks");

            ImportFixture outOfScopeFixture = fixture(admin);
            long otherPilot = create(admin, "/api/pilots", Map.of("name", "Out-of-scope pilot "
                    + UUID.randomUUID()));
            mockMvc.perform(authenticated(post("/api/models/{id}/pilots", outOfScopeFixture.model()), admin)
                            .content(json(Map.of("pilotId", otherPilot))))
                    .andExpect(status().isOk());
            Instant outOfScopeStart = Instant.parse("2036-04-07T10:00:00Z");
            mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(Map.of(
                            "pilotId", otherPilot, "airfieldId", outOfScopeFixture.field(),
                            "modelId", outOfScopeFixture.model(), "batteryIds", List.of(),
                            "takeoffAt", outOfScopeStart.toString(), "durationSeconds", 480,
                            "event", "retained out-of-scope flight"))))
                    .andExpect(status().isCreated());
            byte[] retainedOutsideScope = file(format, List.of(rowAt(outOfScopeFixture,
                    UUID.randomUUID().toString(), "conflicts with out-of-scope retained flight",
                    outOfScopeStart.plusSeconds(30).toString(), false)));
            JsonNode beforeOutOfScopeReplace = snapshot(admin);
            previewScoped(admin, retainedOutsideScope, format, "replace",
                            List.of(key("pilots", outOfScopeFixture.pilot())), "2036-04-07", "2036-04-07")
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
            assertEquals(beforeOutOfScopeReplace, snapshot(admin),
                    format + " scoped Replace retains and checks same-model flights outside its scope");

            ImportFixture replaceFixture = fixture(admin);
            Instant removedStart = Instant.parse("2036-04-03T10:00:00Z");
            long removedFlight = createFlightAt(replaceFixture.owner().token(), replaceFixture,
                    "removed by scoped replace", removedStart.toString());
            String pilotKey = key("pilots", replaceFixture.pilot());
            byte[] replacement = file(format, List.of(rowAt(replaceFixture, UUID.randomUUID().toString(),
                    "replacement after removal", removedStart.toString(), false)));
            JsonNode beforeReplacePreview = snapshot(admin);
            String replacePreview = previewScoped(admin, replacement, format, "replace", List.of(pilotKey),
                            "2036-04-03", "2036-04-03")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.flights.create").value(1))
                    .andExpect(jsonPath("$.flights.remove").value(1))
                    .andExpect(jsonPath("$.scope.pilotKeys.length()").value(1))
                    .andExpect(jsonPath("$.scope.pilotKeys[0]").value(pilotKey))
                    .andExpect(jsonPath("$.scope.fromDate").value("2036-04-03"))
                    .andExpect(jsonPath("$.scope.toDate").value("2036-04-03"))
                    .andReturn().getResponse().getContentAsString();
            assertEquals(beforeReplacePreview, snapshot(admin), format + " Replace preview is read-only");
            mockMvc.perform(scopedImportRequest(admin, replacement, format, "replace",
                            JsonPath.read(replacePreview, "$.previewToken"), List.of(pilotKey),
                            "2036-04-03", "2036-04-03", true))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.flights.create").value(1))
                    .andExpect(jsonPath("$.flights.remove").value(1));
            assertEquals(0, jdbcTemplate.queryForObject("select count(*) from flights where id = ?",
                    Integer.class, removedFlight));
            assertEquals(1, jdbcTemplate.queryForObject(
                    "select count(*) from flights where model_id = ? and takeoff_at = ?",
                    Integer.class, replaceFixture.model(), java.sql.Timestamp.from(removedStart)));

            ImportFixture commitFixture = fixture(admin);
            Instant commitStart = Instant.parse("2036-04-04T10:00:00Z");
            byte[] commitFile = file(format, List.of(rowAt(commitFixture, UUID.randomUUID().toString(),
                    "commit-time conflict incoming", commitStart.toString(), false)));
            JsonNode stateBeforePreview = snapshot(admin);
            String commitPreview = preview(admin, commitFile, format).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertEquals(stateBeforePreview, snapshot(admin), format + " preview has no side effects");
            long raceFlight = createFlightAt(commitFixture.owner().token(), commitFixture,
                    "inserted after preview", commitStart.toString());
            mockMvc.perform(authenticated(post("/api/flights/{id}/comments", raceFlight), admin)
                            .content(json(Map.of("text", "existing unrelated conflict history"))))
                    .andExpect(status().isCreated());
            JsonNode completeStateBeforeRejectedCommit = snapshot(admin);
            int raceAuditBefore = auditCount(raceFlight);
            mockMvc.perform(importRequest(admin, commitFile, format, JsonPath.read(commitPreview, "$.previewToken")))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409));
            assertEquals(completeStateBeforeRejectedCommit, snapshot(admin),
                    format + " commit-time conflict leaves flights, audits, cycles, and history unchanged");
            assertEquals(raceAuditBefore, auditCount(raceFlight));

            ImportFixture scopedFixture = fixture(admin);
            long outsidePilot = create(admin, "/api/pilots", Map.of("name", "Post-preview pilot "
                    + UUID.randomUUID()));
            mockMvc.perform(authenticated(post("/api/models/{id}/pilots", scopedFixture.model()), admin)
                            .content(json(Map.of("pilotId", outsidePilot))))
                    .andExpect(status().isOk());
            Instant scopedStart = Instant.parse("2036-04-09T10:00:00Z");
            String scopedPilotKey = key("pilots", scopedFixture.pilot());
            byte[] scopedFile = file(format, List.of(rowAt(scopedFixture, UUID.randomUUID().toString(),
                    "scoped post-preview conflict", scopedStart.toString(), false)));
            JsonNode beforeScopedPreview = snapshot(admin);
            String scopedPreview = previewScoped(admin, scopedFile, format, "replace", List.of(scopedPilotKey),
                            "2036-04-09", "2036-04-09").andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertEquals(beforeScopedPreview, snapshot(admin));
            String winnerBody = mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(Map.of(
                            "pilotId", outsidePilot, "airfieldId", scopedFixture.field(),
                            "modelId", scopedFixture.model(), "batteryIds", List.of(),
                            "takeoffAt", scopedStart.toString(), "durationSeconds", 480,
                            "event", "retained post-preview flight"))))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            long winnerId = ((Number) JsonPath.read(winnerBody, "$.id")).longValue();
            mockMvc.perform(authenticated(post("/api/flights/{id}/comments", winnerId), admin)
                            .content(json(Map.of("text", "retained post-preview history"))))
                    .andExpect(status().isCreated());
            JsonNode beforeScopedCommit = snapshot(admin);
            int winnerAudit = auditCount(winnerId);
            mockMvc.perform(scopedImportRequest(admin, scopedFile, format, "replace",
                            JsonPath.read(scopedPreview, "$.previewToken"), List.of(scopedPilotKey),
                            "2036-04-09", "2036-04-09", true))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("The aircraft model is already flying during this interval"));
            assertEquals(beforeScopedCommit, snapshot(admin), format + " scoped conflict changes no state");
            assertEquals(winnerAudit, auditCount(winnerId));
        }
    }

    @Test
    void transferCommitWaitingForCrudWriteSeesCommittedFlightState() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture fixture = fixture(admin);
        Instant takeoff = Instant.parse("2036-04-08T10:00:00Z");
        String flightKey = UUID.randomUUID().toString();
        byte[] source = FlightImportFixtures.csv(List.of(rowAt(fixture, flightKey, "racing transfer flight",
                takeoff.toString(), false)), false);
        JsonNode beforePreview = snapshot(admin);
        String preview = preview(admin, source, "csv").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String previewToken = JsonPath.read(preview, "$.previewToken");
        assertEquals(beforePreview, snapshot(admin), "valid transfer preview is read-only");

        CountDownLatch writeComplete = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);
        AtomicReference<Integer> writerSession = new AtomicReference<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<PublicWriteResult> created = executor.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        try {
                            writerSession.set(jdbcTemplate.queryForObject("select session_id()", Integer.class));
                            var response = mockMvc.perform(authenticated(post("/api/flights"), fixture.owner().token())
                                            .content(json(Map.of("pilotId", fixture.pilot(), "airfieldId", fixture.field(),
                                                    "modelId", fixture.model(), "batteryIds", List.of(),
                                                    "takeoffAt", takeoff.toString(), "durationSeconds", 480,
                                                    "event", "racing CRUD flight"))))
                                    .andReturn();
                            assertEquals(201, response.getResponse().getStatus());
                            writeComplete.countDown();
                            if (!releaseLock.await(30, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("Winning write was not released");
                            }
                            return new PublicWriteResult(response.getResponse().getStatus(),
                                    response.getResponse().getContentAsString());
                        } catch (Exception exception) {
                            throw new IllegalStateException(exception);
                        }
                    }));
            assertTrue(writeComplete.await(10, TimeUnit.SECONDS), "Public create wrote inside its open transaction");
            Future<PublicWriteResult> imported = executor.submit(() -> {
                var response = mockMvc.perform(importRequest(admin, source, "csv", previewToken)).andReturn();
                return new PublicWriteResult(response.getResponse().getStatus(),
                        response.getResponse().getContentAsString());
            });
            awaitH2LockWait(writerSession.get(), "transfer commit");
            releaseLock.countDown();
            PublicWriteResult createResult = created.get(30, TimeUnit.SECONDS);
            PublicWriteResult importResult = imported.get(30, TimeUnit.SECONDS);
            assertEquals(201, createResult.status());
            assertEquals(409, importResult.status());
            assertStandardConflict(importResult.body());
            assertEquals("The aircraft model is already flying during this interval",
                    objectMapper.readTree(importResult.body()).path("message").asText());

            JsonNode after = snapshot(admin);
            assertEquals(beforePreview.path("flights").size() + 1, after.path("flights").size());
            assertEquals(beforePreview.path("auditEntries").size() + 1, after.path("auditEntries").size(),
                    "Only the winning operation adds its flight audit");
            String persistedKey = key("flights", ((Number) JsonPath.read(createResult.body(), "$.id")).longValue());
            assertEquals(beforePreview, withoutCreatedFlightAndAudit(after, persistedKey),
                    "Losing write changes no flights, audits, comments, histories, or unrelated resources");
            assertEquals(1, jdbcTemplate.queryForObject("select count(*) from flights where model_id = ?",
                    Integer.class, fixture.model()));
        } finally {
            releaseLock.countDown();
            executor.shutdownNow();
        }
    }

    private void awaitH2LockWait(int writerSession, String operation) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            Integer waiting = jdbcTemplate.queryForObject(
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

    private JsonNode withoutCreatedFlightAndAudit(JsonNode snapshot, String flightKey) {
        com.fasterxml.jackson.databind.node.ObjectNode result = snapshot.deepCopy();
        for (String collection : List.of("flights", "auditEntries")) {
            com.fasterxml.jackson.databind.node.ArrayNode records =
                    (com.fasterxml.jackson.databind.node.ArrayNode) result.path(collection);
            for (int index = records.size() - 1; index >= 0; index--) {
                if (flightKey.equals(records.get(index).path("key").asText())
                        || flightKey.equals(records.get(index).path("targetKey").asText())) {
                    records.remove(index);
                }
            }
        }
        return result;
    }

    private void assertStandardConflict(String responseBody) throws Exception {
        JsonNode error = objectMapper.readTree(responseBody);
        assertTrue(error.path("timestamp").isTextual());
        assertEquals(409, error.path("status").intValue());
        assertEquals("Conflict", error.path("error").asText());
        assertTrue(error.path("message").isTextual());
        assertTrue(error.path("fieldErrors").isObject());
    }

    private record PublicWriteResult(int status, String body) {
    }

    private byte[] file(String format, List<List<String>> rows) throws Exception {
        return "csv".equals(format) ? FlightImportFixtures.csv(rows, false)
                : FlightImportFixtures.zip(FlightImportFixtures.workbook(rows, false));
    }

    @Test
    void scopedReplacementPreservesMatchedHistoryAndRemovedTargetsAcrossNumericIdReuseAndBackupRoundtrip()
            throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture first = fixture(admin);
        ImportFixture second = fixture(admin);
        ImportFixture unselected = fixture(admin);
        long matching = createFlightAt(first.owner().token(), first, "matching record", "2026-03-01T00:00:00Z");
        long matchingCommentId = ((Number) JsonPath.read(mockMvc.perform(authenticated(
                        post("/api/flights/{id}/comments", matching), admin)
                        .content(json(Map.of("text", "history for matched flight"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        JsonNode matchedCommentsBefore = publicHistory(admin, matching, "comments");
        JsonNode matchedAuditBefore = publicHistory(admin, matching, "audit");
        long matchingRecordedAuditId = jdbcTemplate.queryForObject(
                "select id from audit_entries where entity_type = 'FLIGHT' and entity_id = ? "
                        + "and action = 'FLIGHT_RECORDED'", Long.class, matching);
        assertTrue(hasRecord(matchedCommentsBefore, "id", matchingCommentId));
        assertTrue(hasRecord(matchedAuditBefore, "id", matchingRecordedAuditId));
        long removed = createFlightAt(second.owner().token(), second, "removed record", "2026-03-15T12:00:00Z");
        long beforeRange = createFlightAt(first.owner().token(), first, "before range", "2026-02-28T23:50:00Z");
        long endBoundary = createFlightAt(second.owner().token(), second, "inclusive end", "2026-03-31T23:59:59Z");
        long afterRange = createFlightAt(first.owner().token(), first, "after range", "2026-04-01T00:00:00Z");
        long unselectedFlight = createFlightAt(unselected.owner().token(), unselected,
                "unselected control", "2026-03-10T12:00:00Z");
        long commentId = ((Number) JsonPath.read(mockMvc.perform(authenticated(
                        post("/api/flights/{id}/comments", removed), admin)
                        .content(json(Map.of("text", "history for removed flight"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        String removedKey = key("flights", removed);
        String matchingKey = key("flights", matching);
        String selectedFirstKey = key("pilots", first.pilot());
        String selectedSecondKey = key("pilots", second.pilot());
        List<String> retainedEndBoundary = rowAt(second, key("flights", endBoundary),
                "inclusive end", "2026-03-31T23:59:59Z", false);
        retainedEndBoundary.set(10, "");
        byte[] replacement = FlightImportFixtures.csv(List.of(
                rowAt(first, matchingKey, "corrected match", "2026-03-01T00:00:00Z"),
                retainedEndBoundary,
                rowAt(second, UUID.randomUUID().toString(), "new boundary flight", "2026-03-31T23:50:00Z")), false);
        JsonNode beforePreview = snapshot(admin);
        byte[] movedOutOfScopeMatch = FlightImportFixtures.csv(List.of(rowAt(first,
                key("flights", beforeRange), "attempted out-of-scope match", "2026-03-02T00:00:00Z")), false);
        byte[] incomingOutsideDates = FlightImportFixtures.csv(List.of(rowAt(first,
                UUID.randomUUID().toString(), "attempted out-of-scope new row", "2026-02-28T23:59:59Z")), false);
        JsonNode beforeMovedOutOfScopeMatch = snapshot(admin);
        previewReplace(admin, movedOutOfScopeMatch, List.of(selectedFirstKey, selectedSecondKey),
                "2026-03-01", "2026-03-31").andExpect(status().isBadRequest());
        assertEquals(beforeMovedOutOfScopeMatch, snapshot(admin), "out-of-scope matched row writes no state");
        JsonNode beforeIncomingOutsideDates = snapshot(admin);
        previewReplace(admin, incomingOutsideDates, List.of(selectedFirstKey, selectedSecondKey),
                "2026-03-01", "2026-03-31").andExpect(status().isBadRequest());
        assertEquals(beforeIncomingOutsideDates, snapshot(admin), "out-of-scope incoming row writes no state");
        String preview = previewReplace(admin, replacement, List.of(selectedFirstKey, selectedSecondKey),
                "2026-03-01", "2026-03-31").andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("replace"))
                .andExpect(jsonPath("$.scope.pilotKeys.length()").value(2))
                .andExpect(jsonPath("$.flights.create").value(1))
                .andExpect(jsonPath("$.flights.update").value(1))
                .andExpect(jsonPath("$.flights.noOp").value(1))
                .andExpect(jsonPath("$.flights.remove").value(1))
                .andReturn().getResponse().getContentAsString();
        assertEquals(beforePreview, snapshot(admin), "replacement preview is read-only");
        String previewToken = JsonPath.read(preview, "$.previewToken");
        JsonNode beforeMissingConfirmation = snapshot(admin);
        mockMvc.perform(replaceRequest(admin, replacement, previewToken,
                        List.of(selectedFirstKey, selectedSecondKey), "2026-03-01", "2026-03-31", false))
                .andExpect(status().isBadRequest());
        assertEquals(beforeMissingConfirmation, snapshot(admin), "missing separate confirmation writes nothing");

        mockMvc.perform(replaceRequest(admin, replacement, previewToken,
                        List.of(selectedFirstKey, selectedSecondKey), "2026-03-01", "2026-03-31", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.create").value(1))
                .andExpect(jsonPath("$.flights.update").value(1))
                .andExpect(jsonPath("$.flights.noOp").value(1))
                .andExpect(jsonPath("$.flights.remove").value(1));
        mockMvc.perform(get("/api/flights/{id}", matching).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.event").value("corrected match"));
        assertEquals("2026-02-28T23:50:00Z", takeoff(admin, beforeRange));
        assertEquals("2026-04-01T00:00:00Z", takeoff(admin, afterRange));
        assertEquals("2026-03-31T23:59:59Z", takeoff(admin, endBoundary));
        assertEquals("2026-03-10T12:00:00Z", takeoff(admin, unselectedFlight));
        assertEquals(0, jdbcTemplate.queryForObject("select count(*) from flights where id = ?", Integer.class, removed));
        assertEquals(1, jdbcTemplate.queryForObject("select cycles from batteries where id = ?",
                Integer.class, first.firstBattery()));
        assertEquals(1, jdbcTemplate.queryForObject("select cycles from batteries where id = ?",
                Integer.class, second.firstBattery()));
        assertEquals(removedKey, jdbcTemplate.queryForObject(
                "select historical_target_key from comments where id = ?", String.class, commentId));
        assertEquals(removedKey, jdbcTemplate.queryForObject(
                "select historical_target_key from audit_entries where entity_type = 'FLIGHT' and entity_id = ? "
                        + "and action = 'FLIGHT_REMOVED'", String.class, removed));
        long originalRemovalAuditId = jdbcTemplate.queryForObject(
                "select id from audit_entries where entity_type = 'FLIGHT' and entity_id = ? "
                        + "and action = 'FLIGHT_REMOVED' order by id desc limit 1", Long.class, removed);
        JsonNode matchedCommentsAfter = publicHistory(admin, matching, "comments");
        JsonNode matchedAuditAfter = publicHistory(admin, matching, "audit");
        assertTrue(hasRecord(matchedCommentsAfter, "id", matchingCommentId));
        assertTrue(hasRecord(matchedCommentsAfter, "text", "history for matched flight"));
        assertTrue(hasRecord(matchedAuditAfter, "id", matchingRecordedAuditId));
        assertTrue(hasRecord(matchedAuditAfter, "action", "FLIGHT_CORRECTED"));
        JsonNode exported = snapshot(admin);
        assertTrue(java.util.stream.StreamSupport.stream(exported.path("comments").spliterator(), false)
                .anyMatch(comment -> comment.path("targetType").asText().equals("FLIGHT")
                        && comment.path("targetKey").asText().equals(matchingKey)
                        && comment.path("text").asText().equals("history for matched flight")));
        assertTrue(java.util.stream.StreamSupport.stream(exported.path("auditEntries").spliterator(), false)
                .anyMatch(audit -> audit.path("targetType").asText().equals("FLIGHT")
                        && audit.path("targetKey").asText().equals(matchingKey)
                        && audit.path("action").asText().equals("FLIGHT_RECORDED")));
        assertTrue(java.util.stream.StreamSupport.stream(exported.path("historicalTargets").spliterator(), false)
                .anyMatch(target -> target.path("type").asText().equals("FLIGHT")
                        && target.path("key").asText().equals(removedKey)
                        && target.path("removed").isBoolean() && target.path("removed").asBoolean()));
        assertTrue(java.util.stream.StreamSupport.stream(exported.path("comments").spliterator(), false)
                .anyMatch(comment -> comment.path("targetType").asText().equals("FLIGHT")
                        && comment.path("targetKey").asText().equals(removedKey)));
        assertTrue(java.util.stream.StreamSupport.stream(exported.path("auditEntries").spliterator(), false)
                .anyMatch(audit -> audit.path("targetType").asText().equals("FLIGHT")
                        && audit.path("targetKey").asText().equals(removedKey)
                        && audit.path("action").asText().equals("FLIGHT_REMOVED")));

        long allocatedFlight = createFlightAt(first.owner().token(), first,
                "synthetic numeric-ID reuse", "2026-03-10T11:00:00Z");
        jdbcTemplate.update("update flights set id = ? where id = ?", removed, allocatedFlight);
        jdbcTemplate.update("update audit_entries set entity_id = ? where entity_type = 'FLIGHT' and entity_id = ?",
                removed, allocatedFlight);
        long laterFlight = removed;
        String laterKey = key("flights", laterFlight);
        assertNotEquals(removedKey, laterKey, "reused numeric IDs identify a different stable flight");
        long laterCommentId = ((Number) JsonPath.read(mockMvc.perform(authenticated(
                        post("/api/flights/{id}/comments", laterFlight), admin)
                        .content(json(Map.of("text", "history for reused numeric ID"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        long laterRecordAuditId = jdbcTemplate.queryForObject(
                "select id from audit_entries where entity_type = 'FLIGHT' and entity_id = ? "
                        + "and action = 'FLIGHT_RECORDED' order by id desc limit 1", Long.class, laterFlight);
        long laterCommentAuditId = jdbcTemplate.queryForObject(
                "select id from audit_entries where entity_type = 'FLIGHT' and entity_id = ? "
                        + "and action = 'COMMENT_ADDED' order by id desc limit 1", Long.class, laterFlight);
        JsonNode reusedComments = publicHistory(admin, laterFlight, "comments");
        JsonNode reusedAudit = publicHistory(admin, laterFlight, "audit");
        assertEquals(1, reusedComments.path("content").size());
        assertTrue(hasRecord(reusedComments, "id", laterCommentId));
        assertTrue(hasRecord(reusedAudit, "id", laterRecordAuditId));
        assertTrue(hasRecord(reusedAudit, "id", laterCommentAuditId));
        assertEquals(2, reusedAudit.path("content").size(), "only current stable-target audit rows are visible");
        assertTrue(reusedAudit.path("content").findValuesAsText("action").stream()
                .noneMatch("FLIGHT_REMOVED"::equals), "history for the removed stable target is not live history");

        String clearPreview = previewReplace(first.owner().token(), HEADER.getBytes(StandardCharsets.UTF_8),
                List.of(selectedFirstKey), "2026-03-10", "2026-03-10")
                .andExpect(status().isOk()).andExpect(jsonPath("$.flights.remove").value(1))
                .andReturn().getResponse().getContentAsString();
        String clearToken = JsonPath.read(clearPreview, "$.previewToken");
        mockMvc.perform(replaceRequest(first.owner().token(), HEADER.getBytes(StandardCharsets.UTF_8), clearToken,
                        List.of(selectedFirstKey), "2026-03-10", "2026-03-10", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.flights.remove").value(1));
        long laterRemovalAuditId = jdbcTemplate.queryForObject(
                "select id from audit_entries where entity_type = 'FLIGHT' and entity_id = ? "
                        + "and action = 'FLIGHT_REMOVED' order by id desc limit 1", Long.class, laterFlight);
        assertEquals(removedKey, jdbcTemplate.queryForObject(
                "select historical_target_key from comments where id = ?", String.class, commentId));
        assertEquals(laterKey, jdbcTemplate.queryForObject(
                "select historical_target_key from comments where id = ?", String.class, laterCommentId));
        assertEquals(removedKey, jdbcTemplate.queryForObject(
                "select historical_target_key from audit_entries where id = ?", String.class, originalRemovalAuditId));
        assertEquals(laterKey, jdbcTemplate.queryForObject(
                "select historical_target_key from audit_entries where id = ?", String.class, laterRecordAuditId));
        assertEquals(laterKey, jdbcTemplate.queryForObject(
                "select historical_target_key from audit_entries where id = ?", String.class, laterCommentAuditId));
        assertEquals(laterKey, jdbcTemplate.queryForObject(
                "select historical_target_key from audit_entries where id = ?", String.class, laterRemovalAuditId));
        byte[] completeJson = mockMvc.perform(get("/api/data-transfers/backup")
                        .header("Authorization", bearer(admin))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        JsonNode collisionExport = objectMapper.readTree(completeJson);
        assertTrue(hasTarget(collisionExport.path("historicalTargets"), removedKey));
        assertTrue(hasTarget(collisionExport.path("historicalTargets"), laterKey));
        String backupPreview = mockMvc.perform(multipart("/api/data-transfers/backup/preview")
                        .file(new MockMultipartFile("file", "snapshot.json", MediaType.APPLICATION_JSON_VALUE, completeJson))
                        .param("mode", "merge").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String backupToken = JsonPath.read(backupPreview, "$.previewToken");
        mockMvc.perform(multipart("/api/data-transfers/backup/import")
                        .file(new MockMultipartFile("file", "snapshot.json", MediaType.APPLICATION_JSON_VALUE, completeJson))
                        .param("mode", "merge").param("previewToken", backupToken)
                        .header("Authorization", bearer(admin))).andExpect(status().isOk());
        JsonNode afterRoundtrip = snapshot(admin);
        assertEquals(collisionExport, afterRoundtrip, "the complete exported snapshot survives its merge round trip");
        assertEquals(collisionExport.get("historicalTargets"), afterRoundtrip.get("historicalTargets"));
        assertTrue(java.util.stream.StreamSupport.stream(afterRoundtrip.path("comments").spliterator(), false)
                .anyMatch(comment -> comment.path("targetKey").asText().equals(removedKey)));
        assertTrue(java.util.stream.StreamSupport.stream(afterRoundtrip.path("comments").spliterator(), false)
                .anyMatch(comment -> comment.path("targetKey").asText().equals(laterKey)));
        assertTrue(java.util.stream.StreamSupport.stream(afterRoundtrip.path("auditEntries").spliterator(), false)
                .anyMatch(audit -> audit.path("targetKey").asText().equals(removedKey)
                        && audit.path("action").asText().equals("FLIGHT_REMOVED")));
        assertTrue(java.util.stream.StreamSupport.stream(afterRoundtrip.path("auditEntries").spliterator(), false)
                .anyMatch(audit -> audit.path("targetKey").asText().equals(laterKey)
                        && audit.path("action").asText().equals("FLIGHT_REMOVED")));
        assertTrue(hasRecord(publicHistory(admin, matching, "comments"), "id", matchingCommentId));
        JsonNode matchedAuditAfterRoundtrip = publicHistory(admin, matching, "audit");
        assertTrue(hasRecord(matchedAuditAfterRoundtrip, "action", "FLIGHT_RECORDED"));
        assertTrue(hasRecord(matchedAuditAfterRoundtrip, "action", "FLIGHT_CORRECTED"));
        assertTrue(java.util.stream.StreamSupport.stream(afterRoundtrip.path("comments").spliterator(), false)
                .anyMatch(comment -> comment.path("targetType").asText().equals("FLIGHT")
                        && comment.path("targetKey").asText().equals(matchingKey)
                        && comment.path("text").asText().equals("history for matched flight")));
        assertTrue(java.util.stream.StreamSupport.stream(afterRoundtrip.path("auditEntries").spliterator(), false)
                .anyMatch(audit -> audit.path("targetType").asText().equals("FLIGHT")
                        && audit.path("targetKey").asText().equals(matchingKey)
                        && audit.path("action").asText().equals("FLIGHT_RECORDED")));
        assertEquals(0, jdbcTemplate.queryForObject("select count(*) from flights where id = ?", Integer.class, laterFlight));
    }

    @Test
    void managedPilotCanReplaceAcrossTwoManagedPilotsIncludingFlightsCreatedByOtherUsers() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture first = fixture(admin);
        ImportFixture second = fixture(admin);
        ImportFixture unselected = fixture(admin);
        TestPilot manager = registerPilotAccount("multi-replace-manager");
        manage(admin, first.pilot(), manager.userId());
        manage(admin, second.pilot(), manager.userId());
        long firstMatch = createFlightAt(first.owner().token(), first, "first creator flight",
                "2026-03-10T10:00:00Z");
        long firstRemoval = createFlightAt(first.owner().token(), first, "first removal control",
                "2026-03-10T11:00:00Z");
        long secondMatch = createFlightAt(second.owner().token(), second, "second creator flight",
                "2026-03-10T12:00:00Z");
        long unselectedFlight = createFlightAt(unselected.owner().token(), unselected, "unselected control",
                "2026-03-10T13:00:00Z");
        assertNotEquals(first.owner().userId(), manager.userId());
        assertNotEquals(second.owner().userId(), manager.userId());
        JsonNode unselectedBefore = flight(admin, unselectedFlight);
        JsonNode unselectedCommentsBefore = publicHistory(admin, unselectedFlight, "comments");
        JsonNode unselectedAuditBefore = publicHistory(admin, unselectedFlight, "audit");

        String firstKey = key("flights", firstMatch);
        String secondKey = key("flights", secondMatch);
        String newKey = UUID.randomUUID().toString();
        List<String> firstUpdate = rowAt(first, firstKey, "first managed replacement", "2026-03-10T10:00:00Z", false);
        List<String> secondUpdate = rowAt(second, secondKey, "second managed replacement", "2026-03-10T12:00:00Z", false);
        List<String> newFlight = rowAt(second, newKey, "new managed replacement", "2026-03-10T14:00:00Z", false);
        byte[] replacement = FlightImportFixtures.csv(List.of(firstUpdate, secondUpdate, newFlight), false);
        List<String> selectedPilots = List.of(key("pilots", first.pilot()), key("pilots", second.pilot()));
        JsonNode beforePreview = snapshot(admin);
        String preview = previewReplace(manager.token(), replacement, selectedPilots,
                "2026-03-10", "2026-03-10").andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.create").value(1))
                .andExpect(jsonPath("$.flights.update").value(2))
                .andExpect(jsonPath("$.flights.remove").value(1))
                .andReturn().getResponse().getContentAsString();
        assertEquals(beforePreview, snapshot(admin), "multi-pilot replacement preview is read-only");
        String token = JsonPath.read(preview, "$.previewToken");
        mockMvc.perform(replaceRequest(manager.token(), replacement, token, selectedPilots,
                        "2026-03-10", "2026-03-10", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.create").value(1))
                .andExpect(jsonPath("$.flights.update").value(2))
                .andExpect(jsonPath("$.flights.remove").value(1));

        mockMvc.perform(get("/api/flights/{id}", firstMatch).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(firstMatch))
                .andExpect(jsonPath("$.event").value("first managed replacement"));
        mockMvc.perform(get("/api/flights/{id}", secondMatch).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(secondMatch))
                .andExpect(jsonPath("$.event").value("second managed replacement"));
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from flights where id = ?", Integer.class, firstRemoval));
        long newFlightId = jdbcTemplate.queryForObject(
                "select id from flights where transfer_key = ?", Long.class, newKey);
        assertTrue(newFlightId > 0);
        assertEquals("new managed replacement", flight(admin, newFlightId).path("event").textValue());
        assertEquals(unselectedBefore, flight(admin, unselectedFlight));
        assertEquals(unselectedCommentsBefore, publicHistory(admin, unselectedFlight, "comments"));
        assertEquals(unselectedAuditBefore, publicHistory(admin, unselectedFlight, "audit"));
        assertEquals(first.owner().username(), jdbcTemplate.queryForObject(
                "select actor_username from audit_entries where entity_type = 'FLIGHT' and entity_id = ? "
                        + "and action = 'FLIGHT_RECORDED' order by id limit 1", String.class, firstMatch));
        assertEquals(second.owner().username(), jdbcTemplate.queryForObject(
                "select actor_username from audit_entries where entity_type = 'FLIGHT' and entity_id = ? "
                        + "and action = 'FLIGHT_RECORDED' order by id limit 1", String.class, secondMatch));
    }

    @Test
    void scopedReplacementPreviewTokensRejectIndependentModeDateAndFormatChangesAtomically() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture fixture = fixture(admin);
        TestPilot manager = registerPilotAccount("binding-replace-manager");
        manage(admin, fixture.pilot(), manager.userId());
        createFlightAt(fixture.owner().token(), fixture, "token binding control", "2026-03-10T12:00:00Z");
        List<String> pilots = List.of(key("pilots", fixture.pilot()));
        byte[] csvHeaderOnly = FlightImportFixtures.csv(List.of(), false);
        byte[] xlsxHeaderOnly = FlightImportFixtures.zip(FlightImportFixtures.workbook(List.of(), true));

        String datePreview = previewScoped(manager.token(), csvHeaderOnly, "csv", "replace", pilots,
                "2026-03-01", "2026-03-31").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String dateToken = JsonPath.read(datePreview, "$.previewToken");
        JsonNode beforeDateMismatch = snapshot(admin);
        mockMvc.perform(scopedImportRequest(manager.token(), csvHeaderOnly, "csv", "replace", dateToken, pilots,
                        "2026-03-02", "2026-03-31", true))
                .andExpect(status().isConflict());
        assertEquals(beforeDateMismatch, snapshot(admin), "date-only preview mismatch makes no writes");

        String modePreview = previewScoped(manager.token(), csvHeaderOnly, "csv", "replace", pilots,
                "2026-03-01", "2026-03-31").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String modeToken = JsonPath.read(modePreview, "$.previewToken");
        JsonNode beforeModeMismatch = snapshot(admin);
        mockMvc.perform(scopedImportRequest(manager.token(), csvHeaderOnly, "csv", "merge", modeToken, pilots,
                        "2026-03-01", "2026-03-31", true))
                .andExpect(status().isConflict());
        assertEquals(beforeModeMismatch, snapshot(admin), "mode-only preview mismatch makes no writes");

        String formatPreview = previewScoped(manager.token(), csvHeaderOnly, "csv", "replace", pilots,
                "2026-03-01", "2026-03-31").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String formatToken = JsonPath.read(formatPreview, "$.previewToken");
        JsonNode beforeFormatMismatch = snapshot(admin);
        mockMvc.perform(scopedImportRequest(manager.token(), xlsxHeaderOnly, "xlsx", "replace", formatToken, pilots,
                        "2026-03-01", "2026-03-31", true))
                .andExpect(status().isConflict());
        assertEquals(beforeFormatMismatch, snapshot(admin), "valid format-only mismatch makes no writes");
    }

    @Test
    void scopedReplacementEnforcesRolesScopeTokenBindingAndAtomicity() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture managed = fixture(admin);
        ImportFixture foreign = fixture(admin);
        TestPilot manager = registerPilotAccount("replace-manager");
        manage(admin, managed.pilot(), manager.userId());
        long foreignFlight = createFlightAt(foreign.owner().token(), foreign,
                "foreign selected-pilot control", "2026-03-10T12:00:00Z");
        long managedFlight = createFlightAt(managed.owner().token(), managed,
                "managed by another creator", "2026-03-10T12:00:00Z");
        String managedFlightKey = key("flights", managedFlight);
        String managedKey = key("pilots", managed.pilot());
        String foreignKey = key("pilots", foreign.pilot());
        byte[] headerOnly = HEADER.getBytes(StandardCharsets.UTF_8);
        JsonNode before = snapshot(admin);
        JsonNode beforeMissingScope = snapshot(admin);
        previewReplace(admin, headerOnly, List.of(), null, null).andExpect(status().isBadRequest());
        assertEquals(beforeMissingScope, snapshot(admin), "missing selected scope writes no state");
        JsonNode beforeForeignSelectedPilot = snapshot(admin);
        previewReplace(manager.token(), headerOnly, List.of(managedKey, foreignKey), null, null)
                .andExpect(status().isForbidden());
        assertEquals(beforeForeignSelectedPilot, snapshot(admin), "foreign selected pilot denial writes no state");
        JsonNode beforeUnauthenticatedPreview = snapshot(admin);
        previewReplace(null, headerOnly, List.of(managedKey), null, null).andExpect(status().isUnauthorized());
        assertEquals(beforeUnauthenticatedPreview, snapshot(admin), "unauthenticated preview writes no state");
        String managerPreview = previewReplace(manager.token(), headerOnly, List.of(managedKey), null, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.flights.remove").value(1))
                .andReturn().getResponse().getContentAsString();
        String managerToken = JsonPath.read(managerPreview, "$.previewToken");
        mockMvc.perform(replaceRequest(manager.token(), headerOnly, managerToken, List.of(managedKey),
                        null, null, true)).andExpect(status().isOk());
        assertEquals(0, jdbcTemplate.queryForObject("select count(*) from flights where id = ?", Integer.class, managedFlight));
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from flights where pilot_id = ?",
                Integer.class, foreign.pilot()));
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from flights where id = ?",
                Integer.class, foreignFlight));

        byte[] foreignOldPilotRow = FlightImportFixtures.csv(List.of(
                cells(managed, key("flights", foreignFlight), "reassign foreign flight", false)), false);
        JsonNode beforeForeignOldPilot = snapshot(admin);
        previewReplace(manager.token(), foreignOldPilotRow, List.of(managedKey), null, null)
                .andExpect(status().isForbidden());
        assertEquals(beforeForeignOldPilot, snapshot(admin), "foreign old-pilot authority is checked atomically");

        byte[] foreignNewPilotRow = FlightImportFixtures.csv(List.of(
                cells(foreign, managedFlightKey, "reassign to foreign pilot", false)), false);
        JsonNode beforeForeignNewPilot = snapshot(admin);
        previewReplace(manager.token(), foreignNewPilotRow, List.of(managedKey), null, null)
                .andExpect(status().isForbidden());
        assertEquals(beforeForeignNewPilot, snapshot(admin), "foreign new-pilot authority is checked atomically");

        long reauthorizationFlight = createFlightAt(managed.owner().token(), managed,
                "manager authority is revoked after preview", "2026-03-11T12:00:00Z");
        String reauthorizationPreview = previewReplace(manager.token(), headerOnly, List.of(managedKey), null, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String reauthorizationToken = JsonPath.read(reauthorizationPreview, "$.previewToken");
        mockMvc.perform(authenticated(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/pilots/{id}/managers/{user}", managed.pilot(), manager.userId()), admin))
                .andExpect(status().isOk());
        JsonNode beforeRevokedCommit = snapshot(admin);
        mockMvc.perform(replaceRequest(manager.token(), headerOnly, reauthorizationToken,
                        List.of(managedKey), null, null, true)).andExpect(status().isForbidden());
        assertEquals(beforeRevokedCommit, snapshot(admin), "revoked authority is rechecked without partial changes");
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from flights where id = ?",
                Integer.class, reauthorizationFlight));

        TestPilot viewer = registerPilotAccount("replace-viewer");
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", viewer.userId()), admin)
                        .content(json(Map.of("role", "VIEWER")))).andExpect(status().isOk());
        String viewerToken = login(viewer.username(), "PilotPassword123!");
        JsonNode beforeViewerDenied = snapshot(admin);
        previewReplace(viewerToken, headerOnly, List.of(managedKey), null, null).andExpect(status().isForbidden());
        assertEquals(beforeViewerDenied, snapshot(admin), "VIEWER preview denial writes no state");
        JsonNode beforeInvalidDateScope = snapshot(admin);
        previewReplace(admin, headerOnly, List.of(managedKey), "2026-04-01", "2026-03-01")
                .andExpect(status().isBadRequest());
        assertEquals(beforeInvalidDateScope, snapshot(admin), "invalid date scope writes no state");
        byte[] foreignActualPilot = FlightImportFixtures.csv(List.of(cells(foreign, key("flights", foreignFlight),
                "foreign pilot row", false)), false);
        JsonNode beforeForeignActualPilot = snapshot(admin);
        previewReplace(manager.token(), foreignActualPilot, List.of(managedKey), null, null)
                .andExpect(status().isForbidden());
        assertEquals(beforeForeignActualPilot, snapshot(admin), "foreign actual-pilot row denial writes no state");

        String fileMismatchPreview = previewReplace(admin, headerOnly, List.of(managedKey), null, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String fileMismatchToken = JsonPath.read(fileMismatchPreview, "$.previewToken");
        byte[] changedFile = FlightImportFixtures.csv(List.of(cells(managed,
                UUID.randomUUID().toString(), "changed after preview", false)), false);
        JsonNode beforeFileMismatch = snapshot(admin);
        mockMvc.perform(replaceRequest(admin, changedFile, fileMismatchToken,
                        List.of(managedKey), null, null, true))
                .andExpect(status().isConflict());
        assertEquals(beforeFileMismatch, snapshot(admin), "stale file mismatch writes no state");

        String scopeMismatchPreview = previewReplace(admin, headerOnly, List.of(managedKey), null, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String scopeMismatchToken = JsonPath.read(scopeMismatchPreview, "$.previewToken");
        JsonNode beforeScopeMismatch = snapshot(admin);
        mockMvc.perform(replaceRequest(admin, headerOnly, scopeMismatchToken, List.of(foreignKey),
                        null, null, true))
                .andExpect(status().isConflict());
        assertEquals(beforeScopeMismatch, snapshot(admin), "changed selected-pilot scope writes no state");

        String stateMismatchPreview = previewReplace(admin, headerOnly, List.of(managedKey), null, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String stale = JsonPath.read(stateMismatchPreview, "$.previewToken");
        long stateChange = createFlightAt(managed.owner().token(), managed,
                "state changed after preview", "2026-05-01T12:00:00Z");
        JsonNode beforeStaleCommit = snapshot(admin);
        mockMvc.perform(replaceRequest(admin, headerOnly, stale, List.of(managedKey), null, null, true))
                .andExpect(status().isConflict());
        assertEquals(beforeStaleCommit, snapshot(admin));
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from flights where id = ?",
                Integer.class, stateChange));
        assertNotEquals(before, beforeStaleCommit);
    }

    @Test
    void removedSelectedPilotBetweenPreviewAndCommitIsStaleAndAtomic() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        long pilotId = create(admin, "/api/pilots", Map.of("name", "Removed selected pilot"));
        String pilotKey = key("pilots", pilotId);
        byte[] headerOnly = HEADER.getBytes(StandardCharsets.UTF_8);
        String preview = previewReplace(admin, headerOnly, List.of(pilotKey), null, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String previewToken = JsonPath.read(preview, "$.previewToken");

        jdbcTemplate.update("delete from audit_entries where entity_type = 'PILOT' and entity_id = ?", pilotId);
        jdbcTemplate.update("delete from pilots where id = ?", pilotId);

        JsonNode beforeCommit = snapshot(admin);
        assertTrue(beforeCommit.path("pilots").findValuesAsText("key").stream().noneMatch(pilotKey::equals),
                "selected pilot stable key is absent before the stale commit request");
        mockMvc.perform(replaceRequest(admin, headerOnly, previewToken, List.of(pilotKey), null, null, true))
                .andExpect(status().isConflict());
        assertEquals(beforeCommit, snapshot(admin),
                "removed selected pilot makes the preview stale without changing any backup state");
    }

    @Test
    void batteryPilotAssociationChangesInvalidateFlightImportPreviewState() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        long pilotId = create(admin, "/api/pilots", Map.of("name", "Association hash pilot"));
        long secondPilot = create(admin, "/api/pilots", Map.of("name", "Association hash second"));
        long batteryId = create(admin, "/api/batteries", Map.of("pilotId", pilotId,
                "name", "Association hash battery", "cellCount", 2, "capacity", 2000, "cRating", 20));
        String pilotKey = key("pilots", pilotId);
        byte[] headerOnly = HEADER.getBytes(StandardCharsets.UTF_8);

        String addedPreview = previewReplace(admin, headerOnly, List.of(pilotKey), null, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String addedToken = JsonPath.read(addedPreview, "$.previewToken");
        mockMvc.perform(authenticated(post("/api/batteries/{id}/pilots", batteryId), admin)
                        .content(json(Map.of("pilotId", secondPilot))))
                .andExpect(status().isOk());
        mockMvc.perform(replaceRequest(admin, headerOnly, addedToken, List.of(pilotKey), null, null, true))
                .andExpect(status().isConflict());

        String removedPreview = previewReplace(admin, headerOnly, List.of(pilotKey), null, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String removedToken = JsonPath.read(removedPreview, "$.previewToken");
        mockMvc.perform(authenticated(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/batteries/{id}/pilots/{pilotId}", batteryId, secondPilot), admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(replaceRequest(admin, headerOnly, removedToken, List.of(pilotKey), null, null, true))
                .andExpect(status().isConflict());
    }

    private JsonNode snapshot(String admin) throws Exception {
        return objectMapper.readTree(mockMvc.perform(get("/api/data-transfers/backup")
                        .header("Authorization", bearer(admin))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode flight(String token, long id) throws Exception {
        return objectMapper.readTree(mockMvc.perform(get("/api/flights/{id}", id)
                        .header("Authorization", bearer(token))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private JsonNode publicHistory(String token, long flightId, String kind) throws Exception {
        return objectMapper.readTree(mockMvc.perform(get("/api/flights/{id}/{kind}", flightId, kind)
                        .header("Authorization", bearer(token))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private boolean hasRecord(JsonNode response, String field, long value) {
        JsonNode content = response.path("content");
        assertTrue(content.isArray());
        for (JsonNode record : content) {
            if (record.path(field).isIntegralNumber() && record.path(field).longValue() == value) {
                return true;
            }
        }
        return false;
    }

    private boolean hasRecord(JsonNode response, String field, String value) {
        JsonNode content = response.path("content");
        assertTrue(content.isArray());
        for (JsonNode record : content) {
            if (record.path(field).isTextual() && record.path(field).textValue().equals(value)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasTarget(JsonNode targets, String key) {
        assertTrue(targets.isArray());
        for (JsonNode target : targets) {
            if (target.path("type").isTextual() && target.path("type").textValue().equals("FLIGHT")
                    && target.path("key").isTextual() && target.path("key").textValue().equals(key)
                    && target.path("removed").isBoolean() && target.path("removed").booleanValue()) {
                return true;
            }
        }
        return false;
    }

    @Test
    void flightMergeImportRequiresAuthenticationRoleFormatModeAndPreviewToken() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture fixture = fixture(admin);
        byte[] bytes = FlightImportFixtures.csv(List.of(cells(fixture, UUID.randomUUID().toString(), "valid", false)), false);
        TestPilot viewer = registerPilotAccount("import-viewer");
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", viewer.userId()), admin)
                        .content(json(Map.of("role", "VIEWER")))).andExpect(status().isOk());
        String viewerToken = login(viewer.username(), "PilotPassword123!");
        String token = previewToken(admin, bytes, "csv", 1, 0, 0);
        JsonNode before = snapshot(admin);
        preview(viewerToken, bytes, "csv").andExpect(status().isForbidden());
        mockMvc.perform(importRequest(viewerToken, bytes, "csv", token)).andExpect(status().isForbidden());
        mockMvc.perform(importRequest("", bytes, "csv", token)).andExpect(status().isUnauthorized());
        preview(null, bytes, "csv").andExpect(status().isUnauthorized());
        preview(admin, bytes, "json").andExpect(status().isBadRequest());
        preview(admin, bytes, "csv", "replace").andExpect(status().isBadRequest());
        preview(admin, bytes, "csv", "invalid").andExpect(status().isBadRequest());
        mockMvc.perform(importRequest(admin, bytes, "csv", token).param("mode", "replace"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(importRequest(admin, bytes, "csv", token).param("mode", "invalid"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(importRequest(admin, bytes, "csv", "stale")).andExpect(status().isConflict());
        mockMvc.perform(multipart("/api/flight-transfers/import")
                        .file(new MockMultipartFile("file", bytes)).param("format", "csv")
                        .header("Authorization", bearer(admin))).andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/api/flight-transfers/preview")
                        .file(new MockMultipartFile("file", bytes))
                        .header("Authorization", bearer(admin))).andExpect(status().isBadRequest());
        assertEquals(before, snapshot(admin));
    }

    private String previewToken(String actor, byte[] bytes, String format, int create, int update, int noOp)
            throws Exception {
        return JsonPath.read(preview(actor, bytes, format).andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.create").value(create))
                .andExpect(jsonPath("$.flights.update").value(update))
                .andExpect(jsonPath("$.flights.noOp").value(noOp))
                .andReturn().getResponse().getContentAsString(), "$.previewToken");
    }

    private void commit(String actor, List<List<String>> rows, int create, int update, int noOp) throws Exception {
        byte[] bytes = FlightImportFixtures.csv(rows, false);
        String token = previewToken(actor, bytes, "csv", create, update, noOp);
        mockMvc.perform(importRequest(actor, bytes, "csv", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.flights.create").value(create))
                .andExpect(jsonPath("$.flights.update").value(update))
                .andExpect(jsonPath("$.flights.noOp").value(noOp));
    }

    @Test
    void scopedReplaceRemovesRemovedFlightAttachmentsAndPreservesOtherAttachments() throws Exception {
        String admin = login("import-admin", "StrongImportPassword123!");
        ImportFixture fixture = fixture(admin);
        Instant removedStart = Instant.parse("2036-04-03T10:00:00Z");
        long removedFlight = createFlightAt(fixture.owner().token(), fixture, "removed with attachment",
                removedStart.toString());
        long keptFlight = createFlightAt(fixture.owner().token(), fixture, "kept outside scope",
                "2036-04-04T10:00:00Z");
        String maintenanceResponse = mockMvc.perform(authenticated(post("/api/models/{id}/maintenance",
                        fixture.model()), fixture.owner().token())
                        .content(json(Map.of("date", "2026-04-02", "testEntry", false))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long maintenanceId = ((Number) JsonPath.read(maintenanceResponse, "$.id")).longValue();
        uploadAttachment(admin, "flights", removedFlight, "removed.txt");
        uploadAttachment(admin, "flights", keptFlight, "kept.txt");
        uploadAttachment(admin, "maintenance", maintenanceId, "maintenance.txt");
        String pilotKey = key("pilots", fixture.pilot());
        byte[] replacement = file("csv", List.of(rowAt(fixture, UUID.randomUUID().toString(),
                "replacement after attachment removal", removedStart.toString(), false)));
        String preview = previewScoped(admin, replacement, "csv", "replace", List.of(pilotKey),
                "2036-04-03", "2036-04-03").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(scopedImportRequest(admin, replacement, "csv", "replace",
                        JsonPath.read(preview, "$.previewToken"), List.of(pilotKey), "2036-04-03", "2036-04-03", true))
                .andExpect(status().isOk());
        assertEquals(0, jdbcTemplate.queryForObject("select count(*) from attachments where target_type = 'FLIGHT' "
                + "and target_id = ?", Integer.class, removedFlight),
                "scoped Replace removes attachments for removed flights");
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from attachments where target_type = 'FLIGHT' "
                + "and target_id = ?", Integer.class, keptFlight),
                "scoped Replace preserves attachments for kept flights");
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from attachments where target_type = "
                + "'MAINTENANCE' and target_id = ?", Integer.class, maintenanceId),
                "scoped Replace preserves maintenance attachments");
    }

    private void uploadAttachment(String token, String entityType, long entityId, String filename) throws Exception {
        mockMvc.perform(multipart("/api/{entityType}/{entityId}/attachments", entityType, entityId)
                        .param("kind", "TELEMETRY")
                        .file(new MockMultipartFile("file", filename, "text/plain",
                                "attachment bytes".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", bearer(token)))
                .andExpect(status().isCreated());
    }

    private void manage(String admin, long pilot, long user) throws Exception {
        mockMvc.perform(authenticated(post("/api/pilots/{id}/managers", pilot), admin)
                        .content(json(Map.of("userId", user)))).andExpect(status().isOk());
    }

    private ImportFixture fixture(String admin) throws Exception {
        TestPilot owner = registerPilotAccount("fixture");
        long pilot = create(owner.token(), "/api/pilots", Map.of("name", "Roundtrip Pilot"));
        long model = create(owner.token(), "/api/models", Map.of("pilotId", pilot, "name", "Roundtrip Model",
                "status", "READY", "type", "PLANE", "buildDate", "2025-01-01"));
        long field = create(admin, "/api/airfields", Map.of("name", "Roundtrip Field", "latitude", 0, "longitude", 0));
        List<Long> batteries = new ArrayList<>();
        for (String name : List.of("First battery", "Second battery")) {
            batteries.add(create(owner.token(), "/api/batteries", Map.of("pilotId", pilot, "name", name,
                    "cellCount", 3, "capacity", 2200, "cRating", 45, "purchaseDate", "2025-01-01")));
        }
        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", batteries.getFirst()), owner.token())
                        .content(json(Map.of("chargedAt", "2026-03-01T09:00:00Z", "capacityCharged", 2000,
                                "cellVoltages", List.of(4.1, 4.1, 4.1)))))
                .andExpect(status().isCreated());
        assertEquals(1, jdbcTemplate.queryForObject("select cycles from batteries where id = ?",
                Integer.class, batteries.getFirst()), "snapshot preservation exercises a nonzero cycle total");
        return new ImportFixture(owner, pilot, model, field, batteries.get(0), batteries.get(1));
    }

    private List<String> cells(ImportFixture fixture, String flightKey, String event, boolean withBatteries)
            throws Exception {
        List<Long> batteries = withBatteries
                ? java.util.stream.Stream.of(fixture.firstBattery(), fixture.secondBattery())
                        .sorted(java.util.Comparator.comparing(id -> key("batteries", id))).toList()
                : List.of();
        List<String> names = batteries.stream()
                .map(id -> id == fixture.firstBattery() ? "First battery" : "Second battery").toList();
        return List.of(flightKey, key("pilots", fixture.pilot()), key("airfields", fixture.field()),
                key("models", fixture.model()), json(batteries.stream().map(id -> key("batteries", id)).toList()),
                Instant.parse("2026-03-01T10:00:00Z")
                        .plusSeconds(flightStartSequence.getAndIncrement() * 600).toString(),
                "480", "1", event == null ? "" : event,
                Boolean.toString(event == null),
                "SERIES", "Roundtrip Pilot", "Roundtrip Field", "Roundtrip Model", json(names));
    }

    private record ImportFixture(TestPilot owner, long pilot, long model, long field,
            long firstBattery, long secondBattery) {
    }

    private org.springframework.test.web.servlet.ResultActions preview(String token, byte[] bytes, String format)
            throws Exception {
        return preview(token, bytes, format, null);
    }

    private org.springframework.test.web.servlet.ResultActions preview(String token, byte[] bytes, String format,
            String mode) throws Exception {
        var request = multipart("/api/flight-transfers/preview")
                .file(new MockMultipartFile("file", "flights." + format, MediaType.APPLICATION_OCTET_STREAM_VALUE,
                        bytes)).param("format", format);
        if (mode != null) {
            request.param("mode", mode);
        }
        if (token != null) {
            request.header("Authorization", bearer(token));
        }
        return mockMvc.perform(request);
    }

    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder importRequest(
            String token, byte[] bytes, String format, String previewToken) {
        return multipart("/api/flight-transfers/import")
                .file(new MockMultipartFile("file", "flights." + format, MediaType.APPLICATION_OCTET_STREAM_VALUE,
                        bytes)).param("format", format).param("previewToken", previewToken)
                .header("Authorization", bearer(token));
    }

    private String registerPilot(String prefix) throws Exception {
        return registerPilotAccount(prefix).token();
    }

    private TestPilot registerPilotAccount(String prefix) throws Exception {
        String username = "t16-" + prefix + "-" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", username, "username", username, "email",
                                "synthetic-" + username + "@example.org", "password", "PilotPassword123!"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new TestPilot(JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue(), username);
    }

    private long createFlight(String token, long pilotId, long airfieldId, long modelId, String event)
            throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/flights"), token).content(json(Map.of(
                        "pilotId", pilotId, "airfieldId", airfieldId, "modelId", modelId,
                        "batteryIds", List.of(), "takeoffAt", Instant.parse("2026-03-01T10:00:00Z")
                                .plusSeconds(flightStartSequence.getAndIncrement() * 600).toString(),
                        "durationSeconds", 480, "event", event))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createFlightAt(String token, ImportFixture fixture, String event, String takeoffAt) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/flights"), token).content(json(Map.of(
                        "pilotId", fixture.pilot(), "airfieldId", fixture.field(), "modelId", fixture.model(),
                        "batteryIds", List.of(), "takeoffAt", takeoffAt,
                        "durationSeconds", 480, "event", event))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private List<String> rowAt(ImportFixture fixture, String key, String event, String takeoffAt) throws Exception {
        return rowAt(fixture, key, event, takeoffAt, true);
    }

    private List<String> rowAt(ImportFixture fixture, String key, String event, String takeoffAt,
            boolean withBatteries) throws Exception {
        List<String> row = new ArrayList<>(cells(fixture, key, event, withBatteries));
        row.set(5, takeoffAt);
        return row;
    }

    private String takeoff(String admin, long id) throws Exception {
        return jdbcTemplate.queryForObject("select takeoff_at from flights where id = ?", java.sql.Timestamp.class, id)
                .toInstant().toString();
    }

    private org.springframework.test.web.servlet.ResultActions previewReplace(String token, byte[] bytes,
            List<String> pilotKeys, String fromDate, String toDate) throws Exception {
        return previewScoped(token, bytes, "csv", "replace", pilotKeys, fromDate, toDate);
    }

    private org.springframework.test.web.servlet.ResultActions previewScoped(String token, byte[] bytes,
            String format, String mode, List<String> pilotKeys, String fromDate, String toDate) throws Exception {
        var request = multipart("/api/flight-transfers/preview")
                .file(new MockMultipartFile("file", "flights." + format, MediaType.APPLICATION_OCTET_STREAM_VALUE,
                        bytes))
                .param("format", format).param("mode", mode);
        pilotKeys.forEach(key -> request.param("pilotKeys", key));
        if (fromDate != null) request.param("fromDate", fromDate);
        if (toDate != null) request.param("toDate", toDate);
        if (token != null) request.header("Authorization", bearer(token));
        return mockMvc.perform(request);
    }

    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder replaceRequest(
            String token, byte[] bytes, String previewToken, List<String> pilotKeys,
            String fromDate, String toDate, boolean confirmReplace) {
        return scopedImportRequest(token, bytes, "csv", "replace", previewToken, pilotKeys,
                fromDate, toDate, confirmReplace);
    }

    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder scopedImportRequest(
            String token, byte[] bytes, String format, String mode, String previewToken, List<String> pilotKeys,
            String fromDate, String toDate, boolean confirmReplace) {
        var request = multipart("/api/flight-transfers/import")
                .file(new MockMultipartFile("file", "flights." + format, MediaType.APPLICATION_OCTET_STREAM_VALUE,
                        bytes))
                .param("format", format).param("mode", mode).param("previewToken", previewToken)
                .param("confirmReplace", Boolean.toString(confirmReplace))
                .header("Authorization", bearer(token));
        pilotKeys.forEach(key -> request.param("pilotKeys", key));
        if (fromDate != null) request.param("fromDate", fromDate);
        if (toDate != null) request.param("toDate", toDate);
        return request;
    }

    private record TestPilot(String token, long userId, String username) {
    }

    private String login(String username, String password) throws Exception {
        return JsonPath.read(mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.token");
    }

    private long create(String token, String path, Map<String, ?> body) throws Exception {
        return ((Number) JsonPath.read(mockMvc.perform(authenticated(post(path), token).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private String key(String table, long id) {
        return jdbcTemplate.queryForObject("select transfer_key from " + table + " where id = ?",
                String.class, id);
    }

    private int auditCount(long flightId) {
        return jdbcTemplate.queryForObject("select count(*) from audit_entries where entity_type = 'FLIGHT' "
                + "and entity_id = ?", Integer.class, flightId);
    }

    private String row(String... values) {
        List<String> cells = new ArrayList<>(List.of(values));
        if (cells.size() == 14) {
            cells.add(7, "1");
        }
        return cells.stream().map(value -> "\"" + value.replace("\"", "\"\"") + "\"")
                .collect(java.util.stream.Collectors.joining(",")) + "\r\n";
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder authenticated(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON);
    }
}
