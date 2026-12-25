package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-model-filter;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class ModelFilterApiTest {
    private static final Set<String> MODEL_RESPONSE_PROPERTIES = Set.of("id", "pilots", "name", "buildDate",
            "status", "type", "imageUrl", "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams",
            "manufacturer", "sourceUrl", "notes", "flightCount", "totalDurationSeconds");
    private static final Set<String> PAGE_RESPONSE_PROPERTIES = Set.of("content", "page", "size", "totalElements",
            "totalPages");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void modelListFiltersByNameTypeStatusAndCombinesBeforePagination() throws Exception {
        String admin = loginAdmin();
        String nonce = nonce();
        String needle = "F42Filter" + nonce;
        long pilotA = createPilot(admin, "Model filter pilot A " + nonce);
        long pilotB = createPilot(admin, "Model filter pilot B " + nonce);
        long planeBuilding = createModel(admin, pilotA, needle + " Alpha", "PLANE", "BUILDING", "100", "10");
        long helicopterReady = createModel(admin, pilotA, needle + " beta", "HELICOPTER", "READY", "200", "20");
        long droneMaintenance = createModel(admin, pilotA, needle + " GAMMA", "DRONE", "MAINTENANCE_NEEDED",
                "300", "30");
        long otherCrashed = createModel(admin, pilotA, needle + " delta", "OTHER", "CRASHED", "400", "40");
        long planeRetired = createModel(admin, pilotA, needle + " Epsilon", "PLANE", "RETIRED", "500", "50");
        createModel(admin, pilotA, "Unrelated " + nonce, "PLANE", "READY", "100", "10");
        associatePilot(admin, helicopterReady, pilotB);
        associatePilot(admin, planeRetired, pilotB);
        List<Long> allMatchingIds = List.of(planeBuilding, helicopterReady, droneMaintenance, otherCrashed,
                planeRetired);

        String unfiltered = unfilteredModels(admin);
        assertSamePage(unfiltered, mockMvc.perform(json(get("/api/models?size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertSamePage(unfiltered, mockMvc.perform(json(get("/api/models?size=100").param("name", ""), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertSamePage(unfiltered, mockMvc.perform(json(get("/api/models?size=100").param("name", " \t "), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        String singleMatch = mockMvc.perform(json(get("/api/models?size=100")
                        .param("name", "  " + needle.toUpperCase() + " aLpHa  "), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andReturn().getResponse().getContentAsString();
        assertEquals(List.of(planeBuilding), ids(singleMatch));
        assertModelPage(singleMatch, List.of(planeBuilding), 1, 1);

        String substring = mockMvc.perform(json(get("/api/models?size=100")
                        .param("name", "  " + needle.toLowerCase() + "  "), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andReturn().getResponse().getContentAsString();
        assertModelPage(substring, allMatchingIds, 5, 1);

        mockMvc.perform(json(get("/api/models").param("name", needle + " Missing"), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));

        Map<String, Long> expectedByType = Map.of("PLANE", planeBuilding, "HELICOPTER", helicopterReady,
                "DRONE", droneMaintenance, "OTHER", otherCrashed);
        for (Map.Entry<String, Long> entry : expectedByType.entrySet()) {
            String response = filtered(admin, needle, "type", entry.getKey());
            List<Long> expected = entry.getKey().equals("PLANE")
                    ? List.of(planeBuilding, planeRetired) : List.of(entry.getValue());
            assertModelPage(response, expected, expected.size(), 1);
        }
        Map<String, Long> expectedByStatus = Map.of("BUILDING", planeBuilding, "READY", helicopterReady,
                "MAINTENANCE_NEEDED", droneMaintenance, "CRASHED", otherCrashed, "RETIRED", planeRetired);
        for (Map.Entry<String, Long> entry : expectedByStatus.entrySet()) {
            String response = filtered(admin, needle, "status", entry.getKey());
            assertModelPage(response, List.of(entry.getValue()), 1, 1);
        }

        String beforeInvalid = unfilteredModels(admin);
        for (String query : List.of("type=HOVERCRAFT", "status=UNKNOWN", "type=", "status=")) {
            assertStandardBadRequest(json(get("/api/models?" + query).param("name", needle), admin));
        }
        assertTrue(associations(admin, helicopterReady).contains(pilotB));
        assertSamePage(beforeInvalid, unfilteredModels(admin));

        String combined = mockMvc.perform(json(get("/api/models?size=100").param("name", needle)
                        .param("pilotId", Long.toString(pilotB)).param("type", "PLANE")
                        .param("status", "RETIRED"), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andReturn().getResponse().getContentAsString();
        assertModelPage(combined, List.of(planeRetired), 1, 1);
        String pilotBAndPlane = filtered(admin, needle, "pilotId", Long.toString(pilotB), "type", "PLANE");
        assertModelPage(pilotBAndPlane, List.of(planeRetired), 1, 1);
        String pilotAAndPlane = filtered(admin, needle, "pilotId", Long.toString(pilotA), "type", "PLANE");
        assertModelPage(pilotAAndPlane, List.of(planeBuilding, planeRetired), 2, 1);
        String pilotBAll = filtered(admin, needle, "pilotId", Long.toString(pilotB));
        assertModelPage(pilotBAll, List.of(helicopterReady, planeRetired), 2, 1);

        assertModelPage(filtered(admin, needle, "page", "0", "size", "2"),
                allMatchingIds.subList(0, 2), 5, 3);
        assertModelPage(filtered(admin, needle, "page", "1", "size", "2"),
                allMatchingIds.subList(2, 4), 5, 3);
        assertModelPage(filtered(admin, needle, "page", "2", "size", "2"),
                allMatchingIds.subList(4, 5), 5, 3);
        assertModelPage(filtered(admin, needle, "page", "3", "size", "2"),
                List.of(), 5, 3);

        for (String query : List.of("page=-1", "size=0", "size=101")) {
            assertStandardBadRequest(json(get("/api/models?" + query).param("name", needle), admin));
        }
        Map<String, Object> unauthorized = JsonPath.read(mockMvc.perform(get("/api/models").param("name", needle))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString(), "$");
        assertTrue(unauthorized.get("timestamp") instanceof String);
        assertEquals(401, ((Number) unauthorized.get("status")).intValue());
        assertEquals("Unauthorized", unauthorized.get("error"));
        assertTrue(unauthorized.get("message") instanceof String message && !message.isBlank());
        assertTrue(unauthorized.get("fieldErrors") instanceof Map<?, ?>);

        List<String> readers = readerTokens(admin);
        String expectedRolePage = filtered(admin, needle, "page", "1", "size", "2");
        for (String reader : readers) {
            String rolePage = mockMvc.perform(json(get("/api/models?page=1&size=2").param("name", needle), reader))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertModelPage(rolePage, List.of(droneMaintenance, otherCrashed), 5, 3);
            assertSamePage(expectedRolePage, rolePage);
        }
    }

    @Test
    void modelListValidatesAndAppliesSizeAndWeightBounds() throws Exception {
        String admin = loginAdmin();
        String nonce = nonce();
        String needle = "F42Bounds" + nonce;
        long pilotId = createPilot(admin, "Model bounds pilot " + nonce);
        long lightAndSmall = createModel(admin, pilotId, needle + " one", "PLANE", "READY", "1000", "999.5");
        long thousand = createModel(admin, pilotId, needle + " two", "DRONE", "READY", "2000", "1000");
        long fifty = createModel(admin, pilotId, needle + " three", "PLANE", "READY", "3000", "50.0");
        long bothNull = createModel(admin, pilotId, needle + " four", "OTHER", "READY", "null", "null");
        long nullWeight = createModel(admin, pilotId, needle + " five", "HELICOPTER", "READY", "1500", "null");
        long nullSize = createModel(admin, pilotId, needle + " six", "PLANE", "READY", "null", "100");
        List<Long> allIds = List.of(lightAndSmall, thousand, fifty, bothNull, nullWeight, nullSize);

        assertModelPage(filtered(admin, needle), allIds, 6, 1);
        assertModelPage(filtered(admin, needle, "minSizeMm", "   ", "maxSizeMm", "\t",
                "minWeightGrams", " ", "maxWeightGrams", ""), allIds, 6, 1);

        assertModelPage(filtered(admin, needle, "minSizeMm", "1000"),
                List.of(lightAndSmall, thousand, fifty, nullWeight), 4, 1);
        assertModelPage(filtered(admin, needle, "maxSizeMm", "1500"),
                List.of(lightAndSmall, nullWeight), 2, 1);
        assertModelPage(filtered(admin, needle, "minSizeMm", "1500", "maxSizeMm", "1500"),
                List.of(nullWeight), 1, 1);
        assertModelPage(filtered(admin, needle, "minSizeMm", "1000", "maxSizeMm", "2000"),
                List.of(lightAndSmall, thousand, nullWeight), 3, 1);

        assertModelPage(filtered(admin, needle, "minWeightGrams", "1000"),
                List.of(thousand), 1, 1);
        assertModelPage(filtered(admin, needle, "maxWeightGrams", "999.5"),
                List.of(lightAndSmall, fifty, nullSize), 3, 1);
        assertModelPage(filtered(admin, needle, "maxWeightGrams", "50"),
                List.of(fifty), 1, 1);
        assertModelPage(filtered(admin, needle, "minWeightGrams", "50", "maxWeightGrams", "50"),
                List.of(fifty), 1, 1);
        assertModelPage(filtered(admin, needle, "minWeightGrams", "100", "maxWeightGrams", "999.5"),
                List.of(lightAndSmall, nullSize), 2, 1);
        assertModelPage(filtered(admin, needle, "minWeightGrams", "999.5000"),
                List.of(lightAndSmall, thousand), 2, 1);

        String beforeInvalid = unfilteredModels(admin);
        for (String query : List.of("minSizeMm=0", "maxSizeMm=0", "minSizeMm=-1", "minSizeMm=1.5",
                "minSizeMm=abc", "minSizeMm=2147483648", "minSizeMm=2000&maxSizeMm=1000",
                "minWeightGrams=0", "maxWeightGrams=0", "minWeightGrams=-1", "minWeightGrams=abc",
                "minWeightGrams=1.2.3", "minWeightGrams=1000&maxWeightGrams=999.5")) {
            assertStandardBadRequest(json(get("/api/models?" + query).param("name", needle), admin));
        }
        for (String weightParameter : List.of("minWeightGrams", "maxWeightGrams")) {
            for (String token : List.of("1e9999999999", "1.5e-2147483647", "1e-2147483648",
                    "1.0e99999999999")) {
                Map<String, Object> body = assertStandardBadRequest(json(get("/api/models")
                        .param("name", needle).param(weightParameter, token), admin));
                assertTrue(((Map<?, ?>) body.get("fieldErrors")).containsKey(weightParameter));
            }
        }
        assertSamePage(beforeInvalid, unfilteredModels(admin));
    }

    @Test
    void generatedOpenApiDocumentsAllModelListQueryParameters() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> parameters = JsonPath.read(document,
                "$.paths['/api/models'].get.parameters");
        Map<String, Map<String, Object>> byName = new java.util.LinkedHashMap<>();
        parameters.forEach(parameter -> byName.put((String) parameter.get("name"), parameter));
        assertEquals(Set.of("page", "size", "pilotId", "name", "type", "status", "minSizeMm", "maxSizeMm",
                "minWeightGrams", "maxWeightGrams", "sort", "order"), byName.keySet());
        for (Map<String, Object> parameter : parameters) {
            assertEquals("query", parameter.get("in"), parameter.get("name") + " location");
            assertEquals(Boolean.FALSE, parameter.get("required"), parameter.get("name") + " required");
            assertTrue(parameter.get("description") instanceof String description && !description.isBlank(),
                    parameter.get("name") + " description");
        }

        Map<?, ?> pageSchema = schema(byName.get("page"));
        assertEquals("integer", pageSchema.get("type"));
        assertEquals("int32", pageSchema.get("format"));
        assertEquals(0, ((Number) pageSchema.get("minimum")).intValue());
        assertEquals(0, ((Number) pageSchema.get("default")).intValue());
        Map<?, ?> sizeSchema = schema(byName.get("size"));
        assertEquals("integer", sizeSchema.get("type"));
        assertEquals("int32", sizeSchema.get("format"));
        assertEquals(1, ((Number) sizeSchema.get("minimum")).intValue());
        assertEquals(100, ((Number) sizeSchema.get("maximum")).intValue());
        assertEquals(20, ((Number) sizeSchema.get("default")).intValue());
        Map<?, ?> pilotSchema = schema(byName.get("pilotId"));
        assertEquals("integer", pilotSchema.get("type"));
        assertEquals("int64", pilotSchema.get("format"));

        Map<?, ?> nameSchema = schema(byName.get("name"));
        assertEquals("string", nameSchema.get("type"));
        assertFalse(nameSchema.containsKey("nullable"));

        Map<?, ?> typeSchema = schema(byName.get("type"));
        assertEquals("string", typeSchema.get("type"));
        assertEquals(List.of("PLANE", "HELICOPTER", "DRONE", "OTHER"), typeSchema.get("enum"));
        Map<?, ?> statusSchema = schema(byName.get("status"));
        assertEquals("string", statusSchema.get("type"));
        assertEquals(List.of("BUILDING", "READY", "MAINTENANCE_NEEDED", "CRASHED", "RETIRED"),
                statusSchema.get("enum"));

        for (String sizeParameter : List.of("minSizeMm", "maxSizeMm")) {
            Map<?, ?> sizeBound = schema(byName.get(sizeParameter));
            assertEquals("integer", sizeBound.get("type"), sizeParameter);
            assertEquals("int32", sizeBound.get("format"), sizeParameter);
            assertEquals(1, ((Number) sizeBound.get("minimum")).intValue(), sizeParameter);
            assertEquals(2147483647, ((Number) sizeBound.get("maximum")).intValue(), sizeParameter);
        }
        for (String weightParameter : List.of("minWeightGrams", "maxWeightGrams")) {
            Map<?, ?> weightBound = schema(byName.get(weightParameter));
            assertEquals("number", weightBound.get("type"), weightParameter);
            assertFalse(weightBound.containsKey("format"), weightParameter + " format");
            assertFalse(weightBound.containsKey("maximum"), weightParameter + " maximum");
            assertEquals(0, ((Number) weightBound.get("exclusiveMinimum")).intValue(), weightParameter);
            assertEquals(0, ((Number) weightBound.get("minimum")).intValue(), weightParameter);
        }

        String sortDescription = "Optional model sort key. Missing, empty, or whitespace-only applies the existing "
                + "order; surrounding whitespace is trimmed; the value must be flightCount, totalDurationSeconds, "
                + "averageDurationSeconds, or usagePerPilot and any other value returns 400.";
        String orderDescription = "Optional sort direction, asc or desc. Missing, empty, or whitespace-only "
                + "defaults to desc when sort is present; surrounding whitespace is trimmed; an order without sort "
                + "or any other value returns 400.";
        assertEquals(sortDescription, byName.get("sort").get("description"), "sort parameter description");
        assertEquals(orderDescription, byName.get("order").get("description"), "order parameter description");
        Map<?, ?> sortSchema = schema(byName.get("sort"));
        assertEquals("string", sortSchema.get("type"));
        assertFalse(sortSchema.containsKey("format"));
        assertEquals(List.of("flightCount", "totalDurationSeconds", "averageDurationSeconds", "usagePerPilot"),
                sortSchema.get("enum"));
        Map<?, ?> orderSchema = schema(byName.get("order"));
        assertEquals("string", orderSchema.get("type"));
        assertFalse(orderSchema.containsKey("format"));
        assertEquals(List.of("asc", "desc"), orderSchema.get("enum"));

        assertEquals("#/components/schemas/PageResponseModelResponse", JsonPath.read(document,
                "$.paths['/api/models'].get.responses['200'].content['application/json'].schema['$ref']"));
        for (String status : List.of("400", "401")) {
            assertEquals("#/components/schemas/ApiErrorResponse", JsonPath.read(document,
                    "$.paths['/api/models'].get.responses['" + status
                            + "'].content['application/json'].schema['$ref']"));
        }
        assertEquals(PAGE_RESPONSE_PROPERTIES, Set.copyOf(JsonPath.read(document,
                "$.components.schemas.PageResponseModelResponse.required")));
        assertEquals(MODEL_RESPONSE_PROPERTIES, Set.copyOf(JsonPath.read(document,
                "$.components.schemas.ModelResponse.required")));
    }

    private String filtered(String token, String needle, String... keyValues) throws Exception {
        MockHttpServletRequestBuilder request = json(get("/api/models").param("name", needle), token);
        boolean hasSize = false;
        for (int index = 0; index < keyValues.length; index += 2) {
            request.param(keyValues[index], keyValues[index + 1]);
            hasSize = hasSize || "size".equals(keyValues[index]);
        }
        if (!hasSize) {
            request.param("size", "100");
        }
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private Map<?, ?> schema(Map<String, Object> parameter) {
        return (Map<?, ?>) parameter.get("schema");
    }

    private Map<String, Object> assertStandardBadRequest(MockHttpServletRequestBuilder request) throws Exception {
        Map<String, Object> body = JsonPath.read(mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString(), "$");
        assertTrue(body.get("timestamp") instanceof String);
        assertEquals(400, ((Number) body.get("status")).intValue());
        assertEquals("Bad Request", body.get("error"));
        assertTrue(body.get("message") instanceof String message && !message.isBlank());
        assertTrue(body.get("fieldErrors") instanceof Map<?, ?>);
        return body;
    }

    private String unfilteredModels(String token) throws Exception {
        return mockMvc.perform(json(get("/api/models?size=100"), token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private void assertSamePage(String expected, String actual) {
        assertEquals(ids(expected), ids(actual));
        assertEquals(((Number) JsonPath.read(expected, "$.totalElements")).longValue(),
                ((Number) JsonPath.read(actual, "$.totalElements")).longValue());
        assertEquals(((Number) JsonPath.read(expected, "$.totalPages")).intValue(),
                ((Number) JsonPath.read(actual, "$.totalPages")).intValue());
    }

    private void assertModelPage(String response, List<Long> expectedIds, int expectedTotal, int expectedPages) {
        assertEquals(expectedIds, ids(response));
        assertEquals(expectedTotal, ((Number) JsonPath.read(response, "$.totalElements")).intValue());
        assertEquals(expectedPages, ((Number) JsonPath.read(response, "$.totalPages")).intValue());
        assertEquals(PAGE_RESPONSE_PROPERTIES, ((Map<?, ?>) JsonPath.read(response, "$")).keySet());
        List<Map<String, Object>> content = JsonPath.read(response, "$.content");
        for (Map<String, Object> row : content) {
            assertEquals(MODEL_RESPONSE_PROPERTIES, row.keySet());
        }
    }

    private List<Long> ids(String response) {
        List<?> raw = JsonPath.read(response, "$.content[*].id");
        return raw.stream().map(value -> ((Number) value).longValue()).toList();
    }

    private List<Long> associations(String token, long modelId) throws Exception {
        String response = mockMvc.perform(json(get("/api/models/{id}", modelId), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<?> raw = JsonPath.read(response, "$.pilots[*].id");
        return raw.stream().map(value -> ((Number) value).longValue()).toList();
    }

    private void associatePilot(String token, long modelId, long pilotId) throws Exception {
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), token)
                        .content("{\"pilotId\":" + pilotId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pilots.length()").value(2));
    }

    private long createPilot(String token, String name) throws Exception {
        String response = mockMvc.perform(json(post("/api/pilots"), token)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createModel(String token, long pilotId, String name, String type, String status, String wingspan,
            String weight) throws Exception {
        String response = mockMvc.perform(json(post("/api/models"), token)
                        .content("{\"pilotId\":" + pilotId + ",\"name\":\"" + name
                                + "\",\"buildDate\":\"2024-01-01\",\"status\":\"" + status + "\",\"type\":\""
                                + type + "\",\"wingspanMm\":" + wingspan + ",\"weightGrams\":" + weight + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private List<String> readerTokens(String admin) throws Exception {
        Registered pilot = registerUser();
        Registered viewerRegistration = registerUser();
        setRole(admin, viewerRegistration.userId(), "VIEWER");
        String viewer = loginUser(viewerRegistration.username());
        return List.of(admin, pilot.token(), viewer);
    }

    private Registered registerUser() throws Exception {
        String username = "filter" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + username + "\",\"username\":\"" + username
                                + "\",\"email\":\"synthetic-" + username + "@example.org\","
                                + "\"password\":\"PilotPassword123!\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Registered(username, JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue());
    }

    private String loginUser(String username) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"PilotPassword123!\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private String loginAdmin() throws Exception {
        String result = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"test-admin","password":"StrongTestPassword123!"}
                                """))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(result, "$.token");
    }

    private void setRole(String admin, long userId, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), admin)
                        .content("{\"role\":\"" + role + "\"}"))
                .andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private String nonce() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private record Registered(String username, String token, long userId) {
    }
}
