package com.flightlog.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jayway.jsonpath.JsonPath;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:account-admin-operations;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AccountAdminOperationsApiTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void administratorsEditAccountsAndEnforceValidationWithoutSecretDisclosure() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered pilot = registerPilot();
        Registered viewer = registerPilot();
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", viewer.userId()), admin)
                        .content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isOk());
        String viewerToken = loginToken(viewer.username(), "PilotPassword123!");

        Map<String, Object> edit = new LinkedHashMap<>(Map.of(
                "name", "Renamed Pilot", "username", pilot.username(), "email", "renamed-" + UUID.randomUUID()
                        + "@example.org", "role", "PILOT"));
        String updated = mockMvc.perform(authenticated(put("/api/users/{id}", pilot.userId()), admin)
                        .content(json(edit)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed Pilot"))
                .andExpect(jsonPath("$.email").value(edit.get("email")))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertFalse(updated.contains("password"), "account responses must never expose password values");

        mockMvc.perform(authenticated(put("/api/users/{id}", pilot.userId()), viewerToken)
                        .content(json(edit)))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticated(put("/api/users/{id}", pilot.userId()),
                        loginToken(pilot.username(), "PilotPassword123!")).content(json(edit)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/users/{id}", pilot.userId()).content(json(edit)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(authenticated(put("/api/users/{id}", Long.MAX_VALUE), admin).content(json(edit)))
                .andExpect(status().isNotFound());

        mockMvc.perform(authenticated(put("/api/users/{id}", pilot.userId()), admin)
                        .content(json(with(edit, "email", "not-an-email"))))
                .andExpect(status().isBadRequest());
        String otherEmail = "other-" + UUID.randomUUID() + "@example.org";
        registerWithEmail(otherEmail);
        mockMvc.perform(authenticated(put("/api/users/{id}", pilot.userId()), admin)
                        .content(json(with(edit, "email", otherEmail))))
                .andExpect(status().isConflict());

        long auditsBefore = auditCountFor(pilot.userId());
        assertFalse(updated.contains("password"));
        List<String> summaries = jdbcTemplate.queryForList(
                "select summary from audit_entries where entity_type = 'USER' and entity_id = ?", String.class,
                pilot.userId());
        assertFalse(summaries.stream().anyMatch(summary -> summary.contains("PilotPassword123!")),
                "no audit entry may contain a plaintext password");
        assertEquals(auditsBefore, auditCountFor(pilot.userId()));
    }

    @Test
    void passwordAndRoleChangesInvalidateSessionsButNameOnlyDoesNot() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered pilot = registerPilot();
        String oldToken = loginToken(pilot.username(), "PilotPassword123!");

        Map<String, Object> nameOnly = editBody(pilot, "New Name Only", pilot.username(), pilot.email(), "PILOT");
        mockMvc.perform(authenticated(put("/api/users/{id}", pilot.userId()), admin).content(json(nameOnly)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/pilots").header("Authorization", bearer(oldToken)))
                .andExpect(status().isOk());

        String newPassword = "ChangedPassword123!";
        Map<String, Object> passwordChange = editBody(pilot, "New Name Only", pilot.username(),
                nameOnly.get("email").toString(), "PILOT");
        passwordChange.put("password", newPassword);
        mockMvc.perform(authenticated(put("/api/users/{id}", pilot.userId()), admin).content(json(passwordChange)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/pilots").header("Authorization", bearer(oldToken)))
                .andExpect(status().isUnauthorized());
        loginToken(pilot.username(), newPassword);

        String secondToken = loginToken(pilot.username(), newPassword);
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", pilot.userId()), admin)
                        .content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/pilots").header("Authorization", bearer(secondToken)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void putRoleChangesEnforceLastAdministratorDemoteSafeguard() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered secondAdmin = registerPilot();
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", secondAdmin.userId()), admin)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk());
        String secondAdminToken = loginToken(secondAdmin.username(), "PilotPassword123!");

        // Positive control: with two administrators, self-demotion through PUT succeeds.
        Map<String, Object> demoteSecond = editBodyForUsername(secondAdmin.username(), secondAdmin.username(),
                secondAdmin.email(), "PILOT");
        mockMvc.perform(authenticated(put("/api/users/{id}", secondAdmin.userId()), secondAdminToken)
                        .content(json(demoteSecond)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("PILOT"));

        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from users where role = 'ADMIN'",
                Integer.class));
        Map<String, Object> demoteLast = editBodyForUsername("test-admin", "test-admin", null, "PILOT");
        mockMvc.perform(authenticated(put("/api/users/{id}", testAdminId()), admin)
                        .content(json(demoteLast)))
                .andExpect(status().isConflict());
        assertEquals("ADMIN", jdbcTemplate.queryForObject("select role from users where id = ?", String.class,
                testAdminId()));
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from users where role = 'ADMIN'",
                Integer.class));
    }

    @Test
    void blankPasswordOnEditLeavesExistingPasswordUnchanged() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered pilot = registerPilot();
        Map<String, Object> edit = editBody(pilot, "Unchanged Password", pilot.username(),
                "unchanged-" + UUID.randomUUID() + "@example.org", "PILOT");
        edit.put("password", "   ");
        mockMvc.perform(authenticated(put("/api/users/{id}", pilot.userId()), admin).content(json(edit)))
                .andExpect(status().isOk());
        loginToken(pilot.username(), "PilotPassword123!");

        edit.put("password", "short");
        mockMvc.perform(authenticated(put("/api/users/{id}", pilot.userId()), admin).content(json(edit)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
        loginToken(pilot.username(), "PilotPassword123!");
    }

    @Test
    void deletesAccountsUnderSafeguardsAndRejectsReusedOldTokens() throws Exception {
        String admin = loginToken("test-admin", "StrongTestPassword123!");
        Registered secondAdmin = registerPilot();
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", secondAdmin.userId()), admin)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk());
        String secondAdminToken = loginToken(secondAdmin.username(), "PilotPassword123!");
        Registered nonAdmin = registerPilot();
        String nonAdminToken = loginToken(nonAdmin.username(), "PilotPassword123!");

        Registered victim = registerPilot();
        String victimOldToken = loginToken(victim.username(), "PilotPassword123!");

        mockMvc.perform(delete("/api/users/{id}", victim.userId()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(authenticated(delete("/api/users/{id}", victim.userId()), nonAdminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticated(delete("/api/users/{id}", victim.userId()), victimOldToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticated(delete("/api/users/{id}", Long.MAX_VALUE), admin))
                .andExpect(status().isNotFound());

        long pilotId = createPilotManagedBy(victim.userId(), victimOldToken);
        mockMvc.perform(authenticated(delete("/api/users/{id}", victim.userId()), secondAdminToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/pilots").header("Authorization", bearer(victimOldToken)))
                .andExpect(status().isUnauthorized());
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from pilot_managers where user_id = ?", Integer.class, victim.userId()));
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from pilots where id = ?", Integer.class,
                pilotId));

        Registered reused = registerPilotWithUsername(victim.username());
        assertEquals(victim.username(), reused.username());
        mockMvc.perform(get("/api/pilots").header("Authorization", bearer(victimOldToken)))
                .andExpect(status().isUnauthorized());
        loginToken(victim.username(), "PilotPassword123!");

        mockMvc.perform(authenticated(delete("/api/users/{id}", secondAdmin.userId()), secondAdminToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(authenticated(delete("/api/users/{id}", testAdminId()), admin))
                .andExpect(status().isConflict());
    }

    private long createPilotManagedBy(long userId, String token) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/pilots"), token)
                        .content("{\"name\":\"Managed Pilot " + UUID.randomUUID() + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private Registered registerPilot() throws Exception {
        String username = "pilot-" + UUID.randomUUID().toString().replace("-", "");
        return register(username, "PilotPassword123!", "synthetic-" + username + "@example.org");
    }

    private Registered registerPilotWithEmail(String email) throws Exception {
        String username = "pilot-" + UUID.randomUUID().toString().replace("-", "");
        return register(username, "PilotPassword123!", email);
    }

    private Registered registerPilotWithUsername(String username) throws Exception {
        return register(username, "PilotPassword123!", "synthetic-" + username + "@example.org");
    }

    private void registerWithEmail(String email) throws Exception {
        String username = "email-" + UUID.randomUUID().toString().replace("-", "");
        register(username, "PilotPassword123!", email);
    }

    private Registered register(String username, String password, String email) throws Exception {
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", username, "username", username, "email", email,
                                "password", password))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Registered(username, JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue(), email);
    }

    private String loginToken(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private String pilotTokenFor(Registered pilot) {
        return pilot.token();
    }

    private long testAdminId() {
        return jdbcTemplate.queryForObject("select id from users where username = 'test-admin'", Long.class);
    }

    private long auditCountFor(long userId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from audit_entries where entity_type = 'USER' and entity_id = ?", Long.class,
                userId);
    }

    private Map<String, Object> editBody(Registered pilot, String name, String username, String email, String role) {
        return new LinkedHashMap<>(Map.of("name", name, "username", username, "email", email, "role", role));
    }

    private Map<String, Object> editBodyForUsername(String name, String username, String email, String role) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("username", username);
        body.put("email", email);
        body.put("role", role);
        return body;
    }

    private Map<String, Object> with(Map<String, Object> base, String field, Object value) {
        Map<String, Object> copy = new LinkedHashMap<>(base);
        copy.put(field, value);
        return copy;
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder authenticated(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String token) {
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
