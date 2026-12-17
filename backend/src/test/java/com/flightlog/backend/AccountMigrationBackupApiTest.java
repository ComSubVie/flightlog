package com.flightlog.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jayway.jsonpath.JsonPath;
import java.util.Map;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:account-migration-backup;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AccountMigrationBackupApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void replaceRoundTripsExplicitNamesAndNullableEmails() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered pilot = registerPilot("Round Trip Name", "roundtrip-" + UUID.randomUUID() + "@example.org");
        String source = export(admin);
        JsonNode sourceUsers = MAPPER.readTree(source).path("users");

        String previewToken = preview(source, admin, "replace");
        importBackup(source, admin, previewToken, "replace", true);

        String restoredToken = loginToken("test-admin", "StrongTestPassword123!");
        JsonNode restoredUsers = MAPPER.readTree(export(restoredToken)).path("users");
        assertEquals(sourceUsers, restoredUsers, "explicit names and emails round-trip through Replace");
        assertFalse(export(restoredToken).contains("\"password\""),
                "backup never contains a plaintext password field");
    }

    @Test
    void mergePreservesMatchedNameAndEmailAndDefaultsOmittedNewRecords() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered pilot = registerPilot("Matched Name", "matched-" + UUID.randomUUID() + "@example.org");
        String current = export(admin);
        JsonNode pilotRecord = find(MAPPER.readTree(current).path("users"), "username", pilot.username());

        String legacy = legacyUserFile(pilotRecord, true);
        String previewToken = preview(legacy, admin, "merge");
        importBackup(legacy, admin, previewToken, "merge", false);

        assertEquals("Matched Name", jdbcTemplate.queryForObject(
                "select name from users where username = ?", String.class, pilot.username()));
        assertEquals(pilot.email(), jdbcTemplate.queryForObject(
                "select email from users where username = ?", String.class, pilot.username()));
        assertEquals("legacy-new", jdbcTemplate.queryForObject(
                "select name from users where username = 'legacy-new'", String.class));
        assertEquals(null, jdbcTemplate.queryForObject(
                "select email from users where username = 'legacy-new'", String.class));

        long audits = auditCount();
        String repeatToken = preview(legacy, admin, "merge");
        importBackup(legacy, admin, repeatToken, "merge", false);
        assertEquals(audits, auditCount(), "repeated unchanged legacy merge is a no-op");
    }

    @Test
    void replaceUsesLegacyDefaultsForOmittedNameAndEmail() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        String current = export(admin);
        JsonNode users = MAPPER.readTree(current).path("users");
        String legacy = "{\"formatVersion\":1,\"users\":[";
        for (int index = 0; index < users.size(); index += 1) {
            JsonNode user = users.get(index);
            if (index > 0) {
                legacy += ",";
            }
            legacy += "{\"key\":\"" + user.path("key").asText() + "\",\"username\":\""
                    + user.path("username").asText() + "\",\"passwordHash\":\""
                    + user.path("passwordHash").asText() + "\",\"role\":\"" + user.path("role").asText() + "\"}";
        }
        legacy += "],\"pilots\":[],\"models\":[],\"batteries\":[],\"airfields\":[],\"flights\":[],"
                + "\"charges\":[],\"maintenanceEntries\":[],\"modelImages\":[],\"pilotImages\":[],\"comments\":[],"
                + "\"auditEntries\":[],\"historicalTargets\":[]}";
        String previewToken = preview(legacy, admin, "replace");
        importBackup(legacy, admin, previewToken, "replace", true);
        String restoredToken = loginToken("test-admin", "StrongTestPassword123!");
        assertEquals("test-admin", jdbcTemplate.queryForObject(
                "select name from users where username = 'test-admin'", String.class));
        assertEquals(null, jdbcTemplate.queryForObject(
                "select email from users where username = 'test-admin'", String.class));
        assertFalse(export(restoredToken).contains("plaintext"));
    }

    @Test
    void explicitUpdatesAreAppliedAndConflictsRollBackAtomically() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered pilot = registerPilot("Before Name", "before-" + UUID.randomUUID() + "@example.org");
        String current = export(admin);
        ObjectNode updated = (ObjectNode) MAPPER.readTree(current);
        ObjectNode user = (ObjectNode) find(updated.path("users"), "username", pilot.username());
        user.put("name", "After Name");
        user.put("email", "after-" + UUID.randomUUID() + "@example.org");

        String previewToken = preview(MAPPER.writeValueAsString(updated), admin, "merge");
        importBackup(MAPPER.writeValueAsString(updated), admin, previewToken, "merge", false);
        assertEquals("After Name", jdbcTemplate.queryForObject(
                "select name from users where username = ?", String.class, pilot.username()));

        String sharedEmail = "shared-" + UUID.randomUUID() + "@example.org";
        String validHash = find(MAPPER.readTree(current).path("users"), "username", "test-admin")
                .path("passwordHash").asText();
        String conflict = "{\"formatVersion\":1,\"users\":["
                + "{\"key\":\"conflict-a\",\"username\":\"conflict-a\",\"name\":\"Conflict A\","
                + "\"email\":\"" + sharedEmail + "\",\"passwordHash\":\"" + validHash + "\","
                + "\"role\":\"PILOT\"},"
                + "{\"key\":\"conflict-b\",\"username\":\"conflict-b\",\"name\":\"Conflict B\","
                + "\"email\":\"" + sharedEmail.toUpperCase(java.util.Locale.ROOT) + "\",\"passwordHash\":\""
                + validHash + "\","
                + "\"role\":\"PILOT\"}],"
                + "\"pilots\":[],\"models\":[],\"batteries\":[],\"airfields\":[],\"flights\":[],"
                + "\"charges\":[],\"maintenanceEntries\":[],\"modelImages\":[],\"pilotImages\":[],\"comments\":[],"
                + "\"auditEntries\":[],\"historicalTargets\":[]}";
        JsonNode before = MAPPER.readTree(export(admin));
        mockMvc.perform(previewRequest(conflict, admin)).andExpect(status().isConflict());
        assertEquals(before, MAPPER.readTree(export(admin)), "conflicting email identifiers reject atomically");
    }

    @Test
    void previewTokenStaysBoundToChangedNameAndEmailState() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered pilot = registerPilot("Preview Before", "preview-" + UUID.randomUUID() + "@example.org");
        String current = export(admin);
        String previewToken = preview(current, admin, "merge");

        mockMvc.perform(authenticated(put("/api/users/{id}", pilot.userId()), admin)
                        .content(json(Map.of("name", "Preview After", "username", pilot.username(),
                                "email", "preview-after-" + UUID.randomUUID() + "@example.org", "role", "PILOT"))))
                .andExpect(status().isOk());
        JsonNode before = MAPPER.readTree(export(admin));
        importBackupExpectStatus(current, admin, previewToken, "merge", false, 409);
        assertEquals(before, MAPPER.readTree(export(admin)), "stale preview makes no changes");
    }

    private String legacyUserFile(JsonNode matched, boolean includeNew) {
        String userJson = "{\"key\":\"" + matched.path("key").asText() + "\",\"username\":\""
                + matched.path("username").asText() + "\",\"passwordHash\":\""
                + matched.path("passwordHash").asText() + "\",\"role\":\"" + matched.path("role").asText() + "\"}";
        if (includeNew) {
            userJson += ",{\"key\":\"legacy-new-key\",\"username\":\"legacy-new\",\"passwordHash\":\""
                    + matched.path("passwordHash").asText() + "\",\"role\":\"PILOT\"}";
        }
        return "{\"formatVersion\":1,\"users\":[" + userJson
                + "],\"pilots\":[],\"models\":[],\"batteries\":[],\"airfields\":[],\"flights\":[],"
                + "\"charges\":[],\"maintenanceEntries\":[],\"modelImages\":[],\"pilotImages\":[],\"comments\":[],"
                + "\"auditEntries\":[],\"historicalTargets\":[]}";
    }

    private Registered registerPilot(String name, String email) throws Exception {
        String username = "pilot-" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", name, "username", username, "email", email,
                                "password", "PilotPassword123!"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Registered(username, JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue(), email);
    }

    private String export(String token) throws Exception {
        return mockMvc.perform(get("/api/data-transfers/backup")
                        .header("Authorization", bearer(token)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String preview(String body, String token, String mode) throws Exception {
        String response = mockMvc.perform(previewRequest(body, token).param("mode", mode))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.previewToken");
    }

    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder previewRequest(
            String body, String token) {
        return multipart("/api/data-transfers/backup/preview")
                .file(new MockMultipartFile("file", "backup.json", "application/json",
                        body.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .header("Authorization", bearer(token));
    }

    private void importBackup(String body, String token, String previewToken, String mode,
            boolean confirmReplace) throws Exception {
        importBackupExpectStatus(body, token, previewToken, mode, confirmReplace, 200);
    }

    private void importBackupExpectStatus(String body, String token, String previewToken, String mode,
            boolean confirmReplace, int expectedStatus) throws Exception {
        org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder request =
                multipart("/api/data-transfers/backup/import")
                        .file(new MockMultipartFile("file", "backup.json", "application/json",
                                body.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                        .param("mode", mode).param("previewToken", previewToken)
                        .header("Authorization", bearer(token));
        if (confirmReplace) {
            request = request.param("confirmReplace", "true");
        }
        mockMvc.perform(request).andExpect(status().is(expectedStatus));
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

    private JsonNode find(JsonNode array, String field, String value) {
        return java.util.stream.StreamSupport.stream(array.spliterator(), false)
                .filter(row -> value.equals(row.path(field).asText())).findFirst().orElseThrow();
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

    private record Registered(String username, String token, long userId, String email) {
    }
}
