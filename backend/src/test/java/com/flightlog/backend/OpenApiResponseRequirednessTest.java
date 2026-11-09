package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
