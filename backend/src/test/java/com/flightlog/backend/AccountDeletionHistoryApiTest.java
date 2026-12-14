package com.flightlog.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import java.util.UUID;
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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:account-deletion-history;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AccountDeletionHistoryApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .findAndRegisterModules();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void deletingAnAssignedManagerPreservesProfilesFlightsCommentsAndAuditHistory() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered pilot = registerPilot();
        String pilotToken = loginToken(pilot.username(), "PilotPassword123!");

        long pilotId = createPilotManagedBy(pilot.userId(), pilotToken);
        String pilotName = JsonPath.read(mockMvc.perform(get("/api/pilots/{id}", pilotId)
                        .header("Authorization", bearer(pilotToken)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.name");
        long modelId = createModel(admin, pilotId);
        long airfieldId = createAirfield(admin);
        long flightId = createFlight(pilotToken, pilotId, modelId, airfieldId);
        mockMvc.perform(authenticated(post("/api/pilots/{id}/comments", pilotId), pilotToken)
                        .content("{\"text\":\"Synthetic comment about this pilot\"}"))
                .andExpect(status().isCreated());

        long userAuditsBefore = auditCount(pilot.userId());
        assertTrue(userAuditsBefore >= 1, "registration created a USER audit entry");

        mockMvc.perform(authenticated(delete("/api/users/{id}", pilot.userId()), admin))
                .andExpect(status().isNoContent());
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from pilot_managers where user_id = ?", Integer.class, pilot.userId()));
        mockMvc.perform(get("/api/pilots/{id}", pilotId)
                        .header("Authorization", bearer(loginToken("test-admin", "StrongTestPassword123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(pilotName))
                .andExpect(jsonPath("$.managerIds").isEmpty());
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from flights where id = ?", Integer.class,
                flightId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from comments where entity_type = 'PILOT' and entity_id = ?", Integer.class,
                pilotId));
        assertEquals(userAuditsBefore + 1, auditCount(pilot.userId()),
                "existing USER audits survive and deletion appends one retained audit");

        String backup = mockMvc.perform(get("/api/data-transfers/backup")
                        .header("Authorization", bearer(admin)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode document = MAPPER.readTree(backup);
        JsonNode historical = find(document.path("historicalTargets"), "key", pilot.transferKey());
        assertEquals("USER", historical.path("type").asText());
        assertTrue(historical.path("removed").booleanValue());
        assertEquals(2, countByKey(document.path("auditEntries"), "targetKey", pilot.transferKey()),
                "retained registration and deletion audit entries both resolve to the removed user");

        MockMultipartFile file = new MockMultipartFile("file", "backup.json", "application/json",
                backup.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String previewJson = mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file)
                        .param("mode", "replace").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String previewToken = JsonPath.read(previewJson, "$.previewToken");
        MockMultipartFile restoredFile = new MockMultipartFile("file", "backup.json", "application/json",
                backup.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/data-transfers/backup/import").file(restoredFile)
                        .param("mode", "replace").param("previewToken", previewToken)
                        .param("confirmReplace", "true").header("Authorization", bearer(admin)))
                .andExpect(status().isOk());

        String restoredToken = loginToken("test-admin", "StrongTestPassword123!");
        String restoredBackup = mockMvc.perform(get("/api/data-transfers/backup")
                        .header("Authorization", bearer(restoredToken)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(MAPPER.readTree(backup), MAPPER.readTree(restoredBackup),
                "deleted-user historical targets survive a complete backup restore");
    }

    @Test
    void concurrentDeletionAttemptsCannotRemoveTheFinalAdministrators() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered first = registerPilot();
        Registered second = registerPilot();
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", first.userId()), admin)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", second.userId()), admin)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk());
        String firstToken = loginToken(first.username(), "PilotPassword123!");
        String secondToken = loginToken(second.username(), "PilotPassword123!");

        mockMvc.perform(authenticated(delete("/api/users/{id}", testAdminId()), firstToken))
                .andExpect(status().isNoContent());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<Integer> firstDelete = executor.submit(() -> {
            ready.countDown();
            start.await(10, TimeUnit.SECONDS);
            return mockMvc.perform(authenticated(delete("/api/users/{id}", second.userId()), firstToken))
                    .andReturn().getResponse().getStatus();
        });
        Future<Integer> secondDelete = executor.submit(() -> {
            ready.countDown();
            start.await(10, TimeUnit.SECONDS);
            return mockMvc.perform(authenticated(delete("/api/users/{id}", first.userId()), secondToken))
                    .andReturn().getResponse().getStatus();
        });
        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();
        int firstStatus = firstDelete.get(30, TimeUnit.SECONDS);
        int secondStatus = secondDelete.get(30, TimeUnit.SECONDS);
        executor.shutdownNow();

        assertEquals(1, java.util.Arrays.asList(firstStatus, secondStatus).stream()
                .filter(status -> status == 204).count(),
                "exactly one concurrent deletion may succeed");
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from users where role = 'ADMIN'", Integer.class),
                "at least one administrator remains after concurrent deletion");
    }

    private long createPilotManagedBy(long userId, String token) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/pilots"), token)
                        .content("{\"name\":\"Managed Pilot " + UUID.randomUUID() + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createModel(String admin, long pilotId) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/models"), admin)
                        .content("{\"pilotId\":" + pilotId + ",\"name\":\"Deletion Model\",\"status\":\"READY\","
                                + "\"type\":\"PLANE\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createAirfield(String admin) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/airfields"), admin)
                        .content("{\"name\":\"Deletion Field\",\"latitude\":0,\"longitude\":0}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createFlight(String token, long pilotId, long modelId, long airfieldId) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/flights"), token)
                        .content("{\"pilotId\":" + pilotId + ",\"airfieldId\":" + airfieldId + ",\"modelId\":"
                                + modelId + ",\"batteryIds\":[],\"takeoffAt\":\"2025-01-01T10:00:00Z\","
                                + "\"durationSeconds\":60}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private Registered registerPilot() throws Exception {
        String username = "pilot-" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", username, "username", username, "email",
                                "synthetic-" + username + "@example.org", "password", "PilotPassword123!"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Registered(username, JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue(),
                jdbcTemplate.queryForObject("select transfer_key from users where id = ?", String.class,
                        ((Number) JsonPath.read(response, "$.userId")).longValue()));
    }

    private String loginToken(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private long testAdminId() {
        return jdbcTemplate.queryForObject("select id from users where username = 'test-admin'", Long.class);
    }

    private long auditCount(long userId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from audit_entries where entity_type = 'USER' and entity_id = ?", Long.class,
                userId);
    }

    private JsonNode find(JsonNode array, String field, String value) {
        return java.util.stream.StreamSupport.stream(array.spliterator(), false)
                .filter(row -> value.equals(row.path(field).asText())).findFirst().orElseThrow();
    }

    private long countByKey(JsonNode array, String field, String value) {
        return java.util.stream.StreamSupport.stream(array.spliterator(), false)
                .filter(row -> value.equals(row.path(field).asText())).count();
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

    private record Registered(String username, String token, long userId, String transferKey) {
    }
}
