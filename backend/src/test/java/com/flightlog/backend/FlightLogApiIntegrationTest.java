package com.flightlog.backend;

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
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-tests;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class FlightLogApiIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void flightListOpenApiDocumentsExactlyTheOptionalQueryParameters() throws Exception {
        String openApi = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> parameters = JsonPath.read(openApi, "$.paths['/api/flights'].get.parameters");

        assertEquals(Set.of("pilotId", "modelId", "airfieldId", "batteryId", "fromDate", "toDate", "page", "size"),
                parameters.stream().map(parameter -> parameter.get("name")).collect(Collectors.toSet()));
        parameters.forEach(parameter -> {
            String name = (String) parameter.get("name");
            assertEquals("query", parameter.get("in"), name + " parameter location");
            assertEquals(Boolean.FALSE, parameter.get("required"), name + " parameter required");
        });
        assertFalse(parameters.stream().anyMatch(parameter -> "filters".equals(parameter.get("name"))));
        assertFalse(parameters.stream().anyMatch(parameter -> Boolean.TRUE.equals(parameter.get("required"))));
        assertEquals(Map.of(
                        "pilotId", List.of("integer", "int64"),
                        "modelId", List.of("integer", "int64"),
                        "airfieldId", List.of("integer", "int64"),
                        "batteryId", List.of("integer", "int64"),
                        "fromDate", List.of("string", "date"),
                        "toDate", List.of("string", "date"),
                        "page", List.of("integer", "int32"),
                        "size", List.of("integer", "int32")),
                parameters.stream().collect(Collectors.toMap(
                        parameter -> (String) parameter.get("name"),
                        parameter -> {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> schema = (Map<String, Object>) parameter.get("schema");
                            return List.of(schema.get("type"), schema.get("format"));
                        })));
    }

    @Test
    void registrationChargeFlightAndRetirementRespectDomainRules() throws Exception {
        String pilotToken = registerPilot("PILOT");
        String adminToken = loginAdmin();
        String pilotJson = mockMvc.perform(authenticated(post("/api/pilots"), pilotToken)
                        .content("""
                                {"name":"Test Pilot","description":"","registration":null}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long pilotId = id(pilotJson);

        String modelJson = mockMvc.perform(authenticated(post("/api/models"), pilotToken)
                        .content("""
                                {"pilotId":%d,"name":"Test Model","buildDate":"2024-01-01","status":"READY","type":"PLANE"}
                                """.formatted(pilotId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long modelId = id(modelJson);

        String airfieldJson = mockMvc.perform(authenticated(post("/api/airfields"), adminToken)
                        .content("""
                                {"name":"Test Field","latitude":51.5,"longitude":-0.12}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long airfieldId = id(airfieldJson);

        String batteryJson = mockMvc.perform(authenticated(post("/api/batteries"), pilotToken)
                        .content("""
                                {"pilotId":%d,"name":"Pack 1","cellCount":3,"capacity":2200,
                                 "cRating":45,"purchaseDate":"2025-01-01"}
                                """.formatted(pilotId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long batteryId = id(batteryJson);
        String secondBatteryJson = mockMvc.perform(authenticated(post("/api/batteries"), pilotToken)
                        .content("""
                                {"pilotId":%d,"name":"Pack 2","cellCount":3,"capacity":2200,
                                 "cRating":45,"purchaseDate":"2025-01-01"}
                                """.formatted(pilotId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long secondBatteryId = id(secondBatteryJson);

        String flightBody = """
                {"pilotId":%d,"airfieldId":%d,"modelId":%d,"batteryIds":[%d,%d],
                 "takeoffAt":"%s","durationSeconds":480,"event":""}
                """.formatted(pilotId, airfieldId, modelId, batteryId, secondBatteryId, Instant.now());
        String flightJson = mockMvc.perform(authenticated(post("/api/flights"), pilotToken)
                        .content(flightBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long flightId = id(flightJson);
        mockMvc.perform(authenticated(get("/api/flights?pilotId=" + pilotId + "&size=10"), pilotToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.content[0].batteryIds.length()").value(2))
                .andExpect(jsonPath("$.content[0].modelImageUrl").value("/api/models/" + modelId + "/image"));
        mockMvc.perform(authenticated(get("/api/pilots?size=100"), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalPages").isNumber());

        mockMvc.perform(authenticated(get("/api/batteries/{id}", batteryId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(0));
        mockMvc.perform(authenticated(get("/api/batteries/{id}", secondBatteryId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(0));

        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", batteryId), pilotToken)
                        .content("""
                                {"chargedAt":"%s","capacityCharged":1800,
                                 "cellVoltages":[3.72,3.71,3.73]}
                                """.formatted(Instant.now())))
                .andExpect(status().isCreated());

        mockMvc.perform(authenticated(get("/api/batteries/{id}", batteryId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(1));
        mockMvc.perform(authenticated(get("/api/batteries/{id}", secondBatteryId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(0));

        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), pilotToken)
                        .content(flightBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), adminToken)
                        .content(flightBody))
                .andExpect(status().isOk());
        mockMvc.perform(authenticated(get("/api/flights/{id}/audit", flightId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(authenticated(post("/api/batteries/{id}/retire", batteryId), pilotToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", batteryId), pilotToken)
                        .content("""
                                {"chargedAt":"%s","capacityCharged":1800,
                                 "cellVoltages":[3.72,3.71,3.73]}
                                """.formatted(Instant.now())))
                .andExpect(status().isConflict());
        mockMvc.perform(authenticated(post("/api/flights"), pilotToken).content(flightBody))
                .andExpect(status().isConflict());
    }

    @Test
    void airfieldCoordinatesAreRequiredBoundedAndReturnedAcrossApi() throws Exception {
        String adminToken = loginAdmin();
        String createdJson = mockMvc.perform(authenticated(post("/api/airfields"), adminToken)
                        .content("""
                                {"name":"Coordinate Field","latitude":-90,"longitude":180}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.latitude").value(-90.0))
                .andExpect(jsonPath("$.longitude").value(180.0))
                .andReturn().getResponse().getContentAsString();
        long airfieldId = id(createdJson);

        mockMvc.perform(authenticated(put("/api/airfields/{id}", airfieldId), adminToken)
                        .content("""
                                {"name":"Coordinate Field Updated","latitude":90,"longitude":-180}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(90.0))
                .andExpect(jsonPath("$.longitude").value(-180.0));
        mockMvc.perform(authenticated(get("/api/airfields/{id}", airfieldId), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(90.0))
                .andExpect(jsonPath("$.longitude").value(-180.0));

        String listJson = mockMvc.perform(authenticated(get("/api/airfields?size=100"), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> airfields = JsonPath.read(listJson, "$.content");
        assertTrue(airfields.stream().anyMatch(airfield -> ((Number) airfield.get("id")).longValue() == airfieldId
                && ((Number) airfield.get("latitude")).doubleValue() == 90.0
                && ((Number) airfield.get("longitude")).doubleValue() == -180.0));

        assertAirfieldValidationError(adminToken, "{\"name\":\"Missing Latitude\",\"longitude\":0}",
                "latitude");
        assertAirfieldValidationError(adminToken, "{\"name\":\"Missing Longitude\",\"latitude\":0}",
                "longitude");
        assertAirfieldValidationError(adminToken,
                "{\"name\":\"Low Latitude\",\"latitude\":-90.01,\"longitude\":0}",
                "latitude");
        assertAirfieldValidationError(adminToken,
                "{\"name\":\"High Latitude\",\"latitude\":90.01,\"longitude\":0}",
                "latitude");
        assertAirfieldValidationError(adminToken,
                "{\"name\":\"Low Longitude\",\"latitude\":0,\"longitude\":-180.01}",
                "longitude");
        assertAirfieldValidationError(adminToken,
                "{\"name\":\"High Longitude\",\"latitude\":0,\"longitude\":180.01}",
                "longitude");
    }

    private void assertAirfieldValidationError(String token, String body, String field) throws Exception {
        mockMvc.perform(authenticated(post("/api/airfields"), token).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Request validation failed"))
                .andExpect(jsonPath("$.fieldErrors." + field).exists());
    }

    @Test
    void registrationIgnoresSuppliedRoleAndPaginationIsBounded() throws Exception {
        String token = registerPilot("ADMIN");
        mockMvc.perform(authenticated(get("/api/pilots?size=101"), token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors").isMap());
        mockMvc.perform(authenticated(get("/api/pilots?page=invalid"), token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request could not be parsed"));
    }

    @Test
    void pilotCannotEditAnotherPilotsProfileAndLastAdminCannotDemoteThemselves() throws Exception {
        String ownerToken = registerPilot(null);
        String otherToken = registerPilot(null);
        String pilotJson = mockMvc.perform(authenticated(post("/api/pilots"), ownerToken)
                        .content("""
                                {"name":"Owned Profile","description":"","registration":null}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long pilotId = id(pilotJson);

        mockMvc.perform(authenticated(put("/api/pilots/{id}", pilotId), otherToken)
                        .content("""
                                {"name":"Unauthorized edit","description":"","registration":null}
                                """))
                .andExpect(status().isForbidden());

        String adminToken = loginAdmin();
        mockMvc.perform(authenticated(patch("/api/users/1/role"), adminToken)
                        .content("""
                                {"role":"PILOT"}
                                """))
                .andExpect(MockMvcResultMatchers.status().isConflict());
    }

    @Test
    void modelStatusesMaintenanceCorrectionAndCommentsRemainAuditable() throws Exception {
        String pilotToken = registerPilot(null);
        String adminToken = loginAdmin();
        String pilotJson = mockMvc.perform(authenticated(post("/api/pilots"), pilotToken)
                        .content("""
                                {"name":"History Pilot","description":"","registration":null}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long pilotId = id(pilotJson);
        String modelJson = mockMvc.perform(authenticated(post("/api/models"), pilotToken)
                        .content("""
                                {"pilotId":%d,"name":"History Model","buildDate":"2024-01-01","status":"BUILDING","type":"DRONE"}
                                """.formatted(pilotId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long modelId = id(modelJson);

        for (String modelStatus : new String[] {"BUILDING", "READY", "MAINTENANCE_NEEDED", "CRASHED"}) {
            mockMvc.perform(authenticated(patch("/api/models/{id}/status", modelId), pilotToken)
                            .content("{\"status\":\"" + modelStatus + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(modelStatus));
        }

        String maintenanceJson = mockMvc.perform(authenticated(post("/api/models/{id}/maintenance", modelId), pilotToken)
                        .content("""
                                {"date":"2025-03-01","testEntry":false}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long maintenanceId = id(maintenanceJson);
        mockMvc.perform(authenticated(put("/api/maintenance/{id}", maintenanceId), pilotToken)
                        .content("""
                                {"date":"2025-03-02","testEntry":true}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticated(put("/api/maintenance/{id}", maintenanceId), adminToken)
                        .content("""
                                {"date":"2025-03-02","testEntry":true}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.testEntry").value(true));
        mockMvc.perform(authenticated(get("/api/maintenance/{id}/audit", maintenanceId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(authenticated(post("/api/models/{id}/comments", modelId), pilotToken)
                        .content("""
                                {"text":"Inspection complete"}
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(authenticated(get("/api/models/{id}/comments", modelId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].text").value("Inspection complete"));
        mockMvc.perform(authenticated(get("/api/models/{id}/audit", modelId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(6));
    }

    private String registerPilot(String role) throws Exception {
        String username = "pilot" + UUID.randomUUID().toString().replace("-", "");
        String roleProperty = role == null ? "" : ",\"role\":\"" + role + "\"";
        String body = "{\"username\":\"" + username + "\",\"password\":\"PilotPassword123!\""
                + roleProperty + "}";
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("PILOT"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private String loginAdmin() throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"test-admin","password":"StrongTestPassword123!"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON);
    }

    private long id(String json) {
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }
}