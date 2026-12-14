package com.flightlog.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=legacy@example.org",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:email-shaped-bootstrap;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class EmailShapedBootstrapLoginApiTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void emailShapedBootstrapUsernameIssuesTokenValidForProtectedRequests() throws Exception {
        String name = jdbcTemplate.queryForObject("select name from users where username = 'legacy@example.org'",
                String.class);
        org.junit.jupiter.api.Assertions.assertEquals("legacy@example.org", name);
        org.junit.jupiter.api.Assertions.assertNull(
                jdbcTemplate.queryForObject("select email from users where username = 'legacy@example.org'",
                        String.class));

        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "legacy@example.org",
                                "password", "StrongTestPassword123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("legacy@example.org"))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(response, "$.token");

        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void registrationEmailEqualToBootstrapUsernameReachesCrossFieldCollisionRuleWithoutWrites() throws Exception {
        long usersBefore = jdbcTemplate.queryForObject("select count(*) from users", Long.class);

        // Positive control: the same registration succeeds when its email does not collide with the
        // email-shaped bootstrap username.
        String uniqueUsername = "pilot-" + java.util.UUID.randomUUID().toString().replace("-", "");
        String uniqueEmail = "unique-" + java.util.UUID.randomUUID() + "@example.org";
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", uniqueUsername, "username", uniqueUsername, "email", uniqueEmail,
                                "password", "PilotPassword123!"))))
                .andExpect(status().isCreated());
        assertEquals(usersBefore + 1, jdbcTemplate.queryForObject("select count(*) from users", Long.class));

        // The registration whose email equals the existing email-shaped username must reach the
        // cross-field rule and be rejected as a conflict without writing a user.
        String collidingUsername = "collide-" + java.util.UUID.randomUUID().toString().replace("-", "");
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", collidingUsername, "username", collidingUsername,
                                "email", "legacy@example.org", "password", "PilotPassword123!"))))
                .andExpect(status().isConflict());
        assertEquals(usersBefore + 1, jdbcTemplate.queryForObject("select count(*) from users", Long.class));
    }

    private String json(Map<String, Object> body) {
        return com.jayway.jsonpath.Configuration.defaultConfiguration().jsonProvider().toJson(body);
    }
}
