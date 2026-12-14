package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.flightlog.backend.auth.PasswordLimits;
import com.flightlog.backend.security.AdminSeeder;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.mockito.Mockito;
import org.springframework.boot.ApplicationArguments;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-password-limit;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class PasswordByteLimitApiTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private UserAccountRepository userRepository;

    @MockitoSpyBean
    private PasswordEncoder passwordEncoder;

    @Test
    void registrationEnforcesUtf8ByteLimitAtPublicHttpBoundary() throws Exception {
        String ascii72 = "a".repeat(72);
        register("ascii72", ascii72).andExpect(status().isCreated());
        register("ascii73", "a".repeat(73))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());

        String mixed72 = "😀".repeat(17) + "abcd";
        assertEquals(72, mixed72.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
        register("mixed72", mixed72).andExpect(status().isCreated());

        // The last two-byte code point crosses the 72-byte boundary: the prefix is 71 bytes.
        String crossing = "😀".repeat(17) + "abc" + "é";
        assertEquals(73, crossing.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
        register("crossing", crossing)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void loginRejectsTooManyBytesBeforeLookupAndKeepsExistingCredentialBehavior() throws Exception {
        register("loginboundary", "LoginPassword123").andExpect(status().isCreated());

        clearInvocations(userRepository, passwordEncoder);
        mockMvc.perform(json(post("/api/auth/login"), """
                        {"username":"not-looked-up","password":"%s"}
                        """.formatted("😀".repeat(19))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
        verify(userRepository, never()).findByUsername(anyString());
        verify(passwordEncoder, never()).matches(anyString(), anyString());

        mockMvc.perform(json(post("/api/auth/login"), """
                        {"username":"loginboundary","password":"IncorrectPassword"}
                        """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(json(post("/api/auth/login"), """
                        {"username":"loginboundary","password":"LoginPassword123"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void generatedOpenApiDescribesByteRuleAndExistingRequestConstraintsAndErrors() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertPasswordSchema(document, "RegisterRequest", 8, 100);
        assertPasswordSchema(document, "LoginRequest", 1, null);
        assertEquals("#/components/schemas/ApiErrorResponse",
                JsonPath.read(document, "$.paths['/api/auth/register'].post.responses['400'].content"
                        + "['application/json'].schema['$ref']"));
        assertEquals("#/components/schemas/ApiErrorResponse",
                JsonPath.read(document, "$.paths['/api/auth/login'].post.responses['400'].content"
                        + "['application/json'].schema['$ref']"));
    }

    @Test
    void bootstrapAdminAccepts72BytesAndFailsAt73BeforeLookupOrEncoding() {
        UserAccountRepository repository = Mockito.mock(UserAccountRepository.class);
        PasswordEncoder encoder = Mockito.mock(PasswordEncoder.class);
        Mockito.when(repository.findByUsername("bootstrap")).thenReturn(Optional.empty());
        Mockito.when(encoder.encode("a".repeat(72))).thenReturn("encoded");
        AdminSeeder validSeeder = new AdminSeeder(repository, encoder, "bootstrap", "a".repeat(72));

        validSeeder.run(Mockito.mock(ApplicationArguments.class));
        verify(encoder).encode("a".repeat(72));
        verify(repository).save(Mockito.any(UserAccount.class));

        Mockito.clearInvocations(repository, encoder);
        AdminSeeder invalidSeeder = new AdminSeeder(repository, encoder, "bootstrap", "a".repeat(73));
        IllegalStateException error = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> invalidSeeder.run(Mockito.mock(ApplicationArguments.class)));
        assertTrue(error.getMessage().contains("72 UTF-8 bytes"));
        verify(repository, never()).findByUsername(anyString());
        verify(repository, never()).save(Mockito.any());
        verify(encoder, never()).encode(anyString());
    }

    @Test
    void bootstrapAdminRejectsOverLimitWhitespaceBeforeRepositoryOrEncoderCalls() {
        UserAccountRepository repository = Mockito.mock(UserAccountRepository.class);
        PasswordEncoder encoder = Mockito.mock(PasswordEncoder.class);
        AdminSeeder seeder = new AdminSeeder(repository, encoder, "bootstrap", " ".repeat(73));

        IllegalStateException error = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> seeder.run(Mockito.mock(ApplicationArguments.class)));
        assertTrue(error.getMessage().contains("72 UTF-8 bytes"));
        Mockito.verifyNoInteractions(repository, encoder);
    }

    @Test
    void mixedWidthByteCounterMeasuresEncodedBytesNotCharacters() {
        assertTrue(PasswordLimits.isWithinUtf8ByteLimit("😀".repeat(18)));
        assertFalse(PasswordLimits.isWithinUtf8ByteLimit("😀".repeat(17) + "abc" + "é"));
        assertEquals(36, "😀".repeat(18).length());
        assertEquals(73, ("😀".repeat(17) + "abc" + "é")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
    }

    private org.springframework.test.web.servlet.ResultActions register(String username, String password)
            throws Exception {
        return mockMvc.perform(json(post("/api/auth/register"),
                "{\"name\":\"" + username + "\",\"username\":\"" + username
                        + "\",\"email\":\"synthetic-" + username + "@example.org\",\"password\":\"" + password
                        + "\"}"));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private void assertPasswordSchema(String document, String requestName, int minLength, Integer maxLength) {
        String propertyPath = "$.components.schemas." + requestName + ".properties.password";
        assertEquals(minLength, ((Number) JsonPath.read(document, propertyPath + ".minLength")).intValue());
        @SuppressWarnings("unchecked")
        Map<String, Object> property = JsonPath.read(document, propertyPath);
        @SuppressWarnings("unchecked")
        Map<String, Object> schema = JsonPath.read(document, "$.components.schemas." + requestName);
        @SuppressWarnings("unchecked")
        java.util.List<String> required = (java.util.List<String>) schema.get("required");
        assertTrue(required.contains("password"));
        Pattern nonblank = Pattern.compile((String) property.get("pattern"));
        assertFalse(nonblank.matcher(" \t\n").find());
        assertTrue(nonblank.matcher("valid").find());
        if (maxLength != null) {
            assertEquals(maxLength, ((Number) property.get("maxLength")).intValue());
        } else {
            assertFalse(property.containsKey("maxLength"));
        }
        String description = (String) property.get("description");
        assertTrue(description.contains("72 UTF-8 bytes"));
        assertFalse(property.containsKey("maxLength") && ((Number) property.get("maxLength")).intValue() == 72);
    }
}
