package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flight-deletion-tests;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class FlightDeletionApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void adminAndActualPilotManagerDeleteFlightsWhileRetainingHistory() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered manager = registerUser();
        String managerToken = loginToken(manager.username(), "PilotPassword123!");
        long pilotId = createPilot(managerToken, "Deletion pilot " + UUID.randomUUID());
        long modelId = createModel(admin, pilotId, "Deletion model");
        long airfieldId = createAirfield(admin, "Deletion field");
        long batteryId = createBattery(admin, pilotId, "Deletion battery");
        Instant takeoff = Instant.parse("2031-01-10T10:00:00Z");
        String event = "Delete target flight " + UUID.randomUUID();
        long flightId = createFlight(admin, pilotId, modelId, airfieldId, List.of(batteryId), takeoff, 600, event);
        long commentId = addComment(admin, flightId, "Retained flight comment");
        long otherFlightId = createFlight(managerToken, pilotId, modelId, airfieldId, List.of(batteryId),
                takeoff.plusSeconds(3600), 300, "Neighbour flight " + UUID.randomUUID());
        long otherCommentId = addComment(managerToken, otherFlightId, "Neighbour flight comment");

        String transferKey = jdbcTemplate.queryForObject(
                "select transfer_key from flights where id = ?", String.class, flightId);
        Map<String, Object> otherFlightBefore = jdbcTemplate.queryForMap(
                "select * from flights where id = ?", otherFlightId);
        List<Long> otherLinksBefore = jdbcTemplate.queryForList(
                "select battery_id from flight_batteries where flight_id = ? order by battery_id",
                Long.class, otherFlightId);
        long auditTotalBefore = auditCount();
        assertEquals(2, count("select count(*) from audit_entries where entity_type = 'FLIGHT' "
                + "and entity_id = ? and historical_target_key is null", flightId),
                "flight creation and comment append retained audits");
        assertEquals(1, count("select count(*) from comments where entity_type = 'FLIGHT' and entity_id = ?",
                flightId));

        mockMvc.perform(authenticated(delete("/api/flights/{id}", flightId), admin))
                .andExpect(status().isNoContent());

        assertEquals(0, count("select count(*) from flights where id = ?", flightId));
        assertEquals(0, count("select count(*) from flight_batteries where flight_id = ?", flightId));
        mockMvc.perform(authenticated(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), admin)
                        .content(json(flightBody(pilotId, modelId, airfieldId, List.of(batteryId),
                                takeoff, 600, "Rejected correction of deleted flight"))))
                .andExpect(status().isNotFound());

        assertEquals(otherFlightBefore, jdbcTemplate.queryForMap(
                "select * from flights where id = ?", otherFlightId));
        assertEquals(otherLinksBefore, jdbcTemplate.queryForList(
                "select battery_id from flight_batteries where flight_id = ? order by battery_id",
                Long.class, otherFlightId));
        assertEquals(1, count("select count(*) from batteries where id = ?", batteryId));
        assertEquals(1, count("select count(*) from models where id = ?", modelId));
        assertEquals(1, count("select count(*) from airfields where id = ?", airfieldId));
        assertEquals(1, count("select count(*) from pilots where id = ?", pilotId));
        assertEquals(1, count("select count(*) from comments where entity_type = 'FLIGHT' "
                + "and entity_id = ? and id = ? and historical_target_key is null", otherFlightId, otherCommentId));

        assertEquals(1, count("select count(*) from comments where entity_type = 'FLIGHT' "
                + "and entity_id = ? and id = ? and historical_target_key = ?", flightId, commentId, transferKey));
        assertEquals(0, count("select count(*) from comments where entity_type = 'FLIGHT' "
                + "and entity_id = ? and (historical_target_key is null or historical_target_key <> ?)",
                flightId, transferKey), "every deleted-flight comment retains the stable target key");
        assertEquals(0, count("select count(*) from audit_entries where entity_type = 'FLIGHT' "
                + "and entity_id = ? and (historical_target_key is null or historical_target_key <> ?)",
                flightId, transferKey), "every deleted-flight audit retains the stable target key");
        assertEquals(1, count("select count(*) from audit_entries where entity_type = 'FLIGHT' "
                + "and entity_id = ? and action = 'FLIGHT_DELETED' and actor_username = 'test-admin' "
                + "and summary = 'Flight deleted' and historical_target_key = ?", flightId, transferKey));
        assertEquals(auditTotalBefore + 1, auditCount(), "deletion appends exactly one audit entry");

        JsonNode backup = backup(admin);
        assertTrue(hasHistoricalTarget(backup.path("historicalTargets"), "FLIGHT", transferKey),
                "backup historicalTargets marks the deleted flight removed");
        assertTrue(hasTargetReference(backup.path("comments"), transferKey),
                "deleted-flight comments are exported with the stable target key");
        assertTrue(hasTargetReference(backup.path("auditEntries"), transferKey),
                "deleted-flight audits are exported with the stable target key");
        assertTrue(hasAudit(backup.path("auditEntries"), transferKey, "FLIGHT_DELETED", "test-admin",
                "Flight deleted"));

        long auditAfterDelete = auditCount();
        mockMvc.perform(authenticated(delete("/api/flights/{id}", flightId), admin))
                .andExpect(status().isNotFound());
        assertEquals(auditAfterDelete, auditCount(), "a repeated delete adds no audit entry");

        long freedFlightId = createFlight(admin, pilotId, modelId, airfieldId, List.of(batteryId),
                takeoff, 600, "Replacement flight in freed interval");
        addComment(managerToken, freedFlightId, "Manager deletion flight comment");
        String freedTransferKey = jdbcTemplate.queryForObject(
                "select transfer_key from flights where id = ?", String.class, freedFlightId);
        long auditsBeforeManagerDelete = auditCount();
        mockMvc.perform(authenticated(delete("/api/flights/{id}", freedFlightId), managerToken))
                .andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from flights where id = ?", freedFlightId));
        assertEquals(0, count("select count(*) from flight_batteries where flight_id = ?", freedFlightId));
        assertEquals(1, count("select count(*) from audit_entries where entity_type = 'FLIGHT' "
                + "and entity_id = ? and action = 'FLIGHT_DELETED' and actor_username = ? "
                + "and summary = 'Flight deleted' and historical_target_key = ?",
                freedFlightId, manager.username(), freedTransferKey));
        assertEquals(0, count("select count(*) from audit_entries where entity_type = 'FLIGHT' "
                + "and entity_id = ? and (historical_target_key is null or historical_target_key <> ?)",
                freedFlightId, freedTransferKey));
        assertEquals(0, count("select count(*) from comments where entity_type = 'FLIGHT' "
                + "and entity_id = ? and (historical_target_key is null or historical_target_key <> ?)",
                freedFlightId, freedTransferKey));
        assertEquals(auditsBeforeManagerDelete + 1, auditCount());
    }

    @Test
    void unauthorizedUnknownAndInvalidDeleteAttemptsLeaveRowsAndHistoryUnchanged() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered manager = registerUser();
        String managerToken = loginToken(manager.username(), "PilotPassword123!");
        Registered unmanaged = registerUser();
        String unmanagedToken = loginToken(unmanaged.username(), "PilotPassword123!");
        Registered viewer = registerUser();
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", viewer.userId()), admin)
                        .content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isOk());
        String viewerToken = loginToken(viewer.username(), "PilotPassword123!");
        long pilotId = createPilot(managerToken, "Protected deletion pilot " + UUID.randomUUID());
        long modelId = createModel(admin, pilotId, "Protected deletion model");
        long airfieldId = createAirfield(admin, "Protected deletion field");
        long batteryId = createBattery(admin, pilotId, "Protected deletion battery");
        Instant takeoff = Instant.parse("2032-02-01T10:00:00Z");
        long flightId = createFlight(managerToken, pilotId, modelId, airfieldId, List.of(batteryId),
                takeoff, 300, "Protected deletion flight");
        addComment(managerToken, flightId, "Protected deletion comment");
        String transferKey = jdbcTemplate.queryForObject(
                "select transfer_key from flights where id = ?", String.class, flightId);
        Map<String, Object> flightBefore = jdbcTemplate.queryForMap(
                "select * from flights where id = ?", flightId);
        List<Long> linksBefore = jdbcTemplate.queryForList(
                "select battery_id from flight_batteries where flight_id = ? order by battery_id",
                Long.class, flightId);
        long auditTotalBefore = auditCount();
        long commentCountBefore = count("select count(*) from comments where entity_type = 'FLIGHT' "
                + "and entity_id = ?", flightId);

        assertStandardError(mockMvc.perform(authenticated(delete("/api/flights/{id}", flightId), unmanagedToken)),
                403);
        assertStandardError(mockMvc.perform(authenticated(delete("/api/flights/{id}", flightId), viewerToken)),
                403);
        assertStandardError(mockMvc.perform(delete("/api/flights/{id}", flightId)), 401);
        assertStandardError(mockMvc.perform(authenticated(delete("/api/flights/{id}", Long.MAX_VALUE), admin)),
                404);
        assertStandardError(mockMvc.perform(authenticated(delete("/api/flights/{id}", "not-a-number"), admin)),
                400);

        assertEquals(flightBefore, jdbcTemplate.queryForMap("select * from flights where id = ?", flightId));
        assertEquals(linksBefore, jdbcTemplate.queryForList(
                "select battery_id from flight_batteries where flight_id = ? order by battery_id",
                Long.class, flightId));
        assertEquals(auditTotalBefore, auditCount(), "failed deletes add no audit entries");
        assertEquals(commentCountBefore, count("select count(*) from comments where entity_type = 'FLIGHT' "
                + "and entity_id = ? and historical_target_key is null", flightId));
        assertEquals(0, count("select count(*) from audit_entries where entity_type = 'FLIGHT' "
                + "and entity_id = ? and action = 'FLIGHT_DELETED'", flightId));
        assertEquals(0, count("select count(*) from comments where entity_type = 'FLIGHT' "
                + "and entity_id = ? and historical_target_key is not null", flightId));
        assertEquals(transferKey, jdbcTemplate.queryForObject(
                "select transfer_key from flights where id = ?", String.class, flightId));
    }

    @Test
    void deleteOperationDocumentsExactNoContentAndStandardErrorResponses() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Object> responses = JsonPath.read(
                document, "$.paths['/api/flights/{id}'].delete.responses");
        assertEquals(Set.of("204", "400", "401", "403", "404"), responses.keySet());
        Map<String, Object> noContent = JsonPath.read(
                document, "$.paths['/api/flights/{id}'].delete.responses['204']");
        assertFalse(noContent.containsKey("content"), "204 documents no response body");
        for (String code : List.of("400", "401", "403", "404")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    JsonPath.read(document, "$.paths['/api/flights/{id}'].delete.responses['" + code
                            + "'].content['application/json'].schema['$ref']"),
                    code + " uses the standard API error shape");
        }
        String summary = JsonPath.read(document, "$.paths['/api/flights/{id}'].delete.summary");
        String description = JsonPath.read(document, "$.paths['/api/flights/{id}'].delete.description");
        assertTrue(summary.contains("single flight"));
        assertTrue(description.contains("ADMIN"));
        assertTrue(description.contains("PILOT"));
        assertTrue(description.contains("actual pilot"));
        assertTrue(description.contains("comments and audits"));
        assertTrue(description.contains("stable historical target"));
        assertTrue(description.contains("FLIGHT_DELETED"));
    }

    @Test
    void singleFlightDeleteRemovesOnlyThatFlightsAttachments() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered manager = registerUser();
        String managerToken = loginToken(manager.username(), "PilotPassword123!");
        long pilotId = createPilot(managerToken, "Attachment cleanup pilot " + UUID.randomUUID());
        long modelId = createModel(admin, pilotId, "Attachment cleanup model");
        long airfieldId = createAirfield(admin, "Attachment cleanup field");
        long batteryId = createBattery(admin, pilotId, "Attachment cleanup battery");
        Instant takeoff = Instant.parse("2033-01-10T10:00:00Z");
        long flightId = createFlight(admin, pilotId, modelId, airfieldId, List.of(batteryId),
                takeoff, 300, "Attachment cleanup flight " + UUID.randomUUID());
        long otherFlightId = createFlight(admin, pilotId, modelId, airfieldId, List.of(batteryId),
                takeoff.plusSeconds(3600), 300, "Kept attachment flight " + UUID.randomUUID());
        String maintenanceResponse = mockMvc.perform(authenticated(post("/api/models/{id}/maintenance", modelId), admin)
                        .content(json(Map.of("date", "2026-05-01", "testEntry", false))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long maintenanceId = ((Number) JsonPath.read(maintenanceResponse, "$.id")).longValue();
        uploadAttachment(admin, "flights", flightId, "removed.txt");
        uploadAttachment(admin, "flights", otherFlightId, "kept.txt");
        uploadAttachment(admin, "maintenance", maintenanceId, "maintenance.txt");
        assertEquals(1, count("select count(*) from attachments where target_type = 'FLIGHT' and target_id = ?",
                flightId));

        mockMvc.perform(authenticated(delete("/api/flights/{id}", flightId), admin))
                .andExpect(status().isNoContent());

        assertEquals(0, count("select count(*) from attachments where target_type = 'FLIGHT' and target_id = ?",
                flightId));
        assertEquals(1, count("select count(*) from attachments where target_type = 'FLIGHT' and target_id = ?",
                otherFlightId), "other flight attachments remain");
        assertEquals(1, count("select count(*) from attachments where target_type = 'MAINTENANCE' and target_id = ?",
                maintenanceId), "maintenance attachments remain");
    }

    private void uploadAttachment(String token, String entityType, long entityId, String filename) throws Exception {
        mockMvc.perform(multipart("/api/{entityType}/{entityId}/attachments", entityType, entityId)
                        .param("kind", "TELEMETRY")
                        .file(new MockMultipartFile("file", filename, "text/plain",
                                "attachment bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                        .header("Authorization", bearer(token)))
                .andExpect(status().isCreated());
    }

    private void assertStandardError(ResultActions actions, int status) throws Exception {
        MvcResult result = actions.andExpect(status().is(status)).andReturn();
        JsonNode body = MAPPER.readTree(result.getResponse().getContentAsString());
        assertEquals(status, body.path("status").asInt());
        assertTrue(body.path("timestamp").isTextual());
        assertTrue(body.path("error").isTextual());
        assertTrue(body.path("message").isTextual() && !body.path("message").asText().isBlank());
        assertTrue(body.path("fieldErrors").isObject());
    }

    private long createPilot(String token, String name) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/pilots"), token)
                        .content(json(Map.of("name", name))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createModel(String token, long pilotId, String name) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/models"), token)
                        .content(json(Map.of("pilotId", pilotId, "name", name, "status", "READY",
                                "type", "PLANE"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createAirfield(String token, String name) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/airfields"), token)
                        .content(json(Map.of("name", name, "latitude", 0, "longitude", 0))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createBattery(String token, long pilotId, String name) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/batteries"), token)
                        .content(json(Map.of("pilotId", pilotId, "name", name, "cellCount", 3,
                                "capacity", 2200))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createFlight(String token, long pilotId, long modelId, long airfieldId, List<Long> batteryIds,
            Instant takeoffAt, int durationSeconds, String event) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/flights"), token)
                        .content(json(flightBody(pilotId, modelId, airfieldId, batteryIds,
                                takeoffAt, durationSeconds, event))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private Map<String, Object> flightBody(long pilotId, long modelId, long airfieldId, List<Long> batteryIds,
            Instant takeoffAt, int durationSeconds, String event) {
        return Map.of("pilotId", pilotId, "airfieldId", airfieldId, "modelId", modelId,
                "batteryIds", batteryIds, "takeoffAt", takeoffAt.toString(), "durationSeconds", durationSeconds,
                "event", event);
    }

    private long addComment(String token, long flightId, String text) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/flights/{id}/comments", flightId), token)
                        .content(json(Map.of("text", text))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private JsonNode backup(String token) throws Exception {
        return MAPPER.readTree(mockMvc.perform(get("/api/data-transfers/backup")
                        .header("Authorization", bearer(token))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
    }

    private boolean hasHistoricalTarget(JsonNode targets, String type, String key) {
        return java.util.stream.StreamSupport.stream(targets.spliterator(), false)
                .anyMatch(target -> target.path("type").asText().equals(type)
                        && target.path("key").asText().equals(key)
                        && target.path("removed").isBoolean() && target.path("removed").asBoolean());
    }

    private boolean hasTargetReference(JsonNode entries, String key) {
        return java.util.stream.StreamSupport.stream(entries.spliterator(), false)
                .anyMatch(entry -> entry.path("targetType").asText().equals("FLIGHT")
                        && entry.path("targetKey").asText().equals(key));
    }

    private boolean hasAudit(JsonNode entries, String key, String action, String actor, String summary) {
        return java.util.stream.StreamSupport.stream(entries.spliterator(), false)
                .anyMatch(entry -> entry.path("targetType").asText().equals("FLIGHT")
                        && entry.path("targetKey").asText().equals(key)
                        && entry.path("action").asText().equals(action)
                        && entry.path("actorUsername").asText().equals(actor)
                        && entry.path("summary").asText().equals(summary));
    }

    private Registered registerUser() throws Exception {
        String username = "delete-" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", username, "username", username, "email",
                                username + "@example.org", "password", "PilotPassword123!"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Registered(username, ((Number) JsonPath.read(response, "$.userId")).longValue());
    }

    private String loginToken(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private long auditCount() {
        return jdbcTemplate.queryForObject("select count(*) from audit_entries", Long.class);
    }

    private long count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Long.class, args);
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String json(Map<String, Object> body) {
        return com.jayway.jsonpath.Configuration.defaultConfiguration().jsonProvider().toJson(body);
    }

    private record Registered(String username, long userId) {
    }
}
