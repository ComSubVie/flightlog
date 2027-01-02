package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-pilot-model-summary;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class PilotModelFlightSummaryApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "StrongTestPassword123!";
    private static final Set<String> FLIGHT_SUMMARY_SCHEMAS = Set.of("AirfieldResponse", "PilotResponse",
            "ModelResponse",
            "FlightDayResponse", "FlightStatisticsAirfieldRankingResponse", "FlightStatisticsBatteryResponse",
            "FlightStatisticsMonthResponse", "FlightStatisticsPeriodResponse", "FlightStatisticsRankingResponse",
            "FlightStatisticsSummaryResponse", "FlightStatisticsYearResponse");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void pilotAndModelSummariesCountExactlyEveryFlightForEveryRole() throws Exception {
        String admin = loginAdmin();
        Account managerAccount = createAccount("summary-manager");
        Account viewerAccount = createAccount("summary-viewer");
        role(admin, managerAccount.userId(), "PILOT");
        role(admin, viewerAccount.userId(), "VIEWER");
        String pilotToken = login(managerAccount.username(), PASSWORD);
        String viewerToken = login(viewerAccount.username(), PASSWORD);

        long pilotA = createPilot(admin, "Summary pilot A");
        long pilotB = createPilot(admin, "Summary pilot B");
        long emptyPilot = createPilot(admin, "Summary empty pilot");
        long modelA = createModel(admin, pilotA, "Summary model A");
        long modelB = createModel(admin, pilotB, "Summary model B");
        long emptyModel = createModel(admin, pilotA, "Summary empty model");
        long sharedModel = createModel(admin, pilotA, "Summary shared model");
        associatePilot(admin, sharedModel, pilotB);

        long publicField = createAirfield(admin, "Summary public field", null, "PUBLIC");
        long privateField = createAirfield(admin, "Summary private field", pilotB, "PRIVATE");
        mockMvc.perform(json(get("/api/airfields/{id}", privateField), viewerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/airfields/{id}", privateField), pilotToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/airfields/{id}", privateField), admin))
                .andExpect(status().isOk());

        createFlight(admin, pilotA, publicField, modelA, "2001-01-01T10:00:00Z", 30, 1);
        createFlight(admin, pilotA, privateField, modelA, "2026-02-02T10:00:00Z", 45, 4);
        createFlight(admin, pilotA, publicField, modelA, "2035-03-03T10:00:00Z", 90, 2);
        createFlight(admin, pilotB, publicField, modelB, "2002-01-01T10:00:00Z", 120, 1);
        createFlight(admin, pilotA, publicField, sharedModel, "2027-01-01T10:00:00Z", 60, 1);
        createFlight(admin, pilotB, publicField, sharedModel, "2027-01-02T10:00:00Z", 55, 1);

        Map<String, String> callers = Map.of("ADMIN", admin, "PILOT", pilotToken, "VIEWER", viewerToken);
        for (Map.Entry<String, String> caller : callers.entrySet()) {
            String role = caller.getKey();
            String token = caller.getValue();
            String pilotsList = mockMvc.perform(json(get("/api/pilots").param("size", "100"), token))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertSummary(findRow(pilotsList, pilotA, role + " pilot list A"), 4, 225, role + " pilot list A");
            assertSummary(findRow(pilotsList, pilotB, role + " pilot list B"), 2, 175, role + " pilot list B");
            assertSummary(findRow(pilotsList, emptyPilot, role + " pilot list empty"), 0, 0,
                    role + " pilot list empty");
            assertLastFlightDate(findRow(pilotsList, pilotA, role + " pilot list A"), "2035-03-03",
                    role + " pilot list A");
            assertLastFlightDate(findRow(pilotsList, pilotB, role + " pilot list B"), "2027-01-02",
                    role + " pilot list B");
            assertLastFlightDate(findRow(pilotsList, emptyPilot, role + " pilot list empty"), null,
                    role + " pilot list empty");
            assertSummary(detail("/api/pilots/{id}", pilotA, token, role + " pilot detail A"), 4, 225,
                    role + " pilot detail A");
            assertSummary(detail("/api/pilots/{id}", pilotB, token, role + " pilot detail B"), 2, 175,
                    role + " pilot detail B");
            assertSummary(detail("/api/pilots/{id}", emptyPilot, token, role + " pilot detail empty"), 0, 0,
                    role + " pilot detail empty");
            assertLastFlightDate(detail("/api/pilots/{id}", pilotA, token, role + " pilot detail A"),
                    "2035-03-03", role + " pilot detail A");
            assertLastFlightDate(detail("/api/pilots/{id}", pilotB, token, role + " pilot detail B"),
                    "2027-01-02", role + " pilot detail B");
            assertLastFlightDate(detail("/api/pilots/{id}", emptyPilot, token, role + " pilot detail empty"),
                    null, role + " pilot detail empty");

            String modelsList = mockMvc.perform(json(get("/api/models").param("size", "100"), token))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertSummary(findRow(modelsList, modelA, role + " model list A"), 3, 165, role + " model list A");
            assertSummary(findRow(modelsList, modelB, role + " model list B"), 1, 120, role + " model list B");
            assertSummary(findRow(modelsList, emptyModel, role + " model list empty"), 0, 0,
                    role + " model list empty");
            assertSummary(findRow(modelsList, sharedModel, role + " model list shared"), 2, 115,
                    role + " model list shared");
            assertSummary(detail("/api/models/{id}", modelA, token, role + " model detail A"), 3, 165,
                    role + " model detail A");
            assertSummary(detail("/api/models/{id}", modelB, token, role + " model detail B"), 1, 120,
                    role + " model detail B");
            assertSummary(detail("/api/models/{id}", emptyModel, token, role + " model detail empty"), 0, 0,
                    role + " model detail empty");
            assertSummary(detail("/api/models/{id}", sharedModel, token, role + " model detail shared"), 2, 115,
                    role + " model detail shared");
        }

        for (String path : List.of("/api/pilots", "/api/pilots/" + pilotA, "/api/models",
                "/api/models/" + modelA)) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(json(get("/api/pilots/{id}", 999_999L), admin)).andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/models/{id}", 999_999L), admin)).andExpect(status().isNotFound());
    }

    @Test
    void everyPilotAndModelResponseOperationReturnsCurrentSummaries() throws Exception {
        String admin = loginAdmin();
        Account managerAccount = createAccount("lifecycle-manager");
        role(admin, managerAccount.userId(), "PILOT");
        long secondPilot = createPilot(admin, "Lifecycle second pilot");

        String pilotCreated = createPilotJson(admin, "Lifecycle pilot");
        long pilotId = id(pilotCreated);
        assertSummary(tree(pilotCreated), 0, 0, "pilot create");
        assertLastFlightDate(tree(pilotCreated), null, "pilot create");
        String modelCreated = createModelJson(admin, pilotId, "Lifecycle model");
        long modelId = id(modelCreated);
        assertFalse(tree(modelCreated).has("lastFlightDate"), "modelCreated must not contain lastFlightDate");
        assertSummary(tree(modelCreated), 0, 0, "model create");

        long publicField = createAirfield(admin, "Lifecycle field", null, "PUBLIC");
        createFlight(admin, pilotId, publicField, modelId, "2026-04-01T10:00:00Z", 70, 1);
        createFlight(admin, pilotId, publicField, modelId, "2026-04-02T10:00:00Z", 90, 1);

        String pilotUpdated = mockMvc.perform(json(put("/api/pilots/{id}", pilotId), admin)
                        .content(MAPPER.writeValueAsString(Map.of("name", "Lifecycle pilot updated",
                                "description", "Synthetic update"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertSummary(tree(pilotUpdated), 2, 160, "pilot update");
        assertLastFlightDate(tree(pilotUpdated), "2026-04-02", "pilot update");

        String managerAdded = mockMvc.perform(json(post("/api/pilots/{id}/managers", pilotId), admin)
                        .content(MAPPER.writeValueAsString(Map.of("userId", managerAccount.userId()))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertSummary(tree(managerAdded), 2, 160, "pilot manager add");
        assertLastFlightDate(tree(managerAdded), "2026-04-02", "pilot manager add");

        String managerRemoved = mockMvc.perform(json(delete("/api/pilots/{id}/managers/{userId}", pilotId,
                        managerAccount.userId()), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertSummary(tree(managerRemoved), 2, 160, "pilot manager remove");
        assertLastFlightDate(tree(managerRemoved), "2026-04-02", "pilot manager remove");

        byte[] png = pngImage();
        String pilotImageUploaded = mockMvc.perform(multipart(HttpMethod.PUT, "/api/pilots/{id}/image", pilotId)
                        .file(new MockMultipartFile("file", "pilot.png", "image/png", png))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertSummary(tree(pilotImageUploaded), 2, 160, "pilot image upload");
        assertLastFlightDate(tree(pilotImageUploaded), "2026-04-02", "pilot image upload");
        assertImageContentType("/api/pilots/{id}/image", pilotId, admin, MediaType.IMAGE_PNG);
        String pilotImageDeleted = mockMvc.perform(delete("/api/pilots/{id}/image", pilotId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertSummary(tree(pilotImageDeleted), 2, 160, "pilot image delete");
        assertLastFlightDate(tree(pilotImageDeleted), "2026-04-02", "pilot image delete");
        assertImageContentType("/api/pilots/{id}/image", pilotId, admin,
                MediaType.valueOf("image/svg+xml"));

        String modelUpdated = mockMvc.perform(json(put("/api/models/{id}", modelId), admin)
                        .content(MAPPER.writeValueAsString(Map.of("name", "Lifecycle model updated",
                                "buildDate", "2024-01-01", "status", "READY", "type", "PLANE"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(tree(modelUpdated).has("lastFlightDate"), "modelUpdated must not contain lastFlightDate");
        assertSummary(tree(modelUpdated), 2, 160, "model update");

        String statusChanged = mockMvc.perform(json(patch("/api/models/{id}/status", modelId), admin)
                        .content(MAPPER.writeValueAsString(Map.of("status", "MAINTENANCE_NEEDED"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(tree(statusChanged).has("lastFlightDate"), "statusChanged must not contain lastFlightDate");
        assertSummary(tree(statusChanged), 2, 160, "model status change");

        String modelImageUploaded = mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                        .file(new MockMultipartFile("file", "model.png", "image/png", png))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(tree(modelImageUploaded).has("lastFlightDate"), "modelImageUploaded must not contain lastFlightDate");
        assertSummary(tree(modelImageUploaded), 2, 160, "model image upload");
        assertImageContentType("/api/models/{id}/image", modelId, admin, MediaType.IMAGE_PNG);
        String modelImageDeleted = mockMvc.perform(delete("/api/models/{id}/image", modelId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(tree(modelImageDeleted).has("lastFlightDate"), "modelImageDeleted must not contain lastFlightDate");
        assertSummary(tree(modelImageDeleted), 2, 160, "model image delete");
        assertImageContentType("/api/models/{id}/image", modelId, admin,
                MediaType.valueOf("image/svg+xml"));

        String associationAdded = mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), admin)
                        .content(MAPPER.writeValueAsString(Map.of("pilotId", secondPilot))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(tree(associationAdded).has("lastFlightDate"), "associationAdded must not contain lastFlightDate");
        assertSummary(tree(associationAdded), 2, 160, "model pilot association add");
    }

    @Test
    void openApiPilotAndModelFlightSummaryContractAndInventoriesRemainExact() throws Exception {
        JsonNode document = tree(mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode schemas = document.path("components").path("schemas");
        Set<String> pilotProperties = Set.of("id", "name", "description", "registration", "managerIds",
                "imageUrl", "flightCount", "totalDurationSeconds", "lastFlightDate");
        Set<String> modelProperties = Set.of("id", "pilots", "name", "buildDate", "status", "type",
                "imageUrl", "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                "sourceUrl", "notes", "flightCount", "totalDurationSeconds");
        assertFlightSummarySchema(schemas, "PilotResponse", pilotProperties,
                Set.of("description", "registration", "lastFlightDate"),
                "Total number of recorded flights for this pilot; 0 when none exist.",
                "Sum of durationSeconds across all recorded flights for this pilot; 0 when none exist.");
        assertLastFlightDateProperty(schemas.path("PilotResponse").path("properties").path("lastFlightDate"));
        assertAirfieldFlightSummarySchema(schemas);
        assertFlightSummarySchema(schemas, "ModelResponse", modelProperties,
                Set.of("buildDate", "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams",
                        "manufacturer", "sourceUrl", "notes"),
                "Total number of recorded flights for this model; 0 when none exist.",
                "Sum of durationSeconds across all recorded flights for this model; 0 when none exist.");
        Set<String> flightDayProperties = Set.of("date", "airfieldId", "airfieldName", "flightCount",
                "totalDurationSeconds", "firstTakeoffAt", "lastLandingAt");
        assertFlightSummarySchema(schemas, "FlightDayResponse", flightDayProperties,
                Set.of("airfieldId", "airfieldName"),
                "Number of matching flights in this UTC date and airfield group; each flight counts once "
                        + "regardless of batteries or takeoff/landing count, and the value is never 0 because a "
                        + "day without matching flights has no group.",
                "Sum of durationSeconds in seconds for matching flights in this UTC date and airfield group; "
                        + "each flight counts once regardless of batteries or takeoff/landing count, and the value "
                        + "is never 0 because every group has at least one flight.");
        schemas.fields().forEachRemaining(entry -> {
            String schemaName = entry.getKey();
            JsonNode properties = entry.getValue().path("properties");
            if (properties.isObject() && !Set.of("AirfieldResponse", "PilotResponse",
                    "PilotStatisticsSummaryResponse", "ModelStatisticsSummaryResponse").contains(schemaName)) {
                assertFalse(properties.has("lastFlightDate"),
                        schemaName + " must not expose lastFlightDate");
            }
            if (FLIGHT_SUMMARY_SCHEMAS.contains(schemaName)) {
                return;
            }
            if (properties.isObject()) {
                assertFalse(properties.has("flightCount"), schemaName + " must not expose flightCount");
                assertFalse(properties.has("totalDurationSeconds"),
                        schemaName + " must not expose totalDurationSeconds");
            }
        });

        Map<String, Map<String, Set<String>>> expectedOperations = Map.ofEntries(
                Map.entry("/api/models", Map.of(
                        "get", Set.of("200", "400", "401"),
                        "post", Set.of("201", "400", "401", "403", "404"))),
                Map.entry("/api/models/{id}", Map.of(
                        "get", Set.of("200", "400", "401", "404"),
                        "put", Set.of("200", "400", "401", "403", "404"))),
                Map.entry("/api/models/{id}/image", Map.of(
                        "get", Set.of("200", "400", "401", "404"),
                        "put", Set.of("200", "400", "401", "403", "404", "409"),
                        "delete", Set.of("200", "400", "401", "403", "404"))),
                Map.entry("/api/models/{id}/pilots", Map.of(
                        "post", Set.of("200", "400", "401", "403", "404", "409"))),
                Map.entry("/api/models/{id}/pilots/{pilotId}", Map.of(
                        "delete", Set.of("204", "400", "401", "403", "404", "409"))),
                Map.entry("/api/models/{id}/status", Map.of(
                        "patch", Set.of("200", "400", "401", "403", "404"))),
                Map.entry("/api/models/{id}/statistics", Map.of(
                        "get", Set.of("200", "400", "401", "404"))),
                Map.entry("/api/models/{modelId}/maintenance", Map.of(
                        "get", Set.of("200", "400", "401", "404"),
                        "post", Set.of("201", "400", "401", "403", "404"))),
                Map.entry("/api/pilots", Map.of(
                        "get", Set.of("200", "400", "401"),
                        "post", Set.of("201", "400", "401", "403", "409"))),
                Map.entry("/api/pilots/{id}", Map.of(
                        "get", Set.of("200", "400", "401", "404"),
                        "put", Set.of("200", "400", "401", "403", "404", "409"))),
                Map.entry("/api/pilots/{id}/image", Map.of(
                        "get", Set.of("200", "400", "401", "404"),
                        "put", Set.of("200", "400", "401", "403", "404"),
                        "delete", Set.of("200", "400", "401", "403", "404"))),
                Map.entry("/api/pilots/{id}/managers", Map.of(
                        "post", Set.of("200", "400", "401", "403", "404", "409"))),
                Map.entry("/api/pilots/{id}/managers/{userId}", Map.of(
                        "delete", Set.of("200", "400", "401", "403", "404"))),
                Map.entry("/api/pilots/{id}/statistics", Map.of(
                        "get", Set.of("200", "400", "401", "404"))));
        JsonNode paths = document.path("paths");
        Set<String> discoveredPaths = new HashSet<>();
        paths.fieldNames().forEachRemaining(path -> {
            if (path.startsWith("/api/pilots") || path.startsWith("/api/models")) {
                discoveredPaths.add(path);
            }
        });
        assertEquals(expectedOperations.keySet(), discoveredPaths, "pilot and model route inventory");
        expectedOperations.forEach((path, methods) -> {
            JsonNode operations = paths.path(path);
            Set<String> actualMethods = new HashSet<>();
            operations.fieldNames().forEachRemaining(actualMethods::add);
            assertEquals(methods.keySet(), actualMethods, path + " method inventory");
            methods.forEach((method, statuses) -> {
                Set<String> actualStatuses = new HashSet<>();
                operations.path(method).path("responses").fieldNames()
                        .forEachRemaining(actualStatuses::add);
                assertEquals(statuses, actualStatuses, path + " " + method + " status inventory");
            });
        });

        Map<String, Set<String>> expectedParameters = Map.ofEntries(
                Map.entry("GET /api/models", Set.of("page", "size", "pilotId", "name", "type", "status",
                        "minSizeMm", "maxSizeMm", "minWeightGrams", "maxWeightGrams", "sort", "order")),
                Map.entry("POST /api/models", Set.of()),
                Map.entry("GET /api/models/{id}", Set.of("id")),
                Map.entry("PUT /api/models/{id}", Set.of("id")),
                Map.entry("GET /api/models/{id}/statistics", Set.of("id")),
                Map.entry("GET /api/models/{id}/image", Set.of("id")),
                Map.entry("PUT /api/models/{id}/image", Set.of("id")),
                Map.entry("DELETE /api/models/{id}/image", Set.of("id")),
                Map.entry("POST /api/models/{id}/pilots", Set.of("id")),
                Map.entry("DELETE /api/models/{id}/pilots/{pilotId}", Set.of("id", "pilotId")),
                Map.entry("PATCH /api/models/{id}/status", Set.of("id")),
                Map.entry("GET /api/models/{modelId}/maintenance", Set.of("modelId", "page", "size")),
                Map.entry("POST /api/models/{modelId}/maintenance", Set.of("modelId")),
                Map.entry("GET /api/pilots", Set.of("page", "size", "search", "sort", "order")),
                Map.entry("POST /api/pilots", Set.of()),
                Map.entry("GET /api/pilots/{id}", Set.of("id")),
                Map.entry("PUT /api/pilots/{id}", Set.of("id")),
                Map.entry("GET /api/pilots/{id}/statistics", Set.of("id")),
                Map.entry("GET /api/pilots/{id}/image", Set.of("id")),
                Map.entry("PUT /api/pilots/{id}/image", Set.of("id")),
                Map.entry("DELETE /api/pilots/{id}/image", Set.of("id")),
                Map.entry("POST /api/pilots/{id}/managers", Set.of("id")),
                Map.entry("DELETE /api/pilots/{id}/managers/{userId}", Set.of("id", "userId")));
        expectedParameters.forEach((key, names) -> {
            String[] parts = key.split(" ", 2);
            assertEquals(names, parameterNames(paths.path(parts[1]).path(parts[0].toLowerCase()), key),
                    key + " parameter inventory");
        });

        Map<String, String> expectedRequestRefs = Map.of(
                "POST /api/models", "#/components/schemas/ModelRequest",
                "PUT /api/models/{id}", "#/components/schemas/ModelUpdateRequest",
                "POST /api/models/{id}/pilots", "#/components/schemas/ModelPilotRequest",
                "PATCH /api/models/{id}/status", "#/components/schemas/ModelStatusRequest",
                "POST /api/models/{modelId}/maintenance", "#/components/schemas/MaintenanceRequest",
                "POST /api/pilots", "#/components/schemas/PilotRequest",
                "PUT /api/pilots/{id}", "#/components/schemas/PilotRequest",
                "POST /api/pilots/{id}/managers", "#/components/schemas/ManagerAssignmentRequest");
        expectedRequestRefs.forEach((key, ref) -> {
            String[] parts = key.split(" ", 2);
            JsonNode schema = paths.path(parts[1]).path(parts[0].toLowerCase())
                    .path("requestBody").path("content").path("application/json").path("schema");
            assertEquals(ref, schema.path("$ref").asText(), key + " request schema");
            assertEquals(Set.of("$ref"), fieldNames(schema), key + " request schema shape");
        });

        Map<String, Set<String>> expectedRequestProperties = Map.of(
                "PilotRequest", Set.of("name", "description", "registration"),
                "ModelRequest", Set.of("pilotId", "name", "buildDate", "status", "type",
                        "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                        "sourceUrl", "notes"),
                "ModelUpdateRequest", Set.of("name", "buildDate", "status", "type", "batteryCompatibility",
                        "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes"),
                "ModelStatusRequest", Set.of("status"),
                "ModelPilotRequest", Set.of("pilotId"),
                "ManagerAssignmentRequest", Set.of("userId"),
                "MaintenanceRequest", Set.of("date", "testEntry"));
        Map<String, Set<String>> expectedRequestRequired = Map.of(
                "PilotRequest", Set.of("name"),
                "ModelRequest", Set.of("pilotId", "name", "status", "type"),
                "ModelUpdateRequest", Set.of("name", "status", "type"),
                "ModelStatusRequest", Set.of("status"),
                "ModelPilotRequest", Set.of("pilotId"),
                "ManagerAssignmentRequest", Set.of("userId"),
                "MaintenanceRequest", Set.of("date", "testEntry"));
        for (String schemaName : expectedRequestProperties.keySet()) {
            JsonNode schema = schemas.path(schemaName);
            assertEquals(expectedRequestProperties.get(schemaName), fieldNames(schema.path("properties")),
                    schemaName + " request properties");
            assertEquals(expectedRequestRequired.get(schemaName), textSet(schema.path("required"),
                    schemaName + " required"), schemaName + " request required");
        }
    }

    private void assertFlightSummarySchema(JsonNode schemas, String schemaName, Set<String> expectedProperties,
            Set<String> expectedNullable, String flightCountDescription, String durationDescription) {
        JsonNode schema = schemas.path(schemaName);
        JsonNode properties = schema.path("properties");
        assertEquals(expectedProperties, fieldNames(properties), schemaName + " properties");
        assertEquals(expectedProperties, textSet(schema.path("required"), schemaName + " required"),
                schemaName + " required");
        Set<String> nullable = new HashSet<>();
        properties.fields().forEachRemaining(entry -> {
            JsonNode property = entry.getValue();
            boolean nullableType = property.path("type").isArray()
                    && textSet(property.path("type"), entry.getKey() + " type").contains("null");
            boolean nullableBranch = (property.path("anyOf").isArray()
                    && property.path("anyOf").findValuesAsText("type").contains("null"))
                    || (property.path("oneOf").isArray()
                    && property.path("oneOf").findValuesAsText("type").contains("null"));
            if (nullableType || nullableBranch || property.path("nullable").asBoolean(false)) {
                nullable.add(entry.getKey());
            }
        });
        assertEquals(expectedNullable, nullable, schemaName + " nullable properties");
        assertFlightSummaryProperty(properties.path("flightCount"), schemaName + ".flightCount",
                flightCountDescription);
        assertFlightSummaryProperty(properties.path("totalDurationSeconds"),
                schemaName + ".totalDurationSeconds", durationDescription);
    }

    private void assertFlightSummaryProperty(JsonNode property, String label, String description) {
        assertTrue(property.isObject(), label + " must be an object schema");
        assertTrue(property.path("type").isTextual(), label + " type must be a single string");
        assertEquals("integer", property.path("type").asText(), label + " type");
        assertEquals("int64", property.path("format").asText(), label + " format");
        assertTrue(property.path("minimum").isNumber(), label + " minimum must be a number");
        assertEquals(0, property.path("minimum").decimalValue().compareTo(java.math.BigDecimal.ZERO),
                label + " minimum");
        assertFalse(property.has("maximum"), label + " must not set maximum");
        assertFalse(property.has("nullable"), label + " must not set nullable");
        assertFalse(property.has("anyOf"), label + " must not use anyOf");
        assertFalse(property.has("oneOf"), label + " must not use oneOf");
        assertEquals(description, property.path("description").asText(), label + " description");
    }

    private void assertAirfieldFlightSummarySchema(JsonNode schemas) {
        Set<String> expectedProperties = Set.of("id", "name", "latitude", "longitude", "elevationMeters",
                "types", "websiteUrl", "madbId", "ownerPilotId", "visibility", "canEdit", "aeroclub",
                "flightCount", "lastFlightDate");
        JsonNode schema = schemas.path("AirfieldResponse");
        JsonNode properties = schema.path("properties");
        assertEquals(expectedProperties, fieldNames(properties), "AirfieldResponse properties");
        assertEquals(expectedProperties, textSet(schema.path("required"), "AirfieldResponse required"),
                "AirfieldResponse required");
        Set<String> nullable = new HashSet<>();
        properties.fields().forEachRemaining(entry -> {
            JsonNode property = entry.getValue();
            boolean nullableType = property.path("type").isArray()
                    && textSet(property.path("type"), entry.getKey() + " type").contains("null");
            boolean nullableBranch = (property.path("anyOf").isArray()
                    && property.path("anyOf").findValuesAsText("type").contains("null"))
                    || (property.path("oneOf").isArray()
                    && property.path("oneOf").findValuesAsText("type").contains("null"));
            if (nullableType || nullableBranch || property.path("nullable").asBoolean(false)) {
                nullable.add(entry.getKey());
            }
        });
        assertEquals(Set.of("elevationMeters", "websiteUrl", "madbId", "ownerPilotId", "lastFlightDate",
                "aeroclub"), nullable, "AirfieldResponse nullable properties");
        assertFlightSummaryProperty(properties.path("flightCount"), "AirfieldResponse.flightCount",
                "Total number of recorded flights at this airfield; 0 when none exist.");
        JsonNode lastFlightDate = properties.path("lastFlightDate");
        assertEquals(java.util.List.of("string", "null"), textList(lastFlightDate.path("type")),
                "AirfieldResponse.lastFlightDate type");
        assertEquals("date", lastFlightDate.path("format").asText(), "AirfieldResponse.lastFlightDate format");
        assertEquals("Date of the latest recorded flight at this airfield in the caller's preferred timezone, "
                + "or null when the airfield has no recorded flights.",
                lastFlightDate.path("description").asText(), "AirfieldResponse.lastFlightDate description");
    }

    private void assertLastFlightDateProperty(JsonNode property) {
        assertTrue(property.isObject(), "PilotResponse.lastFlightDate must be an object schema");
        assertEquals(java.util.List.of("string", "null"), textList(property.path("type")),
                "PilotResponse.lastFlightDate type");
        assertEquals("date", property.path("format").asText(), "PilotResponse.lastFlightDate format");
        assertEquals("Date of the latest recorded flight for this pilot in the caller's preferred timezone, "
                + "or null when the pilot has no recorded flights.", property.path("description").asText(),
                "PilotResponse.lastFlightDate description");
        assertFalse(property.has("nullable"), "lastFlightDate must not set nullable");
        assertFalse(property.has("anyOf"), "lastFlightDate must not use anyOf");
        assertFalse(property.has("oneOf"), "lastFlightDate must not use oneOf");
    }

    private java.util.List<String> textList(JsonNode node) {
        assertTrue(node.isArray(), "Expected a JSON array");
        java.util.List<String> values = new java.util.ArrayList<>();
        node.forEach(value -> {
            assertTrue(value.isTextual(), "Array entries must be strings");
            values.add(value.textValue());
        });
        return values;
    }

    private void assertLastFlightDate(JsonNode node, String expected, String label) {
        assertTrue(node.isObject(), label + " response must be an object");
        assertTrue(node.has("lastFlightDate"), label + " must contain lastFlightDate");
        JsonNode value = node.get("lastFlightDate");
        if (expected == null) {
            assertTrue(value.isNull(), label + " lastFlightDate must be null but was " + value);
        } else {
            assertTrue(value.isTextual(), label + " lastFlightDate must be a string");
            assertEquals(expected, value.textValue(), label + " lastFlightDate");
        }
    }

    private void assertSummary(JsonNode node, long expectedCount, long expectedDuration, String label) {
        assertTrue(node.isObject(), label + " response must be an object");
        JsonNode flightCount = node.get("flightCount");
        JsonNode totalDurationSeconds = node.get("totalDurationSeconds");
        assertNotNull(flightCount, label + " flightCount must be present");
        assertNotNull(totalDurationSeconds, label + " totalDurationSeconds must be present");
        assertTrue(flightCount.isIntegralNumber(), label + " flightCount must be an integral number");
        assertTrue(totalDurationSeconds.isIntegralNumber(),
                label + " totalDurationSeconds must be an integral number");
        assertEquals(expectedCount, flightCount.longValue(), label + " flightCount in " + node);
        assertEquals(expectedDuration, totalDurationSeconds.longValue(), label + " totalDurationSeconds");
    }

    private JsonNode detail(String path, long id, String token, String label) throws Exception {
        String response = mockMvc.perform(json(get(path, id), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return tree(response);
    }

    private JsonNode findRow(String pageJson, long id, String label) {
        JsonNode content = tree(pageJson).path("content");
        assertTrue(content.isArray(), label + " content must be an array");
        JsonNode found = null;
        for (JsonNode row : content) {
            if (row.path("id").isIntegralNumber() && row.path("id").longValue() == id) {
                assertTrue(found == null, label + " duplicate row");
                found = row;
            }
        }
        assertNotNull(found, label + " row must exist");
        return found;
    }

    private JsonNode tree(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception exception) {
            throw new AssertionError("Response could not be parsed as JSON", exception);
        }
    }

    private Set<String> fieldNames(JsonNode node) {
        assertTrue(node.isObject(), "Expected a JSON object");
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private Set<String> textSet(JsonNode node, String label) {
        assertTrue(node.isArray(), label + " must be an array");
        Set<String> values = new HashSet<>();
        node.forEach(value -> {
            assertTrue(value.isTextual(), label + " entries must be strings");
            assertTrue(values.add(value.textValue()), label + " entries must be unique");
        });
        return values;
    }

    private Set<String> parameterNames(JsonNode operation, String label) {
        JsonNode parameters = operation.path("parameters");
        Set<String> names = new HashSet<>();
        if (parameters.isMissingNode()) {
            return names;
        }
        assertTrue(parameters.isArray(), label + " parameters must be an array");
        parameters.forEach(parameter -> {
            assertTrue(parameter.isObject(), label + " parameter must be an object");
            assertTrue(parameter.path("name").isTextual(), label + " parameter name must be a string");
            assertTrue(names.add(parameter.path("name").textValue()), label + " duplicate parameter");
        });
        return names;
    }

    private String createPilotJson(String token, String name) throws Exception {
        return mockMvc.perform(json(post("/api/pilots"), token)
                        .content(MAPPER.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private long createPilot(String token, String name) throws Exception {
        return id(createPilotJson(token, name));
    }

    private String createModelJson(String token, long pilotId, String name) throws Exception {
        return mockMvc.perform(json(post("/api/models"), token)
                        .content(MAPPER.writeValueAsString(Map.of("pilotId", pilotId, "name", name,
                                "status", "READY", "type", "PLANE"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private long createModel(String token, long pilotId, String name) throws Exception {
        return id(createModelJson(token, pilotId, name));
    }

    private void associatePilot(String token, long modelId, long pilotId) throws Exception {
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), token)
                        .content(MAPPER.writeValueAsString(Map.of("pilotId", pilotId))))
                .andExpect(status().isOk());
    }

    private long createAirfield(String token, String name, Long ownerPilotId, String visibility) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("latitude", 12);
        body.put("longitude", 34);
        if (ownerPilotId != null) {
            body.put("ownerPilotId", ownerPilotId);
        }
        if (visibility != null) {
            body.put("visibility", visibility);
        }
        String response = mockMvc.perform(json(post("/api/airfields"), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private long createFlight(String token, long pilotId, long airfieldId, long modelId, String takeoffAt,
            int durationSeconds, int takeoffLandingCount) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("airfieldId", airfieldId);
        body.put("modelId", modelId);
        body.put("batteryIds", List.of());
        body.put("takeoffAt", takeoffAt);
        body.put("durationSeconds", durationSeconds);
        body.put("takeoffLandingCount", takeoffLandingCount);
        body.put("event", "Synthetic summary flight");
        String response = mockMvc.perform(json(post("/api/flights"), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private void assertImageContentType(String path, long id, String token, MediaType expectedType)
            throws Exception {
        var result = mockMvc.perform(get(path, id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertNotNull(result.getContentType(), "image content type");
        assertTrue(MediaType.parseMediaType(result.getContentType()).isCompatibleWith(expectedType),
                "expected " + expectedType + " but was " + result.getContentType());
    }

    private static byte[] pngImage() throws Exception {
        BufferedImage image = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 40; x += 7) {
            for (int y = 0; y < 40; y += 7) {
                image.setRGB(x, y, 0x336699 + x * 31 + y);
            }
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", output));
        return output.toByteArray();
    }

    private Account createAccount(String prefix) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("name", username, "username", username,
                                "email", "synthetic-" + username + "@example.org", "password", PASSWORD))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Account(username, tree(response).path("userId").longValue());
    }

    private String login(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return tree(response).path("token").asText();
    }

    private String loginAdmin() throws Exception {
        return login("test-admin", "StrongTestPassword123!");
    }

    private void role(String adminToken, long userId, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), adminToken)
                        .content(MAPPER.writeValueAsString(Map.of("role", role))))
                .andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token);
    }

    private long id(String json) {
        return tree(json).path("id").longValue();
    }

    private record Account(String username, long userId) {
    }
}
