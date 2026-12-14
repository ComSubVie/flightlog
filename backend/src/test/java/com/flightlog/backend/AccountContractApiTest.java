package com.flightlog.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:account-contract;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AccountContractApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void openApiDescribesAccountEditDeleteLoginAndRegistrationContracts() throws Exception {
        JsonNode document = MAPPER.readTree(mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode schemas = document.path("components").path("schemas");

        JsonNode userResponse = schemas.path("UserResponse");
        assertEquals(Set.of("id", "username", "name", "email", "role"),
                fieldNames(userResponse.path("properties")));
        assertEquals(Set.of("id", "username", "name", "email", "role"),
                textValues(userResponse.path("required")));
        assertTrue(typeList(userResponse.path("properties").path("email")).contains("null"));

        JsonNode updateRequest = schemas.path("UserUpdateRequest");
        assertEquals(Set.of("name", "username", "email", "role", "password"),
                fieldNames(updateRequest.path("properties")));
        assertEquals(Set.of("name", "username", "role"),
                textValues(updateRequest.path("required")));
        assertTrue(typeList(updateRequest.path("properties").path("email")).contains("null"));
        assertFalse(textValues(updateRequest.path("required")).contains("email"));
        assertFalse(textValues(updateRequest.path("required")).contains("password"));

        JsonNode registerRequest = schemas.path("RegisterRequest");
        assertEquals(Set.of("name", "username", "email", "password", "role"),
                fieldNames(registerRequest.path("properties")));
        assertEquals(Set.of("name", "username", "email", "password"),
                textValues(registerRequest.path("required")));
        assertEquals("email", registerRequest.path("properties").path("email").path("format").asText());

        JsonNode loginRequest = schemas.path("LoginRequest");
        assertTrue(loginRequest.path("properties").path("username").path("description").asText()
                .toLowerCase(java.util.Locale.ROOT).contains("email"));

        JsonNode putOperation = document.path("paths").path("/api/users/{id}").path("put");
        JsonNode deleteOperation = document.path("paths").path("/api/users/{id}").path("delete");
        assertEquals(Set.of("200", "400", "401", "403", "404", "409"),
                fieldNames(putOperation.path("responses")));
        assertEquals(Set.of("204", "400", "401", "403", "404", "409"),
                fieldNames(deleteOperation.path("responses")));
        assertEquals(List.of("Users"), textList(putOperation.path("tags")));
        assertEquals(List.of("Users"), textList(deleteOperation.path("tags")));
        assertTrue(putOperation.path("security").isArray());
        assertTrue(deleteOperation.path("security").isArray());
        assertEquals("#/components/schemas/UserUpdateRequest",
                putOperation.path("requestBody").path("content").path("application/json").path("schema")
                        .path("$ref").asText());
        assertEquals("#/components/schemas/UserResponse",
                putOperation.path("responses").path("200").path("content").path("application/json").path("schema")
                        .path("$ref").asText());
        assertFalse(deleteOperation.path("responses").path("204").has("content"));
    }

    private Set<String> fieldNames(JsonNode object) {
        java.util.Set<String> names = new java.util.HashSet<>();
        object.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private Set<String> textValues(JsonNode array) {
        java.util.Set<String> values = new java.util.HashSet<>();
        array.forEach(value -> values.add(value.asText()));
        return values;
    }

    private List<String> textList(JsonNode array) {
        java.util.List<String> values = new java.util.ArrayList<>();
        array.forEach(value -> values.add(value.asText()));
        return values;
    }

    private List<String> typeList(JsonNode property) {
        JsonNode type = property.path("type");
        if (type.isArray()) {
            return textList(type);
        }
        return type.isTextual() ? List.of(type.asText()) : List.of();
    }
}
