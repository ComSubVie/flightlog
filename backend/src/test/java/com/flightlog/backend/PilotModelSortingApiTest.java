package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-pilot-model-sorting;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PilotModelSortingApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "StrongTestPassword123!";
    private static final int RECORD_COUNT = 24;
    private static final int PAGE_SIZE = 10;
    private static final String PILOT_SORT_ERROR = "Pilot sort must be flightCount, totalDurationSeconds, "
            + "averageDurationSeconds, or lastFlightDate";
    private static final String MODEL_SORT_ERROR = "Model sort must be flightCount, totalDurationSeconds, "
            + "averageDurationSeconds, or usagePerPilot";
    private static final String ORDER_ERROR = "Sort order must be asc or desc";
    private static final String ORDER_WITHOUT_SORT_ERROR = "Sort order requires a sort key";
    private static final String PILOT_SORT_DESCRIPTION = "Optional pilot sort key. Missing, empty, or whitespace-only "
            + "applies the default order; surrounding whitespace is trimmed; the value must be flightCount, "
            + "totalDurationSeconds, averageDurationSeconds, or lastFlightDate and any other value returns 400.";
    private static final String MODEL_SORT_DESCRIPTION = "Optional model sort key. Missing, empty, or whitespace-only "
            + "applies the existing order; surrounding whitespace is trimmed; the value must be flightCount, "
            + "totalDurationSeconds, averageDurationSeconds, or usagePerPilot and any other value returns 400.";
    private static final String ORDER_DESCRIPTION = "Optional sort direction, asc or desc. Missing, empty, or "
            + "whitespace-only defaults to desc when sort is present; surrounding whitespace is trimmed; an order "
            + "without sort or any other value returns 400.";
    private static final String PUBLIC_FIELD_NAME = "Sorting Public Field";

    @Autowired
    private MockMvc mockMvc;

    private String adminToken;
    private String pilotToken;
    private String viewerToken;
    private long publicFieldId;
    private final List<PilotMeta> pilots = new ArrayList<>();
    private final List<ModelMeta> models = new ArrayList<>();
    private final Map<Long, Set<Long>> modelPilots = new HashMap<>();

    @BeforeAll
    void createSyntheticFixture() throws Exception {
        adminToken = loginAdmin();
        Account pilotAccount = createAccount("sorting-pilot");
        Account viewerAccount = createAccount("sorting-viewer");
        role(adminToken, pilotAccount.userId(), "PILOT");
        role(adminToken, viewerAccount.userId(), "VIEWER");
        pilotToken = login(pilotAccount.username(), PASSWORD);
        viewerToken = login(viewerAccount.username(), PASSWORD);
        publicFieldId = createAirfield(adminToken, PUBLIC_FIELD_NAME);

        for (int index = 1; index <= RECORD_COUNT; index++) {
            String pilotName = "Sorting Pilot " + String.format("%02d", index);
            String modelName = "Sorting Model " + String.format("%02d", index);
            long pilotId = createPilot(adminToken, pilotName);
            addManager(adminToken, pilotId, pilotAccount.userId());
            String type = index % 2 == 1 ? "PLANE" : "HELICOPTER";
            String status = index <= 12 ? "READY" : "RETIRED";
            int size = 100 + index;
            int weight = index * 10;
            long modelId = createModel(adminToken, pilotId, modelName, type, status, size, weight);
            pilots.add(new PilotMeta(index, pilotId, pilotName, 0, 0, 0, null));
            models.add(new ModelMeta(index, modelId, modelName, 0, 0, 0, 1, BigDecimal.ZERO,
                    type, status, size, weight));
            modelPilots.put(modelId, new HashSet<>(Set.of(pilotId)));
        }
        addModelAssociations();
        createSortingFlights();
        for (PilotMeta pilot : pilots) {
            long[] aggregate = aggregateFlightsForPilot(pilot);
            pilot.replaceAggregate(aggregate[0], aggregate[1], (int) aggregate[2],
                    pilot.lastDate());
        }
        for (ModelMeta model : models) {
            long[] aggregate = aggregateFlightsForModel(model);
            model.replaceAggregate(aggregate[0], aggregate[1], modelPilots.get(model.id()).size());
        }
    }

    private void addModelAssociations() throws Exception {
        Map<Integer, List<Integer>> extras = Map.of(
                2, List.of(11),
                3, List.of(11, 12),
                4, List.of(11, 12, 13),
                6, List.of(11),
                7, List.of(11, 12, 13, 14, 15),
                8, List.of(11, 12, 13),
                10, List.of(11, 12));
        for (Map.Entry<Integer, List<Integer>> entry : extras.entrySet()) {
            long modelId = models.get(entry.getKey() - 1).id();
            for (int pilotIndex : entry.getValue()) {
                long pilotId = pilots.get(pilotIndex - 1).id();
                associatePilot(adminToken, modelId, pilotId);
                modelPilots.get(modelId).add(pilotId);
            }
        }
    }

    private void createSortingFlights() throws Exception {
        String[][] dateGroups = {
            {"2025-01-01T10:00:00Z", "2025-01-02T10:00:00Z", "2025-01-03T10:00:00Z"},
            {"2025-01-03T10:00:00Z", "2025-01-04T10:00:00Z", "2025-01-05T10:00:00Z"},
            {"2024-12-31T10:00:00Z", "2025-01-01T10:00:00Z", "2025-01-02T10:00:00Z"},
            {"2025-01-02T10:00:00Z", "2025-01-03T10:00:00Z", "2025-01-04T10:00:00Z"},
            {"2025-01-31T10:00:00Z", "2025-02-01T10:00:00Z"},
            {"2025-01-30T10:00:00Z", "2025-02-01T10:00:00Z"},
            {"2025-02-01T10:00:00Z", "2025-02-02T10:00:00Z"},
            {"2025-02-01T10:00:00Z", "2025-02-02T10:00:00Z"},
            {"2024-12-31T10:00:00Z"},
            {"2024-12-31T10:00:00Z"},
        };
        int[][] durationGroups = {
            {10, 20, 30}, {10, 20, 30}, {10, 20, 30}, {10, 20, 30},
            {1, 2}, {2, 2}, {1, 2}, {2, 2}, {5}, {5},
        };
        for (int pilotIndex = 1; pilotIndex <= 10; pilotIndex++) {
            PilotMeta pilot = pilots.get(pilotIndex - 1);
            ModelMeta model = models.get(pilotIndex - 1);
            String[] dates = dateGroups[pilotIndex - 1];
            int[] durations = durationGroups[pilotIndex - 1];
            for (int flightIndex = 0; flightIndex < dates.length; flightIndex++) {
                createFlight(adminToken, pilot.id(), model.id(), dates[flightIndex], durations[flightIndex]);
            }
        }
        for (int index = 0; index < 10; index++) {
            PilotMeta pilot = pilots.get(index);
            String lastDate = dateGroups[index][dateGroups[index].length - 1].substring(0, 10);
            pilot.setLastDate(lastDate);
        }
    }

    private long[] aggregateFlightsForPilot(PilotMeta pilot) throws Exception {
        return aggregate("/api/flights?size=100&pilotId=" + pilot.id());
    }

    private long[] aggregateFlightsForModel(ModelMeta model) throws Exception {
        return aggregate("/api/flights?size=100&modelId=" + model.id());
    }

    private long[] aggregate(String path) throws Exception {
        JsonNode page = tree(mockMvc.perform(get(path).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        long count = page.path("totalElements").longValue();
        long duration = 0;
        for (JsonNode row : page.path("content")) {
            duration += row.path("durationSeconds").longValue();
        }
        return new long[] {count, duration, averageSeconds(count, duration)};
    }

    @Test
    void sortedPagesMatchIndependentOrderForEveryKeyAndDirection() throws Exception {
        assertDefaultOrder();
        for (String sort : List.of("flightCount", "totalDurationSeconds", "averageDurationSeconds",
                "lastFlightDate")) {
            for (String order : List.of("asc", "desc")) {
                assertSortedPilotPages(sort, order);
                assertSortedModelPages(sort.equals("lastFlightDate") ? "usagePerPilot" : sort, order);
            }
        }
        assertSortedPilotPages("usagePerPilot", "desc", 400, PILOT_SORT_ERROR, "sort");
        assertSortedModelPages("lastFlightDate", "desc", 400, MODEL_SORT_ERROR, "sort");
        assertTrimmedAndBlankDefaults();
    }

    private void assertSortedPilotPages(String sort, String order) throws Exception {
        assertSortedPilotPages(sort, order, 200, null, null);
    }

    private void assertSortedPilotPages(String sort, String order, int status, String message, String field)
            throws Exception {
        if (status == 200) {
            List<Long> expected = expectedPilotOrder(sort, order);
            PageResult result = fetchPages("/api/pilots", Map.of("sort", sort, "order", order), PAGE_SIZE,
                    "pilot " + sort + " " + order);
            assertEquals(RECORD_COUNT, result.totalElements(), "pilot totalElements unchanged");
            assertEquals(3, result.totalPages(), "pilot totalPages unchanged");
            assertEquals(expected, result.ids(), "pilot sorted order for " + sort + " " + order);
        } else {
            assertSortError("/api/pilots", Map.of("sort", sort, "order", order), status, message, field);
        }
    }

    private void assertSortedModelPages(String sort, String order) throws Exception {
        assertSortedModelPages(sort, order, 200, null, null);
    }

    private void assertSortedModelPages(String sort, String order, int status, String message, String field)
            throws Exception {
        if (status == 200) {
            List<Long> expected = expectedModelOrder(sort, order);
            PageResult result = fetchPages("/api/models", Map.of("sort", sort, "order", order), PAGE_SIZE,
                    "model " + sort + " " + order);
            assertEquals(RECORD_COUNT, result.totalElements(), "model totalElements unchanged");
            assertEquals(3, result.totalPages(), "model totalPages unchanged");
            assertEquals(expected, result.ids(), "model sorted order for " + sort + " " + order);
        } else {
            assertSortError("/api/models", Map.of("sort", sort, "order", order), status, message, field);
        }
    }

    private void assertDefaultOrder() throws Exception {
        List<Long> expectedPilots = pilots.stream().map(PilotMeta::id).sorted().toList();
        List<Long> expectedModels = models.stream().map(ModelMeta::id).sorted().toList();
        PageResult pilotBaseline = fetchPages("/api/pilots", Map.of(), PAGE_SIZE, "pilot baseline");
        assertEquals(expectedPilots, pilotBaseline.ids(), "pilot baseline default order");
        PageResult modelBaseline = fetchPages("/api/models", Map.of(), PAGE_SIZE, "model baseline");
        assertEquals(expectedModels, modelBaseline.ids(), "model baseline default order");
        PageResult pilotBlank = fetchPages("/api/pilots", Map.of("sort", "   ", "order", "  "), PAGE_SIZE,
                "pilot blank sort");
        assertEquals(pilotBaseline.ids(), pilotBlank.ids(), "blank pilot sort applies default order");
        PageResult modelBlank = fetchPages("/api/models", Map.of("sort", "\t", "order", ""), PAGE_SIZE,
                "model blank sort");
        assertEquals(modelBaseline.ids(), modelBlank.ids(), "blank model sort applies default order");
    }

    private void assertTrimmedAndBlankDefaults() throws Exception {
        PageResult trimmed = fetchPages("/api/pilots", Map.of("sort", "  flightCount  ", "order", "  asc  "),
                PAGE_SIZE, "pilot trimmed");
        assertEquals(expectedPilotOrder("flightCount", "asc"), trimmed.ids(), "trimmed valid pilot sort");
        PageResult blankOrder = fetchPages("/api/pilots", Map.of("sort", " flightCount ", "order", "   "),
                PAGE_SIZE, "pilot blank order");
        assertEquals(expectedPilotOrder("flightCount", "desc"), blankOrder.ids(),
                "blank order defaults to desc when sort is present");
        PageResult modelWhitespaceOrder = fetchPages("/api/models",
                Map.of("sort", " usagePerPilot ", "order", "   "), PAGE_SIZE, "model blank order");
        assertEquals(expectedModelOrder("usagePerPilot", "desc"), modelWhitespaceOrder.ids(),
                "trimmed model sort and blank order default desc");
    }

    private void assertSortError(String path, Map<String, String> params, int status, String message, String field)
            throws Exception {
        MockHttpServletRequestBuilder request = get(path);
        params.forEach(request::param);
        request.header("Authorization", "Bearer " + adminToken);
        var response = mockMvc.perform(request).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        assertEquals(status, response.getStatus(), path + " " + params + " response " + response.getContentAsString());
        Map<String, Object> body = JsonPath.read(response.getContentAsString(), "$");
        assertEquals(Set.of("timestamp", "status", "error", "message", "fieldErrors"), body.keySet(),
                path + " error properties");
        assertEquals(message, body.get("message"), path + " error message");
        assertTrue(body.get("fieldErrors") instanceof Map<?, ?> fieldErrors && fieldErrors.containsKey(field),
                path + " field error " + field);
    }

    private List<Long> expectedPilotOrder(String key, String order) {
        boolean ascending = order.equals("asc");
        List<PilotMeta> sorted = new ArrayList<>(pilots);
        sorted.sort((left, right) -> {
            int result;
            if (key.equals("lastFlightDate")) {
                result = compareDates(left.lastDate(), right.lastDate(), ascending);
            } else {
                result = compareNumbers(pilotValue(left, key), pilotValue(right, key), ascending);
            }
            return result == 0 ? Long.compare(left.id(), right.id()) : result;
        });
        return sorted.stream().map(PilotMeta::id).toList();
    }

    private long pilotValue(PilotMeta pilot, String key) {
        return switch (key) {
            case "flightCount" -> pilot.flightCount();
            case "totalDurationSeconds" -> pilot.totalDurationSeconds();
            case "averageDurationSeconds" -> pilot.averageDurationSeconds();
            default -> throw new IllegalArgumentException(key);
        };
    }

    private int compareNumbers(long left, long right, boolean ascending) {
        if (left == right) {
            return 0;
        }
        return ascending ? Long.compare(left, right) : Long.compare(right, left);
    }

    private int compareDates(String left, String right, boolean ascending) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        int result = left.compareTo(right);
        if (result == 0) {
            return 0;
        }
        return ascending ? result : -result;
    }

    private List<Long> expectedModelOrder(String key, String order) {
        boolean ascending = order.equals("asc");
        List<ModelMeta> sorted = new ArrayList<>(models);
        sorted.sort((left, right) -> {
            int result;
            if (key.equals("usagePerPilot")) {
                result = left.usagePerPilot().compareTo(right.usagePerPilot());
                if (!ascending) {
                    result = -result;
                }
            } else {
                result = compareNumbers(modelValue(left, key), modelValue(right, key), ascending);
            }
            return result == 0 ? Long.compare(left.id(), right.id()) : result;
        });
        return sorted.stream().map(ModelMeta::id).toList();
    }

    private long modelValue(ModelMeta model, String key) {
        return switch (key) {
            case "flightCount" -> model.flightCount();
            case "totalDurationSeconds" -> model.totalDurationSeconds();
            case "averageDurationSeconds" -> model.averageDurationSeconds();
            default -> throw new IllegalArgumentException(key);
        };
    }

    private PageResult fetchPages(String path, Map<String, String> params, int size, String label)
            throws Exception {
        List<Long> ids = new ArrayList<>();
        long totalElements = -1;
        int totalPages = -1;
        int page = 0;
        do {
            MockHttpServletRequestBuilder request = get(path);
            request.param("page", String.valueOf(page)).param("size", String.valueOf(size));
            params.forEach(request::param);
            request.header("Authorization", "Bearer " + adminToken);
            var mockResponse = mockMvc.perform(request).andReturn().getResponse();
            mockResponse.setCharacterEncoding("UTF-8");
            assertEquals(200, mockResponse.getStatus(), label + " " + params + " response "
                    + mockResponse.getContentAsString());
            JsonNode response = tree(mockResponse.getContentAsString());
            long pageTotal = response.path("totalElements").longValue();
            int pagePages = response.path("totalPages").intValue();
            if (totalElements == -1) {
                totalElements = pageTotal;
                totalPages = pagePages;
            } else {
                assertEquals(totalElements, pageTotal, label + " page " + page + " totalElements");
                assertEquals(totalPages, pagePages, label + " page " + page + " totalPages");
            }
            assertEquals(page, response.path("page").intValue(), label + " page number");
            assertEquals(size, response.path("size").intValue(), label + " page size");
            List<Long> pageIds = new ArrayList<>();
            for (JsonNode row : response.path("content")) {
                pageIds.add(row.path("id").longValue());
            }
            assertTrue(pageIds.size() <= size, label + " page content size");
            ids.addAll(pageIds);
            page++;
        } while (page < totalPages);
        assertEquals(new HashSet<>(ids).size(), ids.size(), label + " duplicate rows across pages");
        return new PageResult(ids, totalElements, totalPages);
    }

    @Test
    void sortValidationErrorsPreserveStoredRows() throws Exception {
        String beforePilots = listBody("/api/pilots?size=100");
        String beforeModels = listBody("/api/models?size=100");
        String beforeFlights = listBody("/api/flights?size=100");
        for (String invalidSort : List.of("FlightCount", "flightcount", "usagePerPilot", "bogus")) {
            assertSortError("/api/pilots", Map.of("sort", invalidSort), 400, PILOT_SORT_ERROR, "sort");
        }
        for (String invalidSort : List.of("FlightCount", "flightcount", "lastFlightDate", "bogus")) {
            assertSortError("/api/models", Map.of("sort", invalidSort), 400, MODEL_SORT_ERROR, "sort");
        }
        for (String invalidOrder : List.of("ASC", "Desc", "up", "ascending")) {
            assertSortError("/api/pilots", Map.of("sort", "flightCount", "order", invalidOrder), 400,
                    ORDER_ERROR, "order");
            assertSortError("/api/models", Map.of("sort", "usagePerPilot", "order", invalidOrder), 400,
                    ORDER_ERROR, "order");
        }
        assertSortError("/api/pilots", Map.of("order", "asc"), 400, ORDER_WITHOUT_SORT_ERROR, "order");
        assertSortError("/api/models", Map.of("order", "desc"), 400, ORDER_WITHOUT_SORT_ERROR, "order");
        assertSortError("/api/pilots", Map.of("sort", "   ", "order", "asc"), 400,
                ORDER_WITHOUT_SORT_ERROR, "order");
        assertSortError("/api/models", Map.of("sort", "", "order", "desc"), 400,
                ORDER_WITHOUT_SORT_ERROR, "order");
        assertSortError("/api/pilots", Map.of("order", "up"), 400, ORDER_WITHOUT_SORT_ERROR, "order");
        assertEquals(beforePilots, listBody("/api/pilots?size=100"), "sorting errors changed pilots");
        assertEquals(beforeModels, listBody("/api/models?size=100"), "sorting errors changed models");
        assertEquals(beforeFlights, listBody("/api/flights?size=100"), "sorting errors changed flights");
    }

    @Test
    void modelFiltersCombineWithSortingBeforePagination() throws Exception {
        List<Map<String, String>> filters = List.of(
                Map.of("pilotId", String.valueOf(pilots.get(10).id())),
                Map.of("name", "Sorting Model 0"),
                Map.of("type", "PLANE"),
                Map.of("status", "READY"),
                Map.of("minSizeMm", "115"),
                Map.of("maxSizeMm", "110"),
                Map.of("minWeightGrams", "50"),
                Map.of("maxWeightGrams", "100"));
        for (Map<String, String> filter : filters) {
            for (String order : List.of("asc", "desc")) {
                Map<String, String> params = new LinkedHashMap<>(filter);
                params.put("sort", "flightCount");
                params.put("order", order);
                List<Long> matching = models.stream().filter(model -> matches(model, filter))
                        .map(ModelMeta::id).toList();
                List<Long> expected = expectedModelOrder("flightCount", order).stream()
                        .filter(matching::contains).toList();
                PageResult result = fetchPages("/api/models", params, 5,
                        "model filter " + filter + " " + order);
                assertEquals(matching.size(), result.totalElements(),
                        "model filtered totalElements for " + filter);
                assertEquals((matching.size() + 4) / 5, result.totalPages(),
                        "model filtered totalPages for " + filter);
                assertEquals(expected, result.ids(), "model filtered sorted order for " + filter + " " + order);
            }
        }
        Map<String, String> blankFilters = new LinkedHashMap<>();
        for (String key : List.of("name", "minSizeMm", "maxSizeMm", "minWeightGrams", "maxWeightGrams")) {
            blankFilters.put(key, "   ");
        }
        blankFilters.put("sort", "flightCount");
        blankFilters.put("order", "desc");
        PageResult blank = fetchPages("/api/models", blankFilters, 5, "model blank filters with sort");
        assertEquals(expectedModelOrder("flightCount", "desc"), blank.ids(),
                "blank model filters keep sorted order");
        PageResult unfiltered = fetchPages("/api/models", Map.of("sort", "flightCount", "order", "desc"), 5,
                "model unfiltered sorted");
        assertEquals(unfiltered.ids(), blank.ids(), "blank filters equal no filters");
    }

    private boolean matches(ModelMeta model, Map<String, String> filter) {
        if (filter.containsKey("pilotId")) {
            long pilotId = Long.parseLong(filter.get("pilotId"));
            return modelPilots.get(model.id()).contains(pilotId);
        }
        if (filter.containsKey("name")) {
            return model.name().toLowerCase().contains(filter.get("name").toLowerCase());
        }
        if (filter.containsKey("type")) {
            return model.type().equals(filter.get("type"));
        }
        if (filter.containsKey("status")) {
            return model.status().equals(filter.get("status"));
        }
        if (filter.containsKey("minSizeMm")) {
            return model.size() >= Integer.parseInt(filter.get("minSizeMm"));
        }
        if (filter.containsKey("maxSizeMm")) {
            return model.size() <= Integer.parseInt(filter.get("maxSizeMm"));
        }
        if (filter.containsKey("minWeightGrams")) {
            return model.weight() >= Integer.parseInt(filter.get("minWeightGrams"));
        }
        if (filter.containsKey("maxWeightGrams")) {
            return model.weight() <= Integer.parseInt(filter.get("maxWeightGrams"));
        }
        return true;
    }

    @Test
    void rolesAndUnauthenticatedCallersKeepContract() throws Exception {
        String pilotSort = pageJson(pilotToken, "/api/pilots", Map.of("sort", "flightCount", "order", "desc",
                "page", "1", "size", "5"));
        String adminPilotSort = pageJson(adminToken, "/api/pilots", Map.of("sort", "flightCount", "order", "desc",
                "page", "1", "size", "5"));
        String viewerPilotSort = pageJson(viewerToken, "/api/pilots", Map.of("sort", "flightCount", "order", "desc",
                "page", "1", "size", "5"));
        assertEquals(adminPilotSort, pilotSort, "PILOT receives same sorted pilot page");
        assertEquals(adminPilotSort, viewerPilotSort, "VIEWER receives same sorted pilot page");
        String pilotModelSort = pageJson(pilotToken, "/api/models", Map.of("sort", "usagePerPilot", "order",
                "asc", "page", "1", "size", "5"));
        String adminModelSort = pageJson(adminToken, "/api/models", Map.of("sort", "usagePerPilot", "order", "asc",
                "page", "1", "size", "5"));
        String viewerModelSort = pageJson(viewerToken, "/api/models", Map.of("sort", "usagePerPilot", "order",
                "asc", "page", "1", "size", "5"));
        assertEquals(adminModelSort, pilotModelSort, "PILOT receives same sorted model page");
        assertEquals(adminModelSort, viewerModelSort, "VIEWER receives same sorted model page");
        mockMvc.perform(get("/api/pilots").param("sort", "flightCount")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/models").param("sort", "usagePerPilot")).andExpect(status().isUnauthorized());
    }

    private String pageJson(String token, String path, Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder request = get(path);
        params.forEach(request::param);
        request.header("Authorization", "Bearer " + token);
        return tree(mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).toString();
    }

    @Test
    void openApiDocumentsSortParametersExactly() throws Exception {
        JsonNode document = tree(mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertQueryParameters(document, "/api/pilots", List.of("page", "size", "search", "sort", "order"),
                PILOT_SORT_DESCRIPTION, List.of("flightCount", "totalDurationSeconds", "averageDurationSeconds",
                        "lastFlightDate"));
        assertQueryParameters(document, "/api/models", List.of("page", "size", "pilotId", "name", "type", "status",
                        "minSizeMm", "maxSizeMm", "minWeightGrams", "maxWeightGrams", "sort", "order"),
                MODEL_SORT_DESCRIPTION, List.of("flightCount", "totalDurationSeconds", "averageDurationSeconds",
                        "usagePerPilot"));
    }

    private void assertQueryParameters(JsonNode document, String path, List<String> expectedNames,
            String sortDescription, List<String> sortValues) {
        JsonNode parameters = document.path("paths").path(path).path("get").path("parameters");
        List<String> names = new ArrayList<>();
        JsonNode sortNode = null;
        JsonNode orderNode = null;
        for (JsonNode parameter : parameters) {
            names.add(parameter.path("name").asText());
            assertEquals("query", parameter.path("in").asText(), parameter.path("name") + " location");
            assertTrue(parameter.path("required").isBoolean() && !parameter.path("required").asBoolean(),
                    parameter.path("name") + " required false");
            if ("sort".equals(parameter.path("name").asText())) {
                sortNode = parameter;
            }
            if ("order".equals(parameter.path("name").asText())) {
                orderNode = parameter;
            }
        }
        assertEquals(expectedNames, names, path + " query parameter names");
        assertNotNullNode(sortNode, path + " sort parameter");
        assertNotNullNode(orderNode, path + " order parameter");
        assertEquals(sortDescription, sortNode.path("description").asText(), path + " sort description");
        assertEquals(sortDescription, sortNode.path("schema").path("description").asText(),
                path + " sort schema description");
        assertEquals("string", sortNode.path("schema").path("type").asText(), path + " sort type");
        assertFalse(sortNode.path("schema").has("format"), path + " sort schema format");
        assertEquals(sortValues, textList(sortNode.path("schema").path("enum")), path + " sort enum");
        assertEquals(ORDER_DESCRIPTION, orderNode.path("description").asText(), path + " order description");
        assertEquals(ORDER_DESCRIPTION, orderNode.path("schema").path("description").asText(),
                path + " order schema description");
        assertEquals("string", orderNode.path("schema").path("type").asText(), path + " order type");
        assertFalse(orderNode.path("schema").has("format"), path + " order schema format");
        assertEquals(List.of("asc", "desc"), textList(orderNode.path("schema").path("enum")), path + " order enum");
    }

    private void assertNotNullNode(JsonNode node, String label) {
        assertTrue(node != null && node.isObject(), label);
    }

    private List<String> textList(JsonNode node) {
        assertTrue(node.isArray(), "expected array");
        List<String> values = new ArrayList<>();
        node.forEach(value -> values.add(value.asText()));
        return values;
    }

    private static long averageSeconds(long count, long duration) {
        if (count == 0) {
            return 0;
        }
        return BigDecimal.valueOf(duration).divide(BigDecimal.valueOf(count), 0, RoundingMode.HALF_UP).longValue();
    }

    private static BigDecimal usagePerPilot(long count, int pilotCount) {
        if (pilotCount == 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return BigDecimal.valueOf(count).divide(BigDecimal.valueOf(pilotCount), 2, RoundingMode.HALF_UP);
    }

    private String listBody(String path) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private JsonNode tree(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception exception) {
            throw new AssertionError("Response could not be parsed as JSON", exception);
        }
    }

    private long createPilot(String token, String name) throws Exception {
        String response = mockMvc.perform(json(post("/api/pilots"), token)
                        .content(MAPPER.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private void addManager(String token, long pilotId, long userId) throws Exception {
        mockMvc.perform(json(post("/api/pilots/{id}/managers", pilotId), token)
                        .content(MAPPER.writeValueAsString(Map.of("userId", userId))))
                .andExpect(status().isOk());
    }

    private long createModel(String token, long pilotId, String name, String type, String status, int size,
            int weight) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("name", name);
        body.put("status", status);
        body.put("type", type);
        body.put("wingspanMm", size);
        body.put("weightGrams", weight);
        String response = mockMvc.perform(json(post("/api/models"), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private void associatePilot(String token, long modelId, long pilotId) throws Exception {
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), token)
                        .content(MAPPER.writeValueAsString(Map.of("pilotId", pilotId))))
                .andExpect(status().isOk());
    }

    private long createAirfield(String token, String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("latitude", 47.1);
        body.put("longitude", 15.1);
        body.put("visibility", "PUBLIC");
        String response = mockMvc.perform(json(post("/api/airfields"), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private long createFlight(String token, long pilotId, long modelId, String takeoffAt, int durationSeconds)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("airfieldId", publicFieldId);
        body.put("modelId", modelId);
        body.put("batteryIds", List.of());
        body.put("takeoffAt", takeoffAt);
        body.put("durationSeconds", durationSeconds);
        body.put("takeoffLandingCount", 1);
        body.put("event", "Synthetic sorting flight");
        String response = mockMvc.perform(json(post("/api/flights"), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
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
        return login("test-admin", PASSWORD);
    }

    private void role(String adminToken, long userId, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), adminToken)
                        .content(MAPPER.writeValueAsString(Map.of("role", role))))
                .andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token);
    }

    private record PageResult(List<Long> ids, long totalElements, int totalPages) {
    }

    private record Account(String username, long userId) {
    }

    private static final class PilotMeta {
        private final int index;
        private final long id;
        private final String name;
        private long flightCount;
        private long totalDurationSeconds;
        private long averageDurationSeconds;
        private String lastDate;

        PilotMeta(int index, long id, String name, long flightCount, long totalDurationSeconds,
                long averageDurationSeconds, String lastDate) {
            this.index = index;
            this.id = id;
            this.name = name;
            this.flightCount = flightCount;
            this.totalDurationSeconds = totalDurationSeconds;
            this.averageDurationSeconds = averageDurationSeconds;
            this.lastDate = lastDate;
        }

        long id() {
            return id;
        }

        long flightCount() {
            return flightCount;
        }

        long totalDurationSeconds() {
            return totalDurationSeconds;
        }

        long averageDurationSeconds() {
            return averageDurationSeconds;
        }

        String lastDate() {
            return lastDate;
        }

        void setLastDate(String value) {
            this.lastDate = value;
        }

        void replaceAggregate(long count, long duration, int average, String date) {
            this.flightCount = count;
            this.totalDurationSeconds = duration;
            this.averageDurationSeconds = average;
            this.lastDate = date;
        }
    }

    private static final class ModelMeta {
        private final int index;
        private final long id;
        private final String name;
        private long flightCount;
        private long totalDurationSeconds;
        private long averageDurationSeconds;
        private int pilotCount;
        private BigDecimal usagePerPilot;
        private final String type;
        private final String status;
        private final int size;
        private final int weight;

        ModelMeta(int index, long id, String name, long flightCount, long totalDurationSeconds,
                long averageDurationSeconds, int pilotCount, BigDecimal usagePerPilot, String type, String status,
                int size, int weight) {
            this.index = index;
            this.id = id;
            this.name = name;
            this.flightCount = flightCount;
            this.totalDurationSeconds = totalDurationSeconds;
            this.averageDurationSeconds = averageDurationSeconds;
            this.pilotCount = pilotCount;
            this.usagePerPilot = usagePerPilot;
            this.type = type;
            this.status = status;
            this.size = size;
            this.weight = weight;
        }

        long id() {
            return id;
        }

        String name() {
            return name;
        }

        long flightCount() {
            return flightCount;
        }

        long totalDurationSeconds() {
            return totalDurationSeconds;
        }

        long averageDurationSeconds() {
            return averageDurationSeconds;
        }

        BigDecimal usagePerPilot() {
            return usagePerPilot;
        }

        String type() {
            return type;
        }

        String status() {
            return status;
        }

        int size() {
            return size;
        }

        int weight() {
            return weight;
        }

        void replaceAggregate(long count, long duration, int pilots) {
            this.flightCount = count;
            this.totalDurationSeconds = duration;
            this.pilotCount = pilots;
            this.averageDurationSeconds = averageSeconds(count, duration);
            this.usagePerPilot = PilotModelSortingApiTest.usagePerPilot(count, pilots);
        }
    }
}
