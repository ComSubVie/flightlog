package com.flightlog.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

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
        "spring.datasource.url=jdbc:h2:mem:account-login-identifiers;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AccountLoginIdentifiersApiTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void registersAndAuthenticatesByUsernameAndMixedCaseEmailIncludingPlusAddress() throws Exception {
        String username = "pilot-" + UUID.randomUUID().toString().replace("-", "");
        String email = "Pilot+Club@" + UUID.randomUUID().toString().replace("-", "") + ".example.org";
        String password = "PilotPassword123!";
        String registerBody = json(new LinkedHashMap<>(Map.of(
                "name", "Pilot Name", "username", username, "email", email, "password", password)));
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("PILOT"))
                .andExpect(jsonPath("$.username").value(username))
                .andReturn().getResponse().getContentAsString();

        long userId = ((Number) JsonPath.read(response, "$.userId")).longValue();
        assertEquals(username, jdbcTemplate.queryForObject("select username from users where id = ?",
                String.class, userId));
        assertEquals(email, jdbcTemplate.queryForObject("select email from users where id = ?",
                String.class, userId));

        String token = loginToken(username, password);
        String lowerEmailToken = loginToken(email.toLowerCase(java.util.Locale.ROOT), password);
        String upperEmailToken = loginToken(email.toUpperCase(java.util.Locale.ROOT), password);

        for (String candidate : new String[] {token, lowerEmailToken, upperEmailToken}) {
            mockMvc.perform(get("/api/pilots").header("Authorization", bearer(candidate)))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void preservesExactUsernameMatchingAndRejectsCrossFieldAndDuplicateEmailsWithoutWrites() throws Exception {
        long usersBefore = userCount();
        String firstUsername = "Exact-" + UUID.randomUUID().toString().replace("-", "");
        register(firstUsername, "PilotPassword123!", "first-" + UUID.randomUUID() + "@example.org");
        String secondUsername = "Exact-" + UUID.randomUUID().toString().replace("-", "");
        register(secondUsername, "PilotPassword123!", "second-" + UUID.randomUUID() + "@example.org");

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", firstUsername.toLowerCase(java.util.Locale.ROOT),
                                "password", "PilotPassword123!"))))
                .andExpect(status().isUnauthorized());

        String duplicateEmail = "dup-" + UUID.randomUUID() + "@example.org";
        String first = "dup-a-" + UUID.randomUUID();
        register(first, "PilotPassword123!", duplicateEmail);
        long before = userCount();
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Second", "username", "dup-b-" + UUID.randomUUID(),
                                "email", duplicateEmail.toUpperCase(java.util.Locale.ROOT),
                                "password", "PilotPassword123!"))))
                .andExpect(status().isConflict());
        assertEquals(before, userCount());

        String colliding = "collide-" + UUID.randomUUID() + "@example.org";
        long crossBefore = userCount();
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Cross", "username", colliding,
                                "email", "other-" + UUID.randomUUID() + "@example.org",
                                "password", "PilotPassword123!"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.username").exists());
        assertEquals(crossBefore, userCount());
        assertEquals(usersBefore + 3, userCount());
    }

    @Test
    void registrationRequiresNameEmailAndValidValuesWithoutWritingRecords() throws Exception {
        long before = userCount();
        for (Map<String, ?> body : List.of(
                Map.of("username", "missing-name-" + UUID.randomUUID(), "email",
                        "missing-name@example.org", "password", "PilotPassword123!"),
                Map.of("name", "Missing email", "username", "missing-email-" + UUID.randomUUID(),
                        "password", "PilotPassword123!"),
                Map.of("name", "Bad email", "username", "bad-email-" + UUID.randomUUID(),
                        "email", "not-an-email", "password", "PilotPassword123!"),
                Map.of("name", " ", "username", "blank-name-" + UUID.randomUUID(),
                        "email", "blank-name@example.org", "password", "PilotPassword123!"),
                Map.of("name", "Bad username", "username", "bad name!", "email",
                        "bad-username@example.org", "password", "PilotPassword123!"))) {
            mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(body)))
                    .andExpect(status().isBadRequest());
        }
        for (String username : List.of("bad name", "abc ", " abc", "abc@", "abc\n")) {
            Map<String, Object> body = Map.of(
                    "name", "Invalid username", "username", username,
                    "email", "invalid-username-" + UUID.randomUUID() + "@example.org",
                    "password", "PilotPassword123!");
            mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(body)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.fieldErrors.username").exists());
        }
        for (String email : List.of("junk a@b.co junk", " a@b.co", "a@b.co ", "a@b.co\n")) {
            Map<String, Object> body = Map.of(
                    "name", "Invalid email", "username", "invalid-email-" + UUID.randomUUID(),
                    "email", email, "password", "PilotPassword123!");
            mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(body)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.fieldErrors.email").exists());
        }
        assertEquals(before, userCount());
    }

    private void register(String username, String password, String email) throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", username, "username", username, "email", email,
                                "password", password))))
                .andExpect(status().isCreated());
    }

    private String loginToken(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private long userCount() {
        return jdbcTemplate.queryForObject("select count(*) from users", Long.class);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String json(Map<String, ?> body) {
        return com.jayway.jsonpath.Configuration.defaultConfiguration().jsonProvider().toJson(body);
    }
}
