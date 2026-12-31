package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=saved-view-admin",
        "flightlog.bootstrap-admin.password=StrongSavedViewPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-saved-views;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SavedViewApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "StrongSavedViewPassword123!";
    private static final List<String> KINDS = List.of("PILOTS", "MODELS", "AIRFIELDS", "FLIGHTS", "BATTERIES",
            "STATISTICS");
    private static final Map<String, List<String>> ALLOWED_KEYS = Map.of(
            "PILOTS", List.of("search", "sort", "order"),
            "MODELS", List.of("name", "type", "status", "minSizeMm", "maxSizeMm", "minWeightGrams",
                    "maxWeightGrams", "sort", "order"),
            "AIRFIELDS", List.of("search", "sort", "order"),
            "FLIGHTS", List.of("search", "pilotId", "modelId", "airfieldId", "batteryId", "fromDate", "toDate",
                    "sort", "order"),
            "BATTERIES", List.of("name", "sort", "order"),
            "STATISTICS", List.of("pilotId", "modelId", "airfieldId", "batteryId", "fromDate", "toDate"));
    private static final Set<String> RESPONSE_PROPERTIES = Set.of("id", "kind", "name", "filters");
    private static final Set<String> ERROR_PROPERTIES = Set.of("timestamp", "status", "error", "message",
            "fieldErrors");
    private static final Set<String> PAGE_PROPERTIES = Set.of("content", "page", "size", "totalElements",
            "totalPages");
    private static final String LIST_DESCRIPTION = "Lists only the authenticated caller's private saved views and "
            + "is read-only. The optional kind filter selects one view type; missing, empty, or whitespace-only "
            + "kind applies no filter. Results are ordered by kind in enum declaration order, then name "
            + "case-insensitive ascending, then ID ascending, and pagination metadata describes the matching "
            + "saved views.";
    private static final String CREATE_DESCRIPTION = "Creates one private saved view for the authenticated caller. "
            + "The name is trimmed before validation and storage; it must be nonblank and at most 80 characters, "
            + "duplicate names for the same user and kind are rejected case-insensitively, and filter keys must "
            + "be allowed for the kind with string values trimmed and blank values omitted. The create writes no "
            + "audit entry and changes no other rows.";
    private static final String DELETE_DESCRIPTION = "Deletes one saved view owned by the authenticated caller "
            + "and returns bodyless 204. A missing view and a view owned by another user both return 404 without "
            + "disclosing the owner. The delete writes no audit entry and changes no other rows.";
    private static final String RESPONSE_FILTERS_DESCRIPTION = "Object mapping view-specific filter keys to "
            + "trimmed nonblank string values; blank values are omitted.";
    private static final String REQUEST_FILTERS_DESCRIPTION = "Object mapping allowed view-specific filter keys to "
            + "string values; keys must be supported by the selected kind, values are trimmed and blank values "
            + "are omitted, and unknown keys or non-string values return 400.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Account admin;
    private Account pilot;
    private Account viewer;

    @BeforeAll
    void createAccounts() throws Exception {
        admin = new Account("saved-view-admin", 0, login("saved-view-admin", PASSWORD));
        admin = new Account(admin.username(), userId(admin.token()), admin.token());
        pilot = register("saved-view-pilot");
        viewer = register("saved-view-viewer");
        mockMvc.perform(authenticatedJson(patch("/api/users/{id}/role", viewer.userId()), admin.token())
                        .content(json(Map.of("role", "VIEWER"))))
                .andExpect(status().isOk());
        viewer = new Account(viewer.username(), viewer.userId(), login(viewer.username(), PASSWORD));
    }

    @BeforeEach
    void clearSavedViews() {
        jdbcTemplate.update("delete from saved_views");
    }

    @Test
    void listsOnlyOwnedViewsWithExactKindOrderFiltersAndPaginationMetadata() throws Exception {
        long alpha = createView(admin.token(), "PILOTS", "  alpha pilots  ",
                Map.of("search", "  Club Alpha  ", "sort", "  flightCount  ", "order", "  desc  "));
        long zeta = createView(admin.token(), "PILOTS", "Zeta pilots", Map.of("search", "Zeta"));
        long model = createView(admin.token(), "MODELS", "Model view",
                Map.of("name", "Synthetic", "type", "PLANE"));
        long airfield = createView(admin.token(), "AIRFIELDS", "Airfield view", Map.of("search", "Meadow"));
        long flight = createView(admin.token(), "FLIGHTS", "Flight view",
                Map.of("pilotId", "7", "fromDate", "2026-01-01"));
        long battery = createView(admin.token(), "BATTERIES", "Battery view", Map.of("name", "Pack"));
        long statistics = createView(admin.token(), "STATISTICS", "Statistics view",
                Map.of("airfieldId", "5", "toDate", "2026-12-31"));
        long pilotOwn = createView(pilot.token(), "PILOTS", "alpha pilots", Map.of("search", "Pilot only"));
        long viewerOwn = createView(viewer.token(), "MODELS", "Viewer model", Map.of("name", "Viewer"));

        JsonNode adminPage = list(admin.token(), Map.of());
        assertEquals(PAGE_PROPERTIES, propertyNames(adminPage));
        assertEquals(7, adminPage.path("totalElements").asInt());
        assertEquals(1, adminPage.path("totalPages").asInt());
        assertEquals(0, adminPage.path("page").asInt());
        assertEquals(20, adminPage.path("size").asInt());
        List<Long> orderedIds = ids(adminPage);
        assertEquals(List.of(alpha, zeta, model, airfield, flight, battery, statistics), orderedIds,
                "saved views are ordered by kind declaration order, name case-insensitively, then ID");
        for (JsonNode row : adminPage.path("content")) {
            assertEquals(RESPONSE_PROPERTIES, propertyNames(row));
            assertFalse(row.has("transferKey"));
            assertFalse(row.has("version"));
            assertFalse(row.has("userId"));
        }
        JsonNode first = adminPage.path("content").get(0);
        assertEquals("alpha pilots", first.path("name").asText());
        assertEquals("Club Alpha", first.path("filters").path("search").asText());
        assertEquals("flightCount", first.path("filters").path("sort").asText());
        assertEquals("desc", first.path("filters").path("order").asText());

        assertEquals(List.of(pilotOwn), ids(list(pilot.token(), Map.of())));
        assertEquals(List.of(viewerOwn), ids(list(viewer.token(), Map.of())));
        assertEquals(Set.of(alpha, zeta), Set.copyOf(ids(list(admin.token(), Map.of("kind", "PILOTS")))));
        for (String kind : KINDS) {
            JsonNode filtered = list(admin.token(), Map.of("kind", kind));
            List<Long> expected = switch (kind) {
                case "PILOTS" -> List.of(alpha, zeta);
                default -> List.of(orderedIds.get(KINDS.indexOf(kind) + 1));
            };
            assertEquals(expected, ids(filtered), "kind filter " + kind);
            for (JsonNode row : filtered.path("content")) {
                assertEquals(kind, row.path("kind").asText());
            }
        }
        for (Map<String, String> blankKind : List.<Map<String, String>>of(Map.of(), Map.of("kind", ""),
                Map.of("kind", "   "), Map.of("kind", "\t "))) {
            assertEquals(orderedIds, ids(list(admin.token(), blankKind)),
                    "missing, empty, or whitespace-only kind applies no filter: " + blankKind);
        }

        JsonNode paged = list(admin.token(), Map.of("page", "0", "size", "3"));
        assertEquals(List.of(alpha, zeta, model), ids(paged));
        assertEquals(7, paged.path("totalElements").asInt());
        assertEquals(3, paged.path("totalPages").asInt());
        assertEquals(3, paged.path("size").asInt());
        JsonNode lastPage = list(admin.token(), Map.of("page", "2", "size", "3"));
        assertEquals(List.of(statistics), ids(lastPage));
        assertEquals(2, lastPage.path("page").asInt());
        assertEquals(7, lastPage.path("totalElements").asInt());
        assertEquals(3, lastPage.path("totalPages").asInt());
        JsonNode filteredPaged = list(admin.token(), Map.of("kind", "PILOTS", "page", "1", "size", "1"));
        assertEquals(List.of(zeta), ids(filteredPaged));
        assertEquals(2, filteredPaged.path("totalElements").asInt());
        assertEquals(2, filteredPaged.path("totalPages").asInt());

        jdbcTemplate.update("insert into saved_views (version, transfer_key, user_id, kind, name, filters)"
                + " values (0, 'tie-one', ?, 'STATISTICS', 'Case Tie', '{}')", admin.userId());
        long firstTie = jdbcTemplate.queryForObject(
                "select id from saved_views where transfer_key = 'tie-one'", Long.class);
        jdbcTemplate.update("insert into saved_views (version, transfer_key, user_id, kind, name, filters)"
                + " values (0, 'tie-two', ?, 'STATISTICS', 'case tie', '{}')", admin.userId());
        long secondTie = jdbcTemplate.queryForObject(
                "select id from saved_views where transfer_key = 'tie-two'", Long.class);
        List<Long> statisticsIds = ids(list(admin.token(), Map.of("kind", "STATISTICS")));
        assertTrue(statisticsIds.indexOf(firstTie) < statisticsIds.indexOf(secondTie),
                "equal case-insensitive names order by ID ascending");
    }

    @Test
    void listRejectsInvalidKindPaginationAndUnauthenticatedCalls() throws Exception {
        createView(admin.token(), "PILOTS", "Valid view", Map.of());
        for (String invalidKind : List.of("CALENDAR", "pilots", " FLIGHTS ", "FLIGHTS\t")) {
            String body = mockMvc.perform(authenticated(get("/api/saved-views"), admin.token())
                            .param("kind", invalidKind))
                    .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
            assertApiError(body, 400, "Request could not be parsed");
        }
        String invalidPage = mockMvc.perform(authenticated(get("/api/saved-views"), admin.token())
                        .param("page", "-1"))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertApiError(invalidPage, 400, "page must be non-negative and size must be between 1 and 100");
        for (String size : List.of("0", "101")) {
            String invalidSize = mockMvc.perform(authenticated(get("/api/saved-views"), admin.token())
                            .param("size", size))
                    .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
            assertApiError(invalidSize, 400, "page must be non-negative and size must be between 1 and 100");
        }
        String invalidPageText = mockMvc.perform(authenticated(get("/api/saved-views"), admin.token())
                        .param("page", "abc"))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertApiError(invalidPageText, 400, "Request could not be parsed");

        mockMvc.perform(get("/api/saved-views")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/saved-views").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("kind", "PILOTS", "name", "Unauthenticated", "filters", Map.of()))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/saved-views/{id}", 1L)).andExpect(status().isUnauthorized());
        assertEquals(1, savedViewCount());
    }

    @Test
    void createValidatesNormalizesAllKindsAndDuplicateNames() throws Exception {
        for (String kind : KINDS) {
            Map<String, Object> filters = new LinkedHashMap<>();
            for (String key : ALLOWED_KEYS.get(kind)) {
                filters.put(key, "  " + key + "-value  ");
            }
            String response = createResponse(admin.token(), kind, "  " + kind + " view  ", filters);
            JsonNode saved = MAPPER.readTree(response);
            assertSavedViewShape(saved, "created " + kind + " view");
            assertTrue(saved.path("id").asLong() > 0);
            assertEquals(kind, saved.path("kind").asText());
            assertEquals(kind + " view", saved.path("name").asText());
            Map<String, String> expected = new LinkedHashMap<>();
            for (String key : ALLOWED_KEYS.get(kind)) {
                expected.put(key, key + "-value");
            }
            assertEquals(expected, map(saved.path("filters")));
            Map<String, Object> stored = jdbcTemplate.queryForMap(
                    "select name, filters from saved_views where id = ?", saved.path("id").asLong());
            assertEquals(kind + " view", stored.get("NAME"));
            assertEquals(expected, MAPPER.readValue((String) stored.get("FILTERS"), Map.class));
        }

        JsonNode trimmed = MAPPER.readTree(createResponse(admin.token(), "PILOTS", "  Trimmed view  ",
                Map.of("search", "  Keep me  ", "sort", "   ", "order", "")));
        assertSavedViewShape(trimmed, "trimmed view");
        assertEquals("Trimmed view", trimmed.path("name").asText());
        assertEquals(Map.of("search", "Keep me"), map(trimmed.path("filters")));
        JsonNode empty = MAPPER.readTree(createResponse(admin.token(), "STATISTICS", "Empty filters", Map.of()));
        assertSavedViewShape(empty, "empty filters view");
        assertEquals(0, empty.path("filters").size());

        Map<String, String> invalidNames = new LinkedHashMap<>();
        invalidNames.put("", "Name must not be blank");
        invalidNames.put("   ", "Name must not be blank");
        invalidNames.put("\t\n", "Name must not be blank");
        for (Map.Entry<String, String> entry : invalidNames.entrySet()) {
            String body = createRawResponse(admin.token(), "PILOTS", entry.getKey(), Map.of());
            assertApiError(body, 400, entry.getValue(), "name");
        }
        String overlongName = "  " + "a".repeat(81) + "  ";
        assertApiError(createRawResponse(admin.token(), "PILOTS", overlongName, Map.of()),
                400, "Name must be 80 characters or fewer", "name");
        JsonNode maxName = MAPPER.readTree(createResponse(admin.token(), "PILOTS", "b".repeat(80), Map.of()));
        assertSavedViewShape(maxName, "max name view");
        assertEquals("b".repeat(80), maxName.path("name").asText());

        for (String kind : KINDS) {
            Set<String> unknownKeys = new LinkedHashSet<>(List.of("page", "size", "view", "create", "copyFrom",
                    "unknownKey"));
            for (String otherKind : KINDS) {
                for (String allowed : ALLOWED_KEYS.get(otherKind)) {
                    if (!ALLOWED_KEYS.get(kind).contains(allowed)) {
                        unknownKeys.add(allowed);
                    }
                }
            }
            for (String unknown : unknownKeys) {
                String body = createRawResponse(admin.token(), kind, "Unknown " + unknown,
                        Map.of(unknown, "value"));
                JsonNode error = assertApiError(body, 400, "Unsupported filter key", "filters");
                assertTrue(error.path("fieldErrors").path("filters").asText().contains(unknown),
                        "field error names unknown key " + unknown);
            }
        }

        Map<String, Object> nullValue = new LinkedHashMap<>();
        nullValue.put("search", null);
        assertApiError(createRawResponse(admin.token(), "PILOTS", "Null filter", nullValue),
                400, "Filter values must be strings", "filters");
        for (Object nonString : List.of(7, true, Map.of("nested", "value"), List.of("array"))) {
            Map<String, Object> filters = new LinkedHashMap<>();
            filters.put("search", nonString);
            assertApiError(createRawResponse(admin.token(), "PILOTS", "Bad filter", filters),
                    400, "Filter values must be strings", "filters");
        }
        assertApiError(createRawResponse(admin.token(), "PILOTS", "Bad filters", List.of("value")),
                400, "Filter values must be strings", "filters");

        createView(admin.token(), "PILOTS", "Duplicate View", Map.of());
        assertApiError(createRawResponse(admin.token(), "PILOTS", "  duplicate view  ", Map.of(), 409),
                409, "A saved view with this name already exists");
        createView(admin.token(), "MODELS", "Duplicate View", Map.of());
        createView(pilot.token(), "PILOTS", "Duplicate View", Map.of());

        String missingKind = mockMvc.perform(authenticatedJson(post("/api/saved-views"), admin.token())
                        .content(json(Map.of("name", "Missing kind", "filters", Map.of()))))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        JsonNode missingKindError = MAPPER.readTree(missingKind);
        assertErrorShape(missingKindError, "missing kind error");
        assertEquals(400, missingKindError.path("status").asInt());
        String invalidKind = mockMvc.perform(authenticatedJson(post("/api/saved-views"), admin.token())
                        .content(json(Map.of("kind", "CALENDAR", "name", "Invalid kind", "filters", Map.of()))))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        JsonNode invalidKindError = MAPPER.readTree(invalidKind);
        assertErrorShape(invalidKindError, "invalid kind error");
        assertEquals(400, invalidKindError.path("status").asInt());

        long expectedRows = KINDS.size() + 6;
        assertEquals(expectedRows, savedViewCount());
    }

    @Test
    void deleteRemovesOnlyOwnedViewsWithNoAuditOrBusinessChanges() throws Exception {
        Map<String, List<Map<String, Object>>> businessBefore = businessSnapshot();
        long auditBefore = count("select count(*) from audit_entries");
        long pilotView = createView(pilot.token(), "FLIGHTS", "Pilot flight view",
                Map.of("search", "Owned", "sort", "takeoffAt", "order", "desc"));
        long adminView = createView(admin.token(), "PILOTS", "Admin view", Map.of("search", "Mine"));
        assertEquals(auditBefore, count("select count(*) from audit_entries"),
                "saved-view create writes no audit entry");
        assertEquals(businessBefore, businessSnapshot(),
                "saved-view create changes no business rows");
        assertEquals(1, count("select count(*) from saved_views where id = ?", pilotView),
                "create response is persisted immediately");

        String foreignBody = mockMvc.perform(authenticated(delete("/api/saved-views/{id}", pilotView),
                        admin.token()))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String missingBody = mockMvc.perform(authenticated(delete("/api/saved-views/{id}", 999999L),
                        admin.token()))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        JsonNode foreignError = assertApiError(foreignBody, 404, "Saved view not found");
        JsonNode missingError = assertApiError(missingBody, 404, "Saved view not found");
        assertEquals(missingError.path("message"), foreignError.path("message"));
        assertEquals(missingError.path("fieldErrors"), foreignError.path("fieldErrors"));
        assertEquals(1, count("select count(*) from saved_views where id = ?", pilotView),
                "another user's view is not optimistically removed");

        mockMvc.perform(authenticated(delete("/api/saved-views/{id}", pilotView), pilot.token()))
                .andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from saved_views where id = ?", pilotView),
                "owner delete is persisted immediately");
        assertEquals(1, count("select count(*) from saved_views where id = ?", adminView));
        assertEquals(auditBefore, count("select count(*) from audit_entries"),
                "saved-view delete writes no audit entry");
        assertEquals(businessBefore, businessSnapshot(),
                "saved-view delete changes no business rows");

        long viewerView = createView(viewer.token(), "BATTERIES", "Viewer battery view",
                Map.of("name", "Pack"));
        mockMvc.perform(authenticated(delete("/api/saved-views/{id}", viewerView), viewer.token()))
                .andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from saved_views where id = ?", viewerView));

        String invalidPath = mockMvc.perform(authenticated(delete("/api/saved-views/{id}", "not-a-number"),
                        admin.token()))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertApiError(invalidPath, 400, "Request could not be parsed");
        mockMvc.perform(authenticated(delete("/api/saved-views/{id}", 999999L), admin.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingAUserRemovesSavedViewsThroughDatabaseCascade() throws Exception {
        Account disposable = register("saved-view-disposable");
        createView(disposable.token(), "PILOTS", "Disposable view", Map.of("search", "Cascade"));
        assertEquals(1, count("select count(*) from saved_views where user_id = ?", disposable.userId()));
        mockMvc.perform(authenticated(delete("/api/users/{id}", disposable.userId()), admin.token()))
                .andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from saved_views where user_id = ?", disposable.userId()),
                "deleting the user removes saved views through the database cascade");
    }

    @Test
    void savedViewContractMatchesOpenApiSpecification() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode paths = MAPPER.readTree(document).path("paths");
        assertEquals(Set.of("get", "post"), fields(paths.path("/api/saved-views")), "saved-view collection methods");
        assertEquals(Set.of("delete"), fields(paths.path("/api/saved-views/{id}")), "saved-view item methods");

        JsonNode listOperation = paths.path("/api/saved-views").path("get");
        assertEquals("listSavedViews", listOperation.path("operationId").asText());
        assertEquals(List.of("Saved views"), texts(listOperation.path("tags")));
        assertEquals("List my saved views", listOperation.path("summary").asText());
        assertEquals(LIST_DESCRIPTION, listOperation.path("description").asText());
        List<Map<String, Object>> listParameters = JsonPath.read(document,
                "$.paths['/api/saved-views'].get.parameters");
        assertEquals(List.of("kind", "page", "size"),
                listParameters.stream().map(parameter -> parameter.get("name")).toList());
        Map<String, Object> kindParameter = listParameters.get(0);
        assertEquals("query", kindParameter.get("in"));
        assertEquals(false, kindParameter.get("required"));
        assertEquals(Map.of("type", "string", "enum", KINDS), kindParameter.get("schema"));
        Map<String, Object> pageParameter = listParameters.get(1);
        assertEquals("query", pageParameter.get("in"));
        assertEquals(false, pageParameter.get("required"));
        assertEquals("integer", ((Map<?, ?>) pageParameter.get("schema")).get("type"));
        assertEquals("int32", ((Map<?, ?>) pageParameter.get("schema")).get("format"));
        assertEquals(0, ((Number) ((Map<?, ?>) pageParameter.get("schema")).get("default")).intValue());
        assertEquals(0, ((Number) ((Map<?, ?>) pageParameter.get("schema")).get("minimum")).intValue());
        Map<String, Object> sizeParameter = listParameters.get(2);
        assertEquals("integer", ((Map<?, ?>) sizeParameter.get("schema")).get("type"));
        assertEquals("int32", ((Map<?, ?>) sizeParameter.get("schema")).get("format"));
        assertEquals(20, ((Number) ((Map<?, ?>) sizeParameter.get("schema")).get("default")).intValue());
        assertEquals(1, ((Number) ((Map<?, ?>) sizeParameter.get("schema")).get("minimum")).intValue());
        assertEquals(100, ((Number) ((Map<?, ?>) sizeParameter.get("schema")).get("maximum")).intValue());
        assertEquals(Set.of("200", "400", "401"), fields(listOperation.path("responses")));
        assertEquals("#/components/schemas/PageResponseSavedViewResponse",
                listOperation.path("responses").path("200").path("content").path("application/json")
                        .path("schema").path("$ref").asText());
        for (String status : List.of("400", "401")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    listOperation.path("responses").path(status).path("content").path("application/json")
                            .path("schema").path("$ref").asText());
        }
        assertFalse(listOperation.path("responses").has("403"));
        assertFalse(listOperation.path("responses").has("404"));
        assertFalse(listOperation.path("responses").has("409"));

        JsonNode createOperation = paths.path("/api/saved-views").path("post");
        assertEquals("createSavedView", createOperation.path("operationId").asText());
        assertEquals(List.of("Saved views"), texts(createOperation.path("tags")));
        assertEquals("Create a saved view", createOperation.path("summary").asText());
        assertEquals(CREATE_DESCRIPTION, createOperation.path("description").asText());
        assertTrue(createOperation.path("requestBody").path("required").asBoolean());
        assertEquals("#/components/schemas/SavedViewRequest",
                createOperation.path("requestBody").path("content").path("application/json").path("schema")
                        .path("$ref").asText());
        assertEquals(Set.of("201", "400", "401", "409"), fields(createOperation.path("responses")));
        assertEquals("#/components/schemas/SavedViewResponse",
                createOperation.path("responses").path("201").path("content").path("application/json")
                        .path("schema").path("$ref").asText());
        for (String status : List.of("400", "401", "409")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    createOperation.path("responses").path(status).path("content").path("application/json")
                            .path("schema").path("$ref").asText());
        }
        assertFalse(createOperation.path("responses").has("403"));
        assertFalse(createOperation.path("responses").has("404"));

        JsonNode deleteOperation = paths.path("/api/saved-views/{id}").path("delete");
        assertEquals("deleteSavedView", deleteOperation.path("operationId").asText());
        assertEquals(List.of("Saved views"), texts(deleteOperation.path("tags")));
        assertEquals("Delete a saved view", deleteOperation.path("summary").asText());
        assertEquals(DELETE_DESCRIPTION, deleteOperation.path("description").asText());
        assertEquals(Set.of("204", "400", "401", "404"), fields(deleteOperation.path("responses")));
        assertFalse(deleteOperation.path("responses").path("204").has("content"));
        for (String status : List.of("400", "401", "404")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    deleteOperation.path("responses").path(status).path("content").path("application/json")
                            .path("schema").path("$ref").asText());
        }
        assertFalse(deleteOperation.path("responses").has("403"));
        assertFalse(deleteOperation.path("responses").has("409"));
        List<Map<String, Object>> deleteParameters = JsonPath.read(document,
                "$.paths['/api/saved-views/{id}'].delete.parameters");
        assertEquals(1, deleteParameters.size());
        assertEquals("id", deleteParameters.get(0).get("name"));
        assertEquals("path", deleteParameters.get(0).get("in"));
        assertEquals(true, deleteParameters.get(0).get("required"));
        assertEquals(Map.of("type", "integer", "format", "int64"), deleteParameters.get(0).get("schema"));

        JsonNode schemas = MAPPER.readTree(document).path("components").path("schemas");
        JsonNode responseSchema = schemas.path("SavedViewResponse");
        assertEquals(Set.of("id", "kind", "name", "filters"), fields(responseSchema.path("properties")));
        assertEquals(RESPONSE_PROPERTIES, Set.copyOf(texts(responseSchema.path("required"))));
        assertEquals("integer", responseSchema.path("properties").path("id").path("type").asText());
        assertEquals("int64", responseSchema.path("properties").path("id").path("format").asText());
        assertEquals("Numeric identifier of this saved view.",
                responseSchema.path("properties").path("id").path("description").asText());
        assertEquals(Set.of("type", "description", "enum"),
                fields(responseSchema.path("properties").path("kind")));
        assertEquals("string", responseSchema.path("properties").path("kind").path("type").asText());
        assertEquals(KINDS, texts(responseSchema.path("properties").path("kind").path("enum")));
        assertEquals("View type this saved filter set applies to.",
                responseSchema.path("properties").path("kind").path("description").asText());
        assertEquals("string", responseSchema.path("properties").path("name").path("type").asText());
        assertEquals("Trimmed saved-view name.",
                responseSchema.path("properties").path("name").path("description").asText());
        assertEquals("object", responseSchema.path("properties").path("filters").path("type").asText());
        assertEquals(Map.of("type", "string"),
                MAPPER.convertValue(responseSchema.path("properties").path("filters").path("additionalProperties"),
                        Map.class));
        assertEquals(RESPONSE_FILTERS_DESCRIPTION,
                responseSchema.path("properties").path("filters").path("description").asText());

        JsonNode requestSchema = schemas.path("SavedViewRequest");
        assertEquals(Set.of("kind", "name", "filters"), fields(requestSchema.path("properties")));
        assertEquals(Set.of("kind", "name", "filters"), Set.copyOf(texts(requestSchema.path("required"))));
        assertEquals(KINDS, texts(requestSchema.path("properties").path("kind").path("enum")));
        assertEquals("View type this saved filter set applies to.",
                requestSchema.path("properties").path("kind").path("description").asText());
        assertEquals("string", requestSchema.path("properties").path("name").path("type").asText());
        JsonNode nameMinLength = requestSchema.path("properties").path("name").path("minLength");
        JsonNode nameMaxLength = requestSchema.path("properties").path("name").path("maxLength");
        assertTrue(nameMinLength.isIntegralNumber(), "request name minLength integral number");
        assertTrue(nameMaxLength.isIntegralNumber(), "request name maxLength integral number");
        assertEquals(1, nameMinLength.asInt());
        assertEquals(80, nameMaxLength.asInt());
        assertEquals("Trimmed saved-view name.",
                requestSchema.path("properties").path("name").path("description").asText());
        assertEquals("object", requestSchema.path("properties").path("filters").path("type").asText());
        assertEquals(Map.of("type", "string"),
                MAPPER.convertValue(requestSchema.path("properties").path("filters").path("additionalProperties"),
                        Map.class));
        assertEquals(REQUEST_FILTERS_DESCRIPTION,
                requestSchema.path("properties").path("filters").path("description").asText());
        assertEquals(RESPONSE_PROPERTIES, Set.copyOf(texts(responseSchema.path("required"))));

        JsonNode pagedSchema = schemas.path("PageResponseSavedViewResponse");
        assertEquals(PAGE_PROPERTIES, fields(pagedSchema.path("properties")));
        assertEquals(PAGE_PROPERTIES, Set.copyOf(texts(pagedSchema.path("required"))));
        assertEquals("#/components/schemas/SavedViewResponse",
                pagedSchema.path("properties").path("content").path("items").path("$ref").asText());
    }

    private JsonNode list(String token, Map<String, String> query) throws Exception {
        MockHttpServletRequestBuilder request = authenticated(get("/api/saved-views"), token);
        for (Map.Entry<String, String> entry : query.entrySet()) {
            request = request.param(entry.getKey(), entry.getValue());
        }
        String body = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode page = MAPPER.readTree(body);
        assertPageShape(page, "GET /api/saved-views " + query);
        return page;
    }

    private List<Long> ids(JsonNode page) {
        assertPageShape(page, "saved-view page");
        List<Long> ids = new ArrayList<>();
        for (JsonNode row : page.path("content")) {
            ids.add(row.path("id").asLong());
        }
        return ids;
    }

    private long createView(String token, String kind, String name, Map<String, ?> filters) throws Exception {
        JsonNode saved = MAPPER.readTree(createResponse(token, kind, name, filters));
        assertSavedViewShape(saved, "created " + kind + " view");
        return saved.path("id").asLong();
    }

    private String createResponse(String token, String kind, String name, Map<String, ?> filters) throws Exception {
        return mockMvc.perform(authenticatedJson(post("/api/saved-views"), token)
                        .content(json(Map.of("kind", kind, "name", name, "filters", filters))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private String createRawResponse(String token, String kind, String name, Object filters) throws Exception {
        return createRawResponse(token, kind, name, filters, 400);
    }

    private String createRawResponse(String token, String kind, String name, Object filters, int expectedStatus)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("kind", kind);
        body.put("name", name);
        body.put("filters", filters);
        return mockMvc.perform(authenticatedJson(post("/api/saved-views"), token).content(json(body)))
                .andExpect(status().is(expectedStatus)).andReturn().getResponse().getContentAsString();
    }

    private JsonNode assertApiError(String body, int expectedStatus, String expectedMessage) throws Exception {
        JsonNode error = MAPPER.readTree(body);
        assertErrorShape(error, "saved-view error");
        assertEquals(expectedStatus, error.path("status").asInt());
        assertEquals(expectedMessage, error.path("message").asText());
        return error;
    }

    private void assertPageShape(JsonNode page, String label) {
        assertTrue(page.isObject(), label + " page object");
        assertEquals(PAGE_PROPERTIES, propertyNames(page), label + " page properties");
        assertTrue(page.path("content").isArray(), label + " content array");
        for (JsonNode row : page.path("content")) {
            assertSavedViewShape(row, label + " content row");
        }
        assertTrue(page.path("page").isIntegralNumber(), label + " page integral number");
        assertTrue(page.path("size").isIntegralNumber(), label + " size integral number");
        assertTrue(page.path("totalElements").isIntegralNumber(), label + " totalElements integral number");
        assertTrue(page.path("totalPages").isIntegralNumber(), label + " totalPages integral number");
    }

    private void assertSavedViewShape(JsonNode saved, String label) {
        assertTrue(saved.isObject(), label + " object");
        assertEquals(RESPONSE_PROPERTIES, propertyNames(saved), label + " properties");
        assertTrue(saved.path("id").isIntegralNumber(), label + " id integral number");
        assertTrue(saved.path("kind").isTextual(), label + " kind text");
        assertTrue(saved.path("name").isTextual(), label + " name text");
        assertTrue(saved.path("filters").isObject(), label + " filters object");
        for (Map.Entry<String, JsonNode> entry : saved.path("filters").properties()) {
            assertTrue(entry.getValue().isTextual(), label + " filter value text for " + entry.getKey());
        }
    }

    private void assertErrorShape(JsonNode error, String label) {
        assertTrue(error.isObject(), label + " object");
        assertEquals(ERROR_PROPERTIES, propertyNames(error), label + " properties");
        assertTrue(error.path("status").isIntegralNumber(), label + " status integral number");
        assertTrue(error.path("message").isTextual(), label + " message text");
        assertTrue(error.path("fieldErrors").isObject(), label + " fieldErrors object");
        for (Map.Entry<String, JsonNode> entry : error.path("fieldErrors").properties()) {
            assertTrue(entry.getValue().isTextual(), label + " field error text for " + entry.getKey());
        }
    }

    private JsonNode assertApiError(String body, int expectedStatus, String expectedMessage, String field)
            throws Exception {
        JsonNode error = assertApiError(body, expectedStatus, expectedMessage);
        assertEquals(1, error.path("fieldErrors").size());
        assertTrue(error.path("fieldErrors").has(field));
        assertFalse(error.path("fieldErrors").path(field).asText().isBlank());
        return error;
    }

    private Set<String> propertyNames(JsonNode node) {
        Set<String> names = new LinkedHashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private Set<String> fields(JsonNode node) {
        return propertyNames(node);
    }

    private List<String> texts(JsonNode array) {
        assertTrue(array.isArray(), "expected a JSON array");
        List<String> values = new ArrayList<>();
        array.forEach(item -> {
            assertTrue(item.isTextual(), "expected a JSON text array member");
            values.add(item.asText());
        });
        return values;
    }

    private Map<String, String> map(JsonNode node) {
        assertTrue(node.isObject(), "expected a JSON object");
        Map<String, String> values = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : node.properties()) {
            assertTrue(entry.getValue().isTextual(), "expected a JSON text value for " + entry.getKey());
            values.put(entry.getKey(), entry.getValue().asText());
        }
        return values;
    }

    private Map<String, List<Map<String, Object>>> businessSnapshot() {
        Map<String, List<Map<String, Object>>> snapshot = new LinkedHashMap<>();
        for (String table : List.of("pilots", "models", "airfields", "flights", "batteries", "charges",
                "comments", "audit_entries", "attachments", "maintenance_entries", "model_images", "pilot_images")) {
            snapshot.put(table, jdbcTemplate.queryForList("select * from " + table + " order by id"));
        }
        return snapshot;
    }

    private long savedViewCount() {
        return count("select count(*) from saved_views");
    }

    private long count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Long.class, args);
    }

    private Account register(String username) throws Exception {
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", username, "username", username,
                                "email", username + "@example.org", "password", PASSWORD))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        JsonNode body = MAPPER.readTree(response);
        return new Account(username, body.path("userId").asLong(), login(username, PASSWORD));
    }

    private String login(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private long userId(String token) throws Exception {
        String response = mockMvc.perform(authenticated(get("/api/users"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (JsonNode user : MAPPER.readTree(response).path("content")) {
            if (user.path("username").asText().equals("saved-view-admin")) {
                return user.path("id").asLong();
            }
        }
        throw new AssertionError("Bootstrap administrator account was not listed.");
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token);
    }

    private MockHttpServletRequestBuilder authenticatedJson(MockHttpServletRequestBuilder request, String token) {
        return authenticated(request, token).contentType(MediaType.APPLICATION_JSON);
    }

    private String json(Object body) throws Exception {
        return MAPPER.writeValueAsString(body);
    }

    private record Account(String username, long userId, String token) {
    }
}
