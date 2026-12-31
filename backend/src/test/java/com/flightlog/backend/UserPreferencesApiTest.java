package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-preferences;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class UserPreferencesApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "StrongTestPassword123!";
    private static final String TIMEZONE_ERROR = "Timezone must be a valid IANA timezone";
    private static final String PARSE_ERROR = "Request could not be parsed";
    private static final String VALIDATION_ERROR = "Request validation failed";
    private static final String GET_DESCRIPTION = "Returns the authenticated user's theme and timezone preferences. "
            + "When no preference row exists, returns the default theme SYSTEM and timezone UTC without writing a "
            + "row. All authenticated roles can read only their own preferences.";
    private static final String UPDATE_DESCRIPTION = "Replaces the authenticated user's theme and timezone "
            + "preferences and returns them. Theme must be LIGHT, DARK, or SYSTEM; timezone is trimmed and must be "
            + "one of the Java ZoneId available IANA identifiers or UTC. Invalid input returns 400. All "
            + "authenticated roles can update only their own preferences, sessions stay valid, and no audit entry "
            + "is written.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private String adminToken;
    private long adminUserId;

    @BeforeAll
    void signInAdministrator() throws Exception {
        Session session = login("test-admin");
        adminToken = session.token();
        adminUserId = session.userId();
    }

    @Test
    void defaultsAreReturnedWithoutWritingForEveryRoleAndUnauthenticatedCallsFail() throws Exception {
        Account admin = createAccount("pref-default-admin", "ADMIN");
        Account pilot = createAccount("pref-default-pilot", "PILOT");
        Account viewer = createAccount("pref-default-viewer", "VIEWER");
        long totalBefore = preferenceRowCount();
        long auditBefore = auditEntryCount();
        Map<String, Account> callers = Map.of("ADMIN", admin, "PILOT", pilot, "VIEWER", viewer);
        for (Map.Entry<String, Account> caller : callers.entrySet()) {
            JsonNode response = preferencesOk(caller.getValue().token());
            assertEquals("SYSTEM", response.path("theme").asText(), caller.getKey() + " default theme");
            assertEquals("UTC", response.path("timezone").asText(), caller.getKey() + " default timezone");
            assertEquals(0, preferenceRowsFor(caller.getValue().userId()),
                    caller.getKey() + " default read must not write");
        }
        assertEquals(totalBefore, preferenceRowCount(), "default reads must not create rows");
        assertEquals(auditBefore, auditEntryCount(), "default reads must not write audit entries");

        mockMvc.perform(get("/api/me/preferences")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/me/preferences").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"theme\":\"DARK\",\"timezone\":\"Europe/Vienna\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void putCreatesOneRowUpdatesItKeepsSessionsValidAndIsolatesUsers() throws Exception {
        Account pilot = createAccount("pref-put-pilot", "PILOT");
        Account viewer = createAccount("pref-put-viewer", "VIEWER");
        Map<String, Object> adminBefore = userRow(adminUserId);
        long auditBefore = auditEntryCount();

        JsonNode created = preferencesOk(putPreferences(adminToken, "DARK", "  Europe/Vienna  "));
        assertEquals("DARK", created.path("theme").asText());
        assertEquals("Europe/Vienna", created.path("timezone").asText());
        assertEquals(1, preferenceRowsFor(adminUserId), "PUT creates one preference row");
        long preferenceId = preferenceIdFor(adminUserId);
        assertEquals(adminBefore, userRow(adminUserId), "preferences must not change account fields");
        assertEquals(auditBefore, auditEntryCount(), "preferences must not write audit entries");

        assertEquals("Europe/Vienna", preferencesOk(adminToken).path("timezone").asText(),
                "session stays valid after update");
        JsonNode updated = preferencesOk(putPreferences(adminToken, "LIGHT", "America/New_York"));
        assertEquals("LIGHT", updated.path("theme").asText());
        assertEquals("America/New_York", updated.path("timezone").asText());
        assertEquals(1, preferenceRowsFor(adminUserId), "repeated update must not create duplicates");
        assertEquals(preferenceId, preferenceIdFor(adminUserId), "repeated update changes the same row");
        assertEquals(adminBefore, userRow(adminUserId), "repeated update changes no account field");
        assertEquals(auditBefore, auditEntryCount(), "repeated update writes no audit entry");

        List<Map.Entry<String, String>> validThemes = List.of(
                Map.entry("LIGHT", "UTC"),
                Map.entry("DARK", "Europe/Vienna"),
                Map.entry("SYSTEM", "America/New_York"),
                Map.entry("LIGHT", "Etc/UTC"));
        for (Map.Entry<String, String> valid : validThemes) {
            JsonNode response = preferencesOk(putPreferences(viewer.token(), valid.getKey(), valid.getValue()));
            assertEquals(valid.getKey(), response.path("theme").asText());
            assertEquals(valid.getValue(), response.path("timezone").asText());
        }
        JsonNode pilotSet = preferencesOk(putPreferences(pilot.token(), "DARK", "UTC"));
        assertEquals("DARK", pilotSet.path("theme").asText());
        assertEquals("UTC", pilotSet.path("timezone").asText());
        assertEquals("LIGHT", preferencesOk(adminToken).path("theme").asText(),
                "other user updates leave admin preferences unchanged");
        assertEquals("America/New_York", preferencesOk(adminToken).path("timezone").asText());
        assertEquals("DARK", preferencesOk(pilot.token()).path("theme").asText());
        assertEquals("LIGHT", preferencesOk(viewer.token()).path("theme").asText(),
                "viewer keeps its own preference");
        assertNotEquals(preferencesOk(pilot.token()).path("timezone").asText(),
                preferencesOk(viewer.token()).path("timezone").asText(),
                "separate users have separate timezone preferences");
    }

    @Test
    void invalidInputsReturnStandardErrorsAndCreateNoRows() throws Exception {
        Account account = createAccount("pref-invalid", "PILOT");
        List<String> invalidTimezones = List.of("", "   ", "A".repeat(65), "Mars/Olympus", "+02:00", "Z",
                "europe/vienna", "utc", "Europe/Vienna!");
        long rowsBefore = preferenceRowCount();
        for (String timezone : invalidTimezones) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("theme", "DARK");
            body.put("timezone", timezone);
            JsonNode error = errorResponse(json(put("/api/me/preferences"), account.token())
                    .content(MAPPER.writeValueAsString(body)));
            assertStandardError(error, 400);
            assertEquals(TIMEZONE_ERROR, error.path("message").asText(), "timezone message for " + timezone);
            assertTrue(error.path("fieldErrors").isObject(), "fieldErrors for " + timezone);
            assertEquals(TIMEZONE_ERROR, error.path("fieldErrors").path("timezone").asText(),
                    "timezone field error for " + timezone);
        }
        for (String raw : List.of("{\"theme\":\"DARK\"}", "{\"theme\":\"DARK\",\"timezone\":null}")) {
            JsonNode error = errorResponse(json(put("/api/me/preferences"), account.token()).content(raw));
            assertStandardError(error, 400);
            assertEquals(TIMEZONE_ERROR, error.path("message").asText(), "missing timezone message");
            assertEquals(TIMEZONE_ERROR, error.path("fieldErrors").path("timezone").asText(),
                    "missing timezone field error");
        }
        for (String raw : List.of("{\"timezone\":\"UTC\"}", "{\"theme\":null,\"timezone\":\"UTC\"}")) {
            JsonNode error = errorResponse(json(put("/api/me/preferences"), account.token()).content(raw));
            assertStandardError(error, 400);
            assertEquals(VALIDATION_ERROR, error.path("message").asText(), "missing theme message");
            assertTrue(error.path("fieldErrors").has("theme"), "missing theme field error");
        }
        JsonNode parseError = errorResponse(json(put("/api/me/preferences"), account.token())
                .content("{\"theme\":\"NEON\",\"timezone\":\"UTC\"}"));
        assertStandardError(parseError, 400);
        assertEquals(PARSE_ERROR, parseError.path("message").asText(), "unknown theme parse error");
        assertTrue(parseError.path("fieldErrors").isObject());
        assertTrue(parseError.path("fieldErrors").isEmpty());
        assertEquals(rowsBefore, preferenceRowCount(), "invalid requests must not write preference rows");
    }

    @Test
    void contractDocumentsExactOperationsSchemasDefaultsAndDescriptions() throws Exception {
        JsonNode document = tree(mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode preferences = document.path("paths").path("/api/me/preferences");
        assertTrue(preferences.isObject(), "preference path exists");
        JsonNode getOperation = preferences.path("get");
        assertEquals("getMyPreferences", getOperation.path("operationId").asText());
        assertEquals(List.of("Preferences"), textValues(getOperation.path("tags")));
        assertEquals("Get my preferences", getOperation.path("summary").asText());
        assertEquals(GET_DESCRIPTION, getOperation.path("description").asText());
        assertFalse(getOperation.has("requestBody"), "GET documents no request body");
        assertEquals(1, getOperation.path("security").size(), "GET bearer security");
        assertTrue(getOperation.path("security").path(0).has("bearerAuth"));
        assertExactResponseStatuses(getOperation, "#/components/schemas/UserPreferencesResponse");

        JsonNode putOperation = preferences.path("put");
        assertEquals("updateMyPreferences", putOperation.path("operationId").asText());
        assertEquals(List.of("Preferences"), textValues(putOperation.path("tags")));
        assertEquals("Update my preferences", putOperation.path("summary").asText());
        assertEquals(UPDATE_DESCRIPTION, putOperation.path("description").asText());
        assertEquals("#/components/schemas/UserPreferencesRequest", putOperation.path("requestBody").path("content")
                .path("application/json").path("schema").path("$ref").asText());
        assertEquals(1, putOperation.path("security").size(), "PUT bearer security");
        assertTrue(putOperation.path("security").path(0).has("bearerAuth"));
        assertExactResponseStatuses(putOperation, "#/components/schemas/UserPreferencesResponse");

        JsonNode schemas = document.path("components").path("schemas");
        assertPreferenceSchema(schemas.path("UserPreferencesResponse"), false);
        assertPreferenceSchema(schemas.path("UserPreferencesRequest"), true);
        for (String schemaName : List.of("UserPreferencesRequest", "UserPreferencesResponse")) {
            JsonNode theme = schemas.path(schemaName).path("properties").path("theme");
            assertEquals(Set.of("LIGHT", "DARK", "SYSTEM"),
                    new java.util.HashSet<>(textValues(theme.path("enum"))), schemaName + " theme enum");
        }
        assertFalse(schemas.path("UserPreferencesRequest").path("properties").path("timezone").has("format"),
                "request timezone has no format");
        assertFalse(schemas.path("UserPreferencesRequest").path("properties").path("timezone").has("pattern"),
                "request timezone has no pattern");
        assertFalse(schemas.path("BackupDocument").path("properties").has("userPreferences"),
                "backup document excludes preferences");
        assertFalse(schemas.path("BackupDocument").path("properties").has("preferences"),
                "backup document excludes preference properties");
    }

    @Test
    void deletingAUserCascadesItsPreferencesAndRecreatedUserStartsAtDefaults() throws Exception {
        String username = "pref-cascade-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Account account = registerAndRole(username, "PILOT");
        preferencesOk(putPreferences(account.token(), "DARK", "Europe/Vienna"));
        assertEquals(1, preferenceRowsFor(account.userId()), "preference row exists before delete");

        mockMvc.perform(json(delete("/api/users/{id}", account.userId()), adminToken))
                .andExpect(status().isNoContent());
        assertEquals(0, preferenceRowsFor(account.userId()),
                "deleting a user removes its preference row through the database cascade");

        Account recreated = registerAndRole(username, "PILOT");
        JsonNode defaults = preferencesOk(recreated.token());
        assertEquals("SYSTEM", defaults.path("theme").asText(), "recreated user default theme");
        assertEquals("UTC", defaults.path("timezone").asText(), "recreated user default timezone");
        assertEquals(0, preferenceRowsFor(recreated.userId()), "recreated user has no preference row");
    }

    private void assertPreferenceSchema(JsonNode schema, boolean request) {
        assertEquals(Set.of("theme", "timezone"), fieldNames(schema.path("properties")),
                "preference schema properties");
        assertEquals(Set.of("theme", "timezone"), textSet(schema.path("required")), "preference required");
        JsonNode theme = schema.path("properties").path("theme");
        assertEquals("string", theme.path("type").asText(), "theme type");
        assertFalse(theme.path("type").isArray(), "theme is non-null");
        assertEquals(request ? "Theme preference: LIGHT, DARK, or SYSTEM."
                : "Preferred color theme; SYSTEM follows the operating system theme and is the default.",
                theme.path("description").asText(), "theme description");
        JsonNode timezone = schema.path("properties").path("timezone");
        assertEquals("string", timezone.path("type").asText(), "timezone type");
        assertFalse(timezone.path("type").isArray(), "timezone is non-null");
        if (request) {
            assertEquals(1, timezone.path("minLength").intValue(), "timezone minLength");
            assertEquals(64, timezone.path("maxLength").intValue(), "timezone maxLength");
            assertEquals("Trimmed IANA timezone identifier from the Java ZoneId available set, at most 64 "
                    + "characters; blank, unknown, or offset-only values return 400.",
                    timezone.path("description").asText(), "request timezone description");
        } else {
            assertFalse(timezone.has("minLength"));
            assertFalse(timezone.has("maxLength"));
            assertEquals("Preferred IANA timezone identifier; UTC is the default.",
                    timezone.path("description").asText(), "response timezone description");
        }
    }

    private void assertExactResponseStatuses(JsonNode operation, String successSchema) {
        JsonNode responses = operation.path("responses");
        assertEquals(Set.of("200", "400", "401"), fieldNames(responses), "exact response statuses");
        assertEquals(successSchema, responses.path("200").path("content").path("application/json").path("schema")
                .path("$ref").asText(), "200 schema");
        assertEquals("Successful response", responses.path("200").path("description").asText());
        for (String status : List.of("400", "401")) {
            assertEquals("#/components/schemas/ApiErrorResponse", responses.path(status).path("content")
                    .path("application/json").path("schema").path("$ref").asText(), status + " schema");
        }
        assertFalse(responses.has("403"));
        assertFalse(responses.has("404"));
        assertFalse(responses.has("409"));
    }

    private JsonNode preferencesOk(String token) throws Exception {
        return tree(mockMvc.perform(json(get("/api/me/preferences"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode preferencesOk(MockHttpServletRequestBuilder request) throws Exception {
        return tree(mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private MockHttpServletRequestBuilder putPreferences(String token, String theme, String timezone)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("theme", theme);
        body.put("timezone", timezone);
        return json(put("/api/me/preferences"), token).content(MAPPER.writeValueAsString(body));
    }

    private JsonNode errorResponse(MockHttpServletRequestBuilder request) throws Exception {
        String body = mockMvc.perform(request).andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        return tree(body);
    }

    private void assertStandardError(JsonNode error, int status) {
        assertEquals(status, error.path("status").asInt(), "error status");
        assertTrue(error.path("timestamp").isTextual(), "error timestamp");
        assertTrue(error.path("error").isTextual(), "error title");
        assertTrue(error.path("message").isTextual() && !error.path("message").asText().isBlank(),
                "error message");
        assertTrue(error.path("fieldErrors").isObject(), "error fieldErrors");
    }

    private Account createAccount(String prefix, String role) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        return registerAndRole(username, role);
    }

    private Account registerAndRole(String username, String role) throws Exception {
        String response = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("name", username, "username", username,
                                "email", "synthetic-" + username + "@example.org", "password", PASSWORD))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long userId = tree(response).path("userId").longValue();
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), adminToken)
                        .content(MAPPER.writeValueAsString(Map.of("role", role))))
                .andExpect(status().isOk());
        return new Account(username, userId, login(username).token());
    }

    private Session login(String username) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode tree = tree(response);
        return new Session(tree.path("token").asText(), tree.path("userId").longValue());
    }

    private long preferenceRowCount() {
        Long count = jdbc.queryForObject("select count(*) from user_preferences", Long.class);
        return count == null ? 0 : count;
    }

    private long preferenceRowsFor(long userId) {
        Long count = jdbc.queryForObject("select count(*) from user_preferences where user_id = ?", Long.class,
                userId);
        return count == null ? 0 : count;
    }

    private long preferenceIdFor(long userId) {
        Long id = jdbc.queryForObject("select id from user_preferences where user_id = ?", Long.class, userId);
        assertNotNull(id);
        return id;
    }

    private long auditEntryCount() {
        Long count = jdbc.queryForObject("select count(*) from audit_entries", Long.class);
        return count == null ? 0 : count;
    }

    private Map<String, Object> userRow(long userId) {
        return jdbc.queryForMap("select username, name, email, password_hash, role, session_epoch from users"
                + " where id = ?", userId);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token);
    }

    private static JsonNode tree(String payload) throws Exception {
        return MAPPER.readTree(payload);
    }

    private static List<String> textValues(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(value -> values.add(value.asText()));
        return values;
    }

    private static Set<String> fieldNames(JsonNode node) {
        Set<String> names = new java.util.HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private static Set<String> textSet(JsonNode array) {
        assertTrue(array.isArray(), "expected a JSON array");
        Set<String> values = new java.util.HashSet<>();
        array.forEach(value -> {
            assertTrue(value.isTextual(), "array entries must be strings");
            values.add(value.textValue());
        });
        return values;
    }

    private record Session(String token, long userId) {
    }

    private record Account(String username, long userId, String token) {
    }
}
