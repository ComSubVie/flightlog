package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-openapi-required;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class OpenApiResponseRequirednessTest {
    @Autowired
    private MockMvc mockMvc;

    private String openApi;

    @BeforeEach
    void loadOpenApi() throws Exception {
        openApi = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void airfieldPilotIdParameterDocumentsRoleBehavior() throws Exception {
        JsonNode parameters = new ObjectMapper().readTree(openApi)
                .path("paths").path("/api/airfields").path("get").path("parameters");
        JsonNode pilotId = null;
        for (JsonNode parameter : parameters) {
            if ("pilotId".equals(parameter.path("name").asText())) {
                pilotId = parameter;
                break;
            }
        }
        assertNotNull(pilotId, "GET /api/airfields must document pilotId");
        assertEquals("pilotId", pilotId.path("name").asText());
        assertEquals("query", pilotId.path("in").asText());
        assertTrue(pilotId.has("required"), "OpenAPI must state that pilotId is optional");
        assertTrue(pilotId.path("required").isBoolean());
        assertFalse(pilotId.path("required").booleanValue());
        assertEquals("integer", pilotId.path("schema").path("type").asText());
        assertEquals("int64", pilotId.path("schema").path("format").asText());

        JsonNode descriptionNode = pilotId.get("description");
        assertNotNull(descriptionNode, "pilotId must explain role behavior and fallback");
        assertTrue(descriptionNode.isTextual());
        String description = descriptionNode.textValue();
        assertTrue(description.contains("ADMIN receives all airfields"));
        assertTrue(description.contains("VIEWER receives public airfields"));
        assertTrue(description.contains("A PILOT receives public airfields"));
        assertTrue(description.contains("owner-visible and explicitly shared airfields"));
        assertTrue(description.contains("omitted, unknown, or unmanaged"));
        assertTrue(description.contains("all profiles the PILOT currently manages"));
        assertTrue(description.contains("public airfields only if no profiles are managed"));
        assertTrue(description.contains("does not grant access"));
    }

    @Test
    void apiErrorResponseRequiresEveryAlwaysEmittedField() {
        assertRequired("ApiErrorResponse", "timestamp", "status", "error", "message", "fieldErrors");
    }

    @Test
    void nullablePilotResponseFieldsAreRequiredButRemainNullable() {
        assertRequired("PilotResponse", "id", "name", "description", "registration", "managerIds");
        assertEquals(List.of("string", "null"), JsonPath.read(openApi,
                "$.components.schemas.PilotResponse.properties.description.type"));
        assertEquals(List.of("string", "null"), JsonPath.read(openApi,
                "$.components.schemas.PilotResponse.properties.registration.type"));
        assertEquals("string", JsonPath.read(openApi, "$.components.schemas.PilotResponse.properties.name.type"));
    }

    @Test
    void paginatedResponsesRequirePagingFields() {
        assertRequired("PageResponsePilotResponse", "content", "page", "size", "totalElements", "totalPages");
    }

    @Test
    void everyResponseSchemaRequiresAllOfItsProperties() {
        Map<String, Object> schemas = JsonPath.read(openApi, "$.components.schemas");
        int checked = 0;
        for (String name : schemas.keySet()) {
            if (name.endsWith("Response")) {
                Map<String, Object> properties = JsonPath.read(openApi,
                        "$.components.schemas." + name + ".properties");
                assertEquals(properties.keySet(), Set.copyOf(required(name)), name);
                checked++;
            }
        }
        assertTrue(checked > 10);
    }

    @Test
    void requestSchemasKeepTheirExistingRequiredness() {
        assertEquals(Set.of("username", "password"), Set.copyOf(required("LoginRequest")));
        assertEquals(Set.of("name"), Set.copyOf(required("PilotRequest")));
        List<String> flightRequired = required("FlightRequest");
        assertTrue(flightRequired.contains("durationSeconds"));
        assertFalse(flightRequired.contains("event"));
    }

    private void assertRequired(String schemaName, String... fields) {
        assertEquals(Set.of(fields), Set.copyOf(required(schemaName)), schemaName);
    }

    private List<String> required(String schemaName) {
        return JsonPath.read(openApi, "$.components.schemas." + schemaName + ".required");
    }
}
