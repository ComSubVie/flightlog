package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=import-admin",
        "flightlog.bootstrap-admin.password=StrongImportPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flight-import-tests;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class FlightImportApiTest {
    private static final String HEADER =
            "\"key\",\"pilotKey\",\"airfieldKey\",\"modelKey\",\"batteryKeys\",\"takeoffAt\","
                    + "\"durationSeconds\",\"event\",\"eventIsNull\",\"batteryConnectionMode\","
                    + "\"pilotName\",\"airfieldName\",\"modelName\",\"batteryNames\"\r\n";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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
                        .content(json(Map.of("username", viewerUsername, "password", "PilotPassword123!"))))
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
                        .content(json(Map.of("username", username, "password", "PilotPassword123!"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new TestPilot(JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue(), username);
    }

    private long createFlight(String token, long pilotId, long airfieldId, long modelId, String event)
            throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/flights"), token).content(json(Map.of(
                        "pilotId", pilotId, "airfieldId", airfieldId, "modelId", modelId,
                        "batteryIds", List.of(), "takeoffAt", "2026-03-01T10:00:00Z",
                        "durationSeconds", 480, "event", event))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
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
