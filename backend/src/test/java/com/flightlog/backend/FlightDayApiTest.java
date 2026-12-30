package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-flight-days;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FlightDayApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "StrongTestPassword123!";
    private static final String PATH = "/api/flight-days";
    private static final String PARSE_ERROR = "Request could not be parsed";
    private static final String RANGE_ERROR = "fromDate must not be after toDate";
    private static final String PAGE_ERROR = "page must be non-negative and size must be between 1 and 100";
    private static final String OPERATION_SUMMARY =
            "List flying-day summaries grouped by UTC takeoff date and airfield";
    private static final String OPERATION_DESCRIPTION = "Returns one paginated page of flying-day summaries for "
            + "the matching flights. Flights group by their UTC takeoff date and each airfield the caller can read; "
            + "matching flights at airfields the caller cannot read combine into one hidden group per UTC date with "
            + "null airfield identity. All authenticated roles can read it, and it writes no row or audit entry.";
    private static final String DATE_DESCRIPTION =
            "UTC takeoff date shared by every flight in this flying-day group.";
    private static final String AIRFIELD_ID_DESCRIPTION = "Readable airfield ID for this flying-day group; null "
            + "only for the combined hidden-airfield group on the same UTC date.";
    private static final String AIRFIELD_NAME_DESCRIPTION = "Readable airfield name for this flying-day group; "
            + "null only for the combined hidden-airfield group on the same UTC date.";
    private static final String FLIGHT_COUNT_DESCRIPTION = "Number of matching flights in this UTC date and "
            + "airfield group; each flight counts once regardless of batteries or takeoff/landing count, and the "
            + "value is never 0 because a day without matching flights has no group.";
    private static final String DURATION_DESCRIPTION = "Sum of durationSeconds in seconds for matching flights "
            + "in this UTC date and airfield group; each flight counts once regardless of batteries or "
            + "takeoff/landing count, and the value is never 0 because every group has at least one flight.";
    private static final String FIRST_TAKEOFF_DESCRIPTION = "Earliest takeoffAt instant in UTC among the matching "
            + "flights in this UTC date and airfield group; every group has at least one flight.";
    private static final String LAST_LANDING_DESCRIPTION = "Latest takeoffAt plus durationSeconds instant in UTC "
            + "among the matching flights in this UTC date and airfield group; every group has at least one flight.";
    private static final List<FlightRow> FLIGHT_ROWS = List.of(
            row(0, 0, 0, "2026-02-10T08:00:00Z", 3600, 2, 0, 1),
            row(1, 1, 0, "2026-02-10T12:00:00Z", 1800, 1),
            row(0, 2, 2, "2026-02-10T09:00:00Z", 600, 1, 0),
            row(1, 1, 3, "2026-02-10T09:30:00Z", 300, 3, 2),
            row(0, 2, 4, "2026-02-10T10:00:00Z", 1200, 1, 1),
            row(0, 2, 1, "2026-02-10T11:00:00Z", 900, 1),
            row(1, 1, 5, "2026-02-10T13:00:00Z", 100, 2),
            row(0, 0, 0, "2026-02-09T23:30:00Z", 3600, 1, 0),
            row(2, 3, 2, "2026-02-09T01:00:00Z", 1800, 1),
            row(2, 3, 3, "2026-02-08T23:59:59.999999Z", 1, 1),
            row(2, 3, 0, "2026-02-08T00:00:00Z", 59, 1),
            row(1, 1, 1, "2026-02-07T10:00:00Z", 500, 1),
            row(1, 1, 5, "2026-02-07T11:00:00Z", 700, 1),
            row(0, 0, 2, "2026-02-06T10:00:00Z", 100, 1, 0));
    private static final Map<String, Set<Integer>> HIDDEN_AIRFIELDS = Map.of(
            "ADMIN", Set.of(),
            "PILOT", Set.of(1, 5),
            "VIEWER", Set.of(1, 4, 5));
    private static final String[] AIRFIELD_NAMES = {"FlightDay Bravo Field", "FlightDay Hidden Owner Field",
        "FlightDay Alpha Field", "flightday alpha field", "FlightDay Shared Field",
        "FlightDay Tie Hidden Field"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String adminToken;
    private String pilotToken;
    private String viewerToken;
    private final long[] pilotIds = new long[4];
    private final long[] modelIds = new long[4];
    private final long[] airfieldIds = new long[6];
    private final long[] batteryIds = new long[3];
    private final long[] flightIds = new long[FLIGHT_ROWS.size()];

    @BeforeAll
    void createSyntheticFixture() throws Exception {
        adminToken = loginAdmin();
        Account pilotAccount = createAccount("flightdays-pilot");
        Account viewerAccount = createAccount("flightdays-viewer");
        role(adminToken, pilotAccount.userId(), "PILOT");
        role(adminToken, viewerAccount.userId(), "VIEWER");
        pilotToken = login(pilotAccount.username(), PASSWORD);
        viewerToken = login(viewerAccount.username(), PASSWORD);
        pilotIds[0] = createPilot(adminToken, "FlightDay Alpha Pilot");
        pilotIds[1] = createPilot(adminToken, "FlightDay Bravo Owner");
        pilotIds[2] = createPilot(adminToken, "FlightDay Charlie Pilot");
        pilotIds[3] = createPilot(adminToken, "FlightDay Delta Pilot");
        addManager(adminToken, pilotIds[0], pilotAccount.userId());
        addManager(adminToken, pilotIds[3], pilotAccount.userId());
        modelIds[0] = createModel(adminToken, pilotIds[0], "FlightDay Alpha Model");
        modelIds[1] = createModel(adminToken, pilotIds[1], "FlightDay Bravo Model");
        modelIds[2] = createModel(adminToken, pilotIds[0], "FlightDay Charlie Model");
        modelIds[3] = createModel(adminToken, pilotIds[2], "FlightDay Delta Model");
        airfieldIds[0] = createAirfield(adminToken, AIRFIELD_NAMES[0], 48.1, 15.1, null, "PUBLIC");
        airfieldIds[1] = createAirfield(adminToken, AIRFIELD_NAMES[1], 48.2, 15.2, pilotIds[1], "PRIVATE");
        airfieldIds[2] = createAirfield(adminToken, AIRFIELD_NAMES[2], 48.3, 15.3, null, "PUBLIC");
        airfieldIds[3] = createAirfield(adminToken, AIRFIELD_NAMES[3], 48.4, 15.4, null, "PUBLIC");
        airfieldIds[4] = createAirfield(adminToken, AIRFIELD_NAMES[4], 48.5, 15.5, pilotIds[1], "PRIVATE");
        shareAirfield(adminToken, airfieldIds[4], pilotIds[0]);
        airfieldIds[5] = createAirfield(adminToken, AIRFIELD_NAMES[5], 48.6, 15.6, pilotIds[1], "PRIVATE");
        batteryIds[0] = createBattery(adminToken, pilotIds[0], "FlightDay Pack One");
        batteryIds[1] = createBattery(adminToken, pilotIds[0], "FlightDay Pack Two");
        batteryIds[2] = createBattery(adminToken, pilotIds[1], "FlightDay Pack Three");
        for (int index = 0; index < FLIGHT_ROWS.size(); index++) {
            FlightRow row = FLIGHT_ROWS.get(index);
            List<Long> batteries = new ArrayList<>();
            for (int battery : row.batteries()) {
                batteries.add(batteryIds[battery]);
            }
            flightIds[index] = createFlight(adminToken, pilotIds[row.pilot()], airfieldIds[row.airfield()],
                    modelIds[row.model()], batteries, row.takeoffAt(), row.duration(), row.count());
        }
    }

    @Test
    void groupsFlightsForEveryRoleAndWritesNoRowOrAudit() throws Exception {
        String flightsBefore = listBody(adminToken, "/api/flights?size=100");
        String pilotsBefore = listBody(adminToken, "/api/pilots?size=100");
        String auditBefore = listBody(adminToken, "/api/flights/" + flightIds[0] + "/audit?size=100");
        long flightRowsBefore = jdbcTemplate.queryForObject("select count(*) from flights", Long.class);
        long auditRowsBefore = jdbcTemplate.queryForObject("select count(*) from audit_entries", Long.class);
        Map<String, String> tokens = Map.of("ADMIN", adminToken, "PILOT", pilotToken, "VIEWER", viewerToken);
        for (String role : List.of("ADMIN", "PILOT", "VIEWER")) {
            JsonNode response = pageOk(tokens.get(role), Map.of());
            assertCompletePage(response, expectedGroups(FLIGHT_ROWS, HIDDEN_AIRFIELDS.get(role)), 0, 20,
                    role + " unfiltered");
        }

        JsonNode admin = pageOk(adminToken, Map.of());
        assertEquals(13, admin.path("totalElements").intValue(), "ADMIN group count");
        assertEquals(1, admin.path("totalPages").intValue(), "ADMIN default page count");
        JsonNode first = admin.path("content").path(0);
        assertEquals("2026-02-10", first.path("date").asText(), "first group date");
        assertEquals(airfieldIds[2], first.path("airfieldId").longValue(), "first readable airfield tie ID");
        assertEquals(AIRFIELD_NAMES[2], first.path("airfieldName").asText(), "first readable airfield name");
        assertEquals(1, first.path("flightCount").longValue(), "first group flight count");
        assertEquals(600, first.path("totalDurationSeconds").longValue(), "first group duration");
        assertEquals(Instant.parse("2026-02-10T09:00:00Z"), Instant.parse(first.path("firstTakeoffAt").asText()),
                "first group first takeoff");
        assertEquals(Instant.parse("2026-02-10T09:10:00Z"), Instant.parse(first.path("lastLandingAt").asText()),
                "first group last landing");

        JsonNode viewer = pageOk(viewerToken, Map.of());
        JsonNode viewerHidden = findGroup(viewer, "2026-02-10", null, null);
        assertEquals(3, viewerHidden.path("flightCount").longValue(), "VIEWER hidden count");
        assertEquals(2200, viewerHidden.path("totalDurationSeconds").longValue(), "VIEWER hidden duration");
        assertEquals(Instant.parse("2026-02-10T10:00:00Z"),
                Instant.parse(viewerHidden.path("firstTakeoffAt").asText()), "VIEWER hidden first takeoff");
        assertEquals(Instant.parse("2026-02-10T13:01:40Z"),
                Instant.parse(viewerHidden.path("lastLandingAt").asText()), "VIEWER hidden last landing");
        JsonNode pilotHidden = findGroup(pageOk(pilotToken, Map.of()), "2026-02-10", null, null);
        assertEquals(2, pilotHidden.path("flightCount").longValue(), "PILOT hidden count");
        assertEquals(1000, pilotHidden.path("totalDurationSeconds").longValue(), "PILOT hidden duration");

        Map<String, String> publicRange = Map.of("fromDate", "2026-02-08", "toDate", "2026-02-09");
        JsonNode adminRange = pageOk(adminToken, publicRange);
        assertEquals(adminRange, pageOk(pilotToken, publicRange), "PILOT public range parity");
        assertEquals(adminRange, pageOk(viewerToken, publicRange), "VIEWER public range parity");

        mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        String unauthenticated = mockMvc.perform(get(PATH)).andReturn().getResponse().getContentAsString();
        assertApiError(tree(unauthenticated), 401, "Authentication required");

        for (String role : List.of("ADMIN", "PILOT", "VIEWER")) {
            JsonNode zero = pageOk(tokens.get(role), Map.of("fromDate", "2030-01-01"));
            assertCompletePage(zero, List.of(), 0, 20, role + " zero months");
        }

        assertEquals(flightsBefore, listBody(adminToken, "/api/flights?size=100"), "flights unchanged");
        assertEquals(pilotsBefore, listBody(adminToken, "/api/pilots?size=100"), "pilots unchanged");
        assertEquals(auditBefore, listBody(adminToken, "/api/flights/" + flightIds[0] + "/audit?size=100"),
                "flight audit unchanged");
        assertEquals(flightRowsBefore, jdbcTemplate.queryForObject("select count(*) from flights", Long.class),
                "no flight row written");
        assertEquals(auditRowsBefore, jdbcTemplate.queryForObject("select count(*) from audit_entries", Long.class),
                "no audit row written");
    }

    @Test
    void filtersCombineWithAndApplyDateBoundsAndPaginationCutsGroups() throws Exception {
        assertFilter(Map.of("pilotId", String.valueOf(pilotIds[0])), subset(0, null, null, null, null, null));
        assertFilter(Map.of("modelId", String.valueOf(modelIds[2])), subset(null, 2, null, null, null, null));
        assertFilter(Map.of("airfieldId", String.valueOf(airfieldIds[0])),
                subset(null, null, 0, null, null, null));
        assertFilter(Map.of("batteryId", String.valueOf(batteryIds[0])),
                subset(null, null, null, 0, null, null));
        assertFilter(Map.of("batteryId", String.valueOf(batteryIds[2])),
                subset(null, null, null, 2, null, null));

        Map<String, String> allFilters = new LinkedHashMap<>();
        allFilters.put("pilotId", String.valueOf(pilotIds[0]));
        allFilters.put("modelId", String.valueOf(modelIds[0]));
        allFilters.put("airfieldId", String.valueOf(airfieldIds[0]));
        allFilters.put("batteryId", String.valueOf(batteryIds[0]));
        allFilters.put("fromDate", "2026-02-09");
        allFilters.put("toDate", "2026-02-10");
        assertFilter(allFilters, subset(0, 0, 0, 0, "2026-02-09", "2026-02-10"));

        assertFilter(Map.of("fromDate", "2026-02-09", "toDate", "2026-02-09"),
                subset(null, null, null, null, "2026-02-09", "2026-02-09"));
        assertFilter(Map.of("fromDate", "2026-02-08", "toDate", "2026-02-08"),
                subset(null, null, null, null, "2026-02-08", "2026-02-08"));
        assertFilter(Map.of("fromDate", "2026-02-07"), subset(null, null, null, null, "2026-02-07", null));
        assertFilter(Map.of("toDate", "2026-02-06"), subset(null, null, null, null, null, "2026-02-06"));

        Map<String, String> blank = new LinkedHashMap<>();
        for (String name : List.of("pilotId", "modelId", "airfieldId", "batteryId", "fromDate", "toDate")) {
            blank.put(name, " ");
        }
        assertEquals(pageOk(adminToken, Map.of()), pageOk(adminToken, blank), "blank query values apply no filter");

        JsonNode crossedMidnight = pageOk(adminToken,
                Map.of("fromDate", "2026-02-09", "toDate", "2026-02-09"));
        JsonNode crossingGroup = findGroup(crossedMidnight, "2026-02-09", airfieldIds[0], AIRFIELD_NAMES[0]);
        assertEquals(Instant.parse("2026-02-09T23:30:00Z"),
                Instant.parse(crossingGroup.path("firstTakeoffAt").asText()), "midnight crossing takeoff");
        assertEquals(Instant.parse("2026-02-10T00:30:00Z"),
                Instant.parse(crossingGroup.path("lastLandingAt").asText()), "midnight crossing last landing");
        JsonNode microGroup = findGroup(pageOk(adminToken,
                Map.of("fromDate", "2026-02-08", "toDate", "2026-02-08")), "2026-02-08", airfieldIds[3],
                AIRFIELD_NAMES[3]);
        assertEquals(Instant.parse("2026-02-08T23:59:59.999999Z"),
                Instant.parse(microGroup.path("firstTakeoffAt").asText()), "last microsecond takeoff");
        assertEquals(Instant.parse("2026-02-09T00:00:00.999999Z"),
                Instant.parse(microGroup.path("lastLandingAt").asText()), "last microsecond landing");

        List<ExpectedGroup> expected = expectedGroups(FLIGHT_ROWS, HIDDEN_AIRFIELDS.get("ADMIN"));
        JsonNode firstPage = pageOk(adminToken, Map.of("page", "0", "size", "2"));
        assertCompletePage(firstPage, expected, 0, 2, "first page of two groups");
        JsonNode secondPage = pageOk(adminToken, Map.of("page", "1", "size", "2"));
        assertCompletePage(secondPage, expected, 1, 2, "second page of two groups");
        assertEquals(2, secondPage.path("content").path(0).path("flightCount").longValue(),
                "multi-flight group is one page item");
        assertEquals(13, firstPage.path("totalElements").longValue(), "pagination counts groups");
        assertEquals(7, firstPage.path("totalPages").longValue(), "pagination total pages");
        JsonNode beyond = pageOk(adminToken, Map.of("page", "9", "size", "2"));
        assertCompletePage(beyond, expected, 9, 2, "page beyond last group");
    }

    @Test
    void hiddenGroupsCombineUnreadableAirfieldsWithoutLeakingIdentity() throws Exception {
        Map<String, String> tokens = Map.of("ADMIN", adminToken, "PILOT", pilotToken, "VIEWER", viewerToken);
        for (String role : List.of("PILOT", "VIEWER")) {
            Set<Integer> hidden = HIDDEN_AIRFIELDS.get(role);
            String body = pageRaw(tokens.get(role), Map.of());
            JsonNode response = tree(body);
            assertCompletePage(response, expectedGroups(FLIGHT_ROWS, hidden), 0, 20, role + " hidden groups");
            assertNoHiddenIdentity(response, hidden, role + " hidden identity");
            for (String name : AIRFIELD_NAMES) {
                if (hidden.contains(indexOfAirfield(name))) {
                    assertFalse(body.contains(name), role + " body must not leak " + name);
                }
            }
            for (String coordinate : List.of("48.2", "15.2", "48.5", "15.5", "48.6", "15.6")) {
                assertFalse(body.contains(coordinate), role + " body must not leak coordinate " + coordinate);
            }
            assertFalse(body.contains("\"airfieldId\":null,\"airfieldName\":\"")
                    && body.contains(AIRFIELD_NAMES[1]), role + " hidden group fields");
        }

        JsonNode adminPrivate = pageOk(adminToken, Map.of("airfieldId", String.valueOf(airfieldIds[1])));
        assertCompletePage(adminPrivate, expectedGroups(subset(null, null, 1, null, null, null), Set.of()),
                0, 20, "ADMIN private airfield filter");
        JsonNode adminUnknown = pageOk(adminToken, Map.of("airfieldId", "999999"));
        assertCompletePage(adminUnknown, List.of(), 0, 20, "ADMIN unknown airfield filter");
        for (String role : List.of("PILOT", "VIEWER")) {
            String token = tokens.get(role);
            JsonNode unknown = pageOk(token, Map.of("airfieldId", "999999"));
            JsonNode unreadable = pageOk(token, Map.of("airfieldId", String.valueOf(airfieldIds[1])));
            assertCompletePage(unknown, List.of(), 0, 20, role + " unknown airfield filter");
            assertCompletePage(unreadable, List.of(), 0, 20, role + " unreadable airfield filter");
            assertEquals(unknown, unreadable, role + " unreadable filter matches unknown shape");
        }
        JsonNode viewerShared = pageOk(viewerToken, Map.of("airfieldId", String.valueOf(airfieldIds[4])));
        assertCompletePage(viewerShared, List.of(), 0, 20, "VIEWER unreadable shared airfield filter");
        JsonNode pilotShared = pageOk(pilotToken, Map.of("airfieldId", String.valueOf(airfieldIds[4])));
        assertCompletePage(pilotShared, expectedGroups(subset(null, null, 4, null, null, null), Set.of()),
                0, 20, "PILOT shared airfield filter");
    }

    @Test
    void invalidParametersReturnTheStandardErrors() throws Exception {
        assertBadRequest(Map.of("fromDate", "2026-02-10", "toDate", "2026-02-09"), RANGE_ERROR);
        for (Map<String, String> invalid : List.of(
                Map.of("pilotId", "abc"), Map.of("modelId", "12.5"), Map.of("airfieldId", "x"),
                Map.of("batteryId", "1x"), Map.of("fromDate", "2026-02-30"), Map.of("toDate", "not-a-date"))) {
            assertBadRequest(invalid, PARSE_ERROR);
        }
        for (Map<String, String> invalid : List.of(Map.of("page", "abc"), Map.of("size", "abc"))) {
            assertBadRequest(invalid, "Request validation failed");
        }
        for (Map<String, String> invalid : List.of(
                Map.of("page", "-1"), Map.of("size", "0"), Map.of("size", "101"))) {
            assertBadRequest(invalid, PAGE_ERROR);
        }
    }

    @Test
    void openApiContractDescribesFlightDaysEndpointAndSchemaExactly() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode operation = tree(document).path("paths").path(PATH).path("get");
        assertTrue(operation.isObject(), "GET /api/flight-days must exist");
        assertEquals("listFlightDays", operation.path("operationId").asText(), "operationId");
        assertEquals(List.of("Flights"), textValues(operation.path("tags")), "operation tags");
        assertEquals(OPERATION_SUMMARY, operation.path("summary").asText(), "summary");
        assertEquals(OPERATION_DESCRIPTION, operation.path("description").asText(), "description");
        assertTrue(operation.path("security").isArray(), "security must be an array");
        assertEquals(1, operation.path("security").size(), "security requirement count");
        assertTrue(operation.path("security").path(0).has("bearerAuth"), "bearer security");

        Map<String, JsonNode> parameters = new LinkedHashMap<>();
        List<String> parameterNames = new ArrayList<>();
        for (JsonNode parameter : operation.path("parameters")) {
            String name = parameter.path("name").asText();
            parameterNames.add(name);
            parameters.put(name, parameter);
        }
        List<String> expectedNames = List.of("pilotId", "modelId", "airfieldId", "batteryId", "fromDate",
                "toDate", "page", "size");
        assertEquals(expectedNames, parameterNames, "exact query parameter inventory");
        for (String name : expectedNames) {
            JsonNode parameter = parameters.get(name);
            assertEquals("query", parameter.path("in").asText(), name + " location");
            assertTrue(parameter.path("required").isBoolean(), name + " explicit required boolean");
            assertFalse(parameter.path("required").booleanValue(), name + " required");
            JsonNode schema = parameter.path("schema");
            if (name.endsWith("Id")) {
                assertEquals("integer", schema.path("type").asText(), name + " type");
                assertEquals("int64", schema.path("format").asText(), name + " format");
            } else if (name.equals("fromDate") || name.equals("toDate")) {
                assertEquals("string", schema.path("type").asText(), name + " type");
                assertEquals("date", schema.path("format").asText(), name + " format");
            } else {
                assertEquals("integer", schema.path("type").asText(), name + " type");
                assertEquals("int32", schema.path("format").asText(), name + " format");
                assertEquals(name.equals("page") ? 0 : 20, schema.path("default").intValue(), name + " default");
                assertEquals(name.equals("page") ? 0 : 1, schema.path("minimum").intValue(), name + " minimum");
                if (name.equals("size")) {
                    assertEquals(100, schema.path("maximum").intValue(), "size maximum");
                } else {
                    assertFalse(schema.has("maximum"), "page has no maximum");
                }
            }
            assertTrue(parameter.path("description").isTextual()
                    && !parameter.path("description").asText().isBlank(), name + " description");
        }
        assertEquals("Optional pilot ID filter. Missing or blank applies no filter; an unknown numeric ID returns "
                        + "an empty page; non-numeric text returns 400.",
                parameters.get("pilotId").path("description").asText(), "pilotId description");
        assertEquals("Optional airfield ID filter. Missing or blank applies no filter; an unknown ID or an "
                        + "airfield the caller cannot read returns an empty page; non-numeric text returns 400.",
                parameters.get("airfieldId").path("description").asText(), "airfieldId description");
        assertEquals("Optional inclusive UTC start date in YYYY-MM-DD format. Missing or blank applies no filter; "
                        + "an invalid date or a fromDate after toDate returns 400.",
                parameters.get("fromDate").path("description").asText(), "fromDate description");
        assertFalse(parameters.containsKey("sort"), "no sort parameter");
        assertFalse(parameters.containsKey("order"), "no order parameter");

        JsonNode responses = operation.path("responses");
        assertEquals(Set.of("200", "400", "401"), fieldNames(responses), "exact response status inventory");
        assertEquals("#/components/schemas/PageResponseFlightDayResponse",
                responses.path("200").path("content").path("application/json").path("schema").path("$ref")
                        .asText(), "200 response schema");
        for (String status : List.of("400", "401")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    responses.path(status).path("content").path("application/json").path("schema").path("$ref")
                            .asText(), status + " response schema");
        }
        assertFalse(responses.has("403"), "no 403 documented");
        assertFalse(responses.has("404"), "no 404 documented");
        assertFalse(responses.has("409"), "no 409 documented");

        JsonNode schemas = tree(document).path("components").path("schemas");
        JsonNode schema = schemas.path("FlightDayResponse");
        assertTrue(schema.isObject(), "FlightDayResponse schema must exist");
        Set<String> properties = Set.of("date", "airfieldId", "airfieldName", "flightCount",
                "totalDurationSeconds", "firstTakeoffAt", "lastLandingAt");
        assertEquals(properties, fieldNames(schema.path("properties")), "FlightDayResponse properties");
        assertEquals(properties, textSet(schema.path("required"), "FlightDayResponse required"),
                "FlightDayResponse required");
        assertEquals(Set.of("airfieldId", "airfieldName"), nullableProperties(schema),
                "FlightDayResponse nullable properties");
        Map<String, JsonNode> fields = new LinkedHashMap<>();
        schema.path("properties").fields().forEachRemaining(entry -> fields.put(entry.getKey(), entry.getValue()));
        assertPlainProperty(fields.get("date"), "string", "date", null, null, DATE_DESCRIPTION);
        JsonNode airfieldId = fields.get("airfieldId");
        assertEquals(Set.of("integer", "null"), textSet(airfieldId.path("type"), "airfieldId type"),
                "airfieldId types");
        assertEquals("int64", airfieldId.path("format").asText(), "airfieldId format");
        assertEquals(AIRFIELD_ID_DESCRIPTION, airfieldId.path("description").asText(),
                "airfieldId description");
        assertFalse(airfieldId.has("nullable"), "airfieldId must not use nullable");
        assertFalse(airfieldId.has("minimum"), "airfieldId has no minimum");
        JsonNode airfieldName = fields.get("airfieldName");
        assertEquals(Set.of("string", "null"), textSet(airfieldName.path("type"), "airfieldName type"),
                "airfieldName types");
        assertFalse(airfieldName.has("format"), "airfieldName has no format");
        assertEquals(AIRFIELD_NAME_DESCRIPTION, airfieldName.path("description").asText(),
                "airfieldName description");
        assertFalse(airfieldName.has("nullable"), "airfieldName must not use nullable");
        assertPlainProperty(fields.get("flightCount"), "integer", "int64", 0, null, FLIGHT_COUNT_DESCRIPTION);
        assertPlainProperty(fields.get("totalDurationSeconds"), "integer", "int64", 0, null,
                DURATION_DESCRIPTION);
        assertPlainProperty(fields.get("firstTakeoffAt"), "string", "date-time", null, null,
                FIRST_TAKEOFF_DESCRIPTION);
        assertPlainProperty(fields.get("lastLandingAt"), "string", "date-time", null, null,
                LAST_LANDING_DESCRIPTION);

        JsonNode page = schemas.path("PageResponseFlightDayResponse");
        assertEquals(Set.of("content", "page", "size", "totalElements", "totalPages"),
                fieldNames(page.path("properties")), "PageResponseFlightDayResponse properties");
        assertEquals(Set.of("content", "page", "size", "totalElements", "totalPages"),
                textSet(page.path("required"), "PageResponseFlightDayResponse required"),
                "PageResponseFlightDayResponse required");
    }

    private JsonNode pageOk(String token, Map<String, String> params) throws Exception {
        return tree(pageRaw(token, params));
    }

    private String pageRaw(String token, Map<String, String> params) throws Exception {
        return mockMvc.perform(pageRequest(token, params)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private MockHttpServletRequestBuilder pageRequest(String token, Map<String, String> params) {
        MockHttpServletRequestBuilder request = get(PATH).accept(MediaType.APPLICATION_JSON);
        params.forEach(request::param);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return request;
    }

    private void assertBadRequest(Map<String, String> params, String expectedMessage) throws Exception {
        var response = mockMvc.perform(pageRequest(adminToken, params))
                .andExpect(status().isBadRequest()).andReturn().getResponse();
        assertNotNull(response.getContentType(), "error content type");
        assertTrue(MediaType.parseMediaType(response.getContentType())
                .isCompatibleWith(MediaType.APPLICATION_JSON), "error content type");
        assertApiError(tree(response.getContentAsString()), 400, expectedMessage);
    }

    private void assertApiError(JsonNode body, int status, String message) {
        assertEquals(Set.of("timestamp", "status", "error", "message", "fieldErrors"), fieldNames(body),
                "ApiErrorResponse properties");
        assertIntegral(body.path("status"), status, "error status");
        assertEquals(status == 400 ? "Bad Request" : "Unauthorized", body.path("error").asText(), "error reason");
        assertEquals(message, body.path("message").asText(), "error message");
        assertTrue(body.path("timestamp").isTextual(), "error timestamp");
        assertTrue(body.path("fieldErrors").isObject(), "error fieldErrors");
    }

    private void assertFilter(Map<String, String> params, List<FlightRow> rows) throws Exception {
        JsonNode response = pageOk(adminToken, params);
        assertCompletePage(response, expectedGroups(rows, Set.of()), 0, 20, "filter " + params);
    }

    private void assertCompletePage(JsonNode response, List<ExpectedGroup> expectedGroups, int page, int size,
            String label) {
        assertEquals(Set.of("content", "page", "size", "totalElements", "totalPages"), fieldNames(response),
                label + " page properties");
        assertIntegral(response.path("page"), page, label + " page");
        assertIntegral(response.path("size"), size, label + " size");
        int totalElements = expectedGroups.size();
        int totalPages = (totalElements + size - 1) / size;
        assertIntegral(response.path("totalElements"), totalElements, label + " totalElements");
        assertIntegral(response.path("totalPages"), totalPages, label + " totalPages");
        long offset = (long) page * size;
        int fromIndex = offset > totalElements ? totalElements : (int) offset;
        long upper = offset + size;
        int toIndex = upper > totalElements ? totalElements : (int) upper;
        List<ExpectedGroup> expectedSlice = expectedGroups.subList(fromIndex, toIndex);
        JsonNode content = response.path("content");
        assertTrue(content.isArray(), label + " content must be an array");
        assertEquals(expectedSlice.size(), content.size(), label + " content size");
        for (int index = 0; index < expectedSlice.size(); index++) {
            assertGroup(content.path(index), expectedSlice.get(index), label + " group " + index);
        }
    }

    private void assertGroup(JsonNode group, ExpectedGroup expected, String label) {
        assertEquals(Set.of("date", "airfieldId", "airfieldName", "flightCount", "totalDurationSeconds",
                "firstTakeoffAt", "lastLandingAt"), fieldNames(group), label + " properties");
        assertEquals(expected.date().toString(), group.path("date").asText(), label + " date");
        if (expected.airfieldId() == null) {
            assertTrue(group.path("airfieldId").isNull(), label + " airfieldId must be null");
            assertTrue(group.path("airfieldName").isNull(), label + " airfieldName must be null");
        } else {
            assertIntegral(group.path("airfieldId"), expected.airfieldId(), label + " airfieldId");
            assertEquals(expected.airfieldName(), group.path("airfieldName").asText(), label + " airfieldName");
        }
        assertIntegral(group.path("flightCount"), expected.flightCount(), label + " flightCount");
        assertIntegral(group.path("totalDurationSeconds"), expected.totalDurationSeconds(),
                label + " totalDurationSeconds");
        assertTrue(group.path("firstTakeoffAt").isTextual(), label + " firstTakeoffAt type");
        assertTrue(group.path("lastLandingAt").isTextual(), label + " lastLandingAt type");
        assertEquals(expected.firstTakeoffAt(), Instant.parse(group.path("firstTakeoffAt").asText()),
                label + " firstTakeoffAt");
        assertEquals(expected.lastLandingAt(), Instant.parse(group.path("lastLandingAt").asText()),
                label + " lastLandingAt");
    }

    private JsonNode findGroup(JsonNode page, String date, Long airfieldId, String airfieldName) {
        for (JsonNode group : page.path("content")) {
            if (!date.equals(group.path("date").asText())) {
                continue;
            }
            if (airfieldId == null) {
                if (group.path("airfieldId").isNull() && group.path("airfieldName").isNull()) {
                    return group;
                }
            } else if (group.path("airfieldId").isIntegralNumber()
                    && group.path("airfieldId").longValue() == airfieldId
                    && airfieldName.equals(group.path("airfieldName").asText())) {
                return group;
            }
        }
        throw new AssertionError("Missing expected group " + date + " " + airfieldId + " in " + page);
    }

    private void assertNoHiddenIdentity(JsonNode node, Set<Integer> hiddenAirfields, String label) {
        Set<Long> hiddenIds = new HashSet<>();
        Set<String> hiddenNames = new HashSet<>();
        for (int index : hiddenAirfields) {
            hiddenIds.add(airfieldIds[index]);
            hiddenNames.add(AIRFIELD_NAMES[index]);
        }
        assertNoHiddenIdentity(node, hiddenIds, hiddenNames, label, "");
    }

    private void assertNoHiddenIdentity(JsonNode node, Set<Long> hiddenIds, Set<String> hiddenNames, String label,
            String path) {
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> {
                String fieldPath = path + "/" + entry.getKey();
                JsonNode value = entry.getValue();
                if (entry.getKey().equals("airfieldId") && value.isIntegralNumber()) {
                    assertFalse(hiddenIds.contains(value.longValue()),
                            label + " leaked hidden airfield ID at " + fieldPath);
                }
                if (value.isTextual()) {
                    for (String hiddenName : hiddenNames) {
                        assertFalse(value.asText().contains(hiddenName),
                                label + " leaked hidden airfield name at " + fieldPath);
                    }
                    assertFalse(value.asText().contains("/api/airfields/"),
                            label + " leaked airfield link at " + fieldPath);
                }
                assertNoHiddenIdentity(value, hiddenIds, hiddenNames, label, fieldPath);
            });
        } else if (node.isArray()) {
            for (int index = 0; index < node.size(); index++) {
                assertNoHiddenIdentity(node.path(index), hiddenIds, hiddenNames, label, path + "/" + index);
            }
        }
    }

    private void assertPlainProperty(JsonNode property, String type, String format, Integer minimum,
            Integer maximum, String description) {
        assertTrue(property.isObject(), "property must be an object schema");
        assertEquals(type, property.path("type").asText(), "property type");
        assertEquals(format, property.path("format").asText(), "property format");
        assertFalse(property.has("nullable"), "property must not use nullable");
        assertFalse(property.has("anyOf"), "property must not use anyOf");
        assertFalse(property.has("oneOf"), "property must not use oneOf");
        if (minimum == null) {
            assertFalse(property.has("minimum"), "property must not set minimum");
        } else {
            assertEquals(minimum, property.path("minimum").intValue(), "property minimum");
        }
        if (maximum == null) {
            assertFalse(property.has("maximum"), "property must not set maximum");
        } else {
            assertEquals(maximum, property.path("maximum").intValue(), "property maximum");
        }
        assertEquals(description, property.path("description").asText(), "property description");
    }

    private Set<String> nullableProperties(JsonNode schema) {
        Set<String> nullable = new HashSet<>();
        schema.path("properties").fields().forEachRemaining(entry -> {
            JsonNode property = entry.getValue();
            boolean nullableType = property.path("type").isArray()
                    && textSet(property.path("type"), entry.getKey() + " types").contains("null");
            if (nullableType || property.path("nullable").asBoolean(false)) {
                nullable.add(entry.getKey());
            }
        });
        return nullable;
    }

    private List<ExpectedGroup> expectedGroups(List<FlightRow> rows, Set<Integer> hiddenAirfields) {
        Map<String, ExpectedAccumulator> groups = new LinkedHashMap<>();
        for (FlightRow row : rows) {
            LocalDate date = utcDate(row);
            boolean hidden = hiddenAirfields.contains(row.airfield());
            Long id = hidden ? null : airfieldIds[row.airfield()];
            String name = hidden ? null : AIRFIELD_NAMES[row.airfield()];
            String key = date + "|" + (hidden ? "hidden" : id);
            groups.computeIfAbsent(key, ignored -> new ExpectedAccumulator(date, id, name)).add(row);
        }
        List<ExpectedGroup> expected = new ArrayList<>();
        groups.values().forEach(accumulator -> expected.add(accumulator.group()));
        expected.sort(Comparator.comparing(ExpectedGroup::date).reversed()
                .thenComparing(group -> group.airfieldId() == null)
                .thenComparing(ExpectedGroup::airfieldName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(ExpectedGroup::airfieldId, Comparator.nullsLast(Long::compareTo)));
        return expected;
    }

    private static List<FlightRow> subset(Integer pilot, Integer model, Integer airfield, Integer battery,
            String fromDate, String toDate) {
        return FLIGHT_ROWS.stream()
                .filter(row -> pilot == null || row.pilot() == pilot)
                .filter(row -> model == null || row.model() == model)
                .filter(row -> airfield == null || row.airfield() == airfield)
                .filter(row -> battery == null || contains(row.batteries(), battery))
                .filter(row -> fromDate == null || !utcDate(row).isBefore(LocalDate.parse(fromDate)))
                .filter(row -> toDate == null || !utcDate(row).isAfter(LocalDate.parse(toDate)))
                .toList();
    }

    private static boolean contains(int[] values, int value) {
        for (int candidate : values) {
            if (candidate == value) {
                return true;
            }
        }
        return false;
    }

    private static LocalDate utcDate(FlightRow row) {
        return LocalDate.ofInstant(Instant.parse(row.takeoffAt()), ZoneOffset.UTC);
    }

    private static int indexOfAirfield(String name) {
        for (int index = 0; index < AIRFIELD_NAMES.length; index++) {
            if (AIRFIELD_NAMES[index].equals(name)) {
                return index;
            }
        }
        throw new IllegalArgumentException("Unknown airfield name " + name);
    }

    private static List<String> textValues(JsonNode array) {
        assertTrue(array.isArray(), "expected an array");
        List<String> values = new ArrayList<>();
        array.forEach(value -> {
            assertTrue(value.isTextual(), "array entries must be text");
            values.add(value.asText());
        });
        return values;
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

    private void assertIntegral(JsonNode node, long expected, String label) {
        assertTrue(node.isIntegralNumber(), label + " must be an integral number but was " + node);
        assertEquals(expected, node.longValue(), label);
    }

    private JsonNode tree(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception exception) {
            throw new AssertionError("Response could not be parsed as JSON", exception);
        }
    }

    private String listBody(String token, String path) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static FlightRow row(int pilot, int model, int airfield, String takeoffAt, int duration, int count,
            int... batteries) {
        return new FlightRow(pilot, model, airfield, batteries, takeoffAt, duration, count);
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

    private long createModel(String token, long pilotId, String name) throws Exception {
        String response = mockMvc.perform(json(post("/api/models"), token)
                        .content(MAPPER.writeValueAsString(Map.of("pilotId", pilotId, "name", name,
                                "status", "READY", "type", "PLANE"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private long createAirfield(String token, String name, double latitude, double longitude, Long ownerPilotId,
            String visibility) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("latitude", latitude);
        body.put("longitude", longitude);
        if (ownerPilotId != null) {
            body.put("ownerPilotId", ownerPilotId);
        }
        body.put("visibility", visibility);
        String response = mockMvc.perform(json(post("/api/airfields"), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private void shareAirfield(String token, long airfieldId, long pilotId) throws Exception {
        mockMvc.perform(json(post("/api/airfields/{id}/shares", airfieldId), token)
                        .content(MAPPER.writeValueAsString(Map.of("pilotId", pilotId))))
                .andExpect(status().isOk());
    }

    private long createBattery(String token, long pilotId, String name) throws Exception {
        String response = mockMvc.perform(json(post("/api/batteries"), token)
                        .content("{\"pilotId\":" + pilotId + ",\"name\":\"" + name
                                + "\",\"cellCount\":2,\"capacity\":2000,\"cRating\":20}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private long createFlight(String token, long pilotId, long airfieldId, long modelId, List<Long> batteryIds,
            String takeoffAt, int durationSeconds, int takeoffLandingCount) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("airfieldId", airfieldId);
        body.put("modelId", modelId);
        body.put("batteryIds", batteryIds);
        body.put("takeoffAt", takeoffAt);
        body.put("durationSeconds", durationSeconds);
        body.put("takeoffLandingCount", takeoffLandingCount);
        body.put("event", "Synthetic flight-day flight");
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

    private void role(String adminToken, long userId, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), adminToken)
                        .content(MAPPER.writeValueAsString(Map.of("role", role))))
                .andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token);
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

    private record FlightRow(int pilot, int model, int airfield, int[] batteries, String takeoffAt, int duration,
            int count) {
    }

    private record ExpectedGroup(LocalDate date, Long airfieldId, String airfieldName, long flightCount,
            long totalDurationSeconds, Instant firstTakeoffAt, Instant lastLandingAt) {
    }

    private record Account(String username, long userId) {
    }

    private static final class ExpectedAccumulator {
        private final LocalDate date;
        private final Long airfieldId;
        private final String airfieldName;
        private long flightCount;
        private long totalDurationSeconds;
        private Instant firstTakeoffAt;
        private Instant lastLandingAt;

        private ExpectedAccumulator(LocalDate date, Long airfieldId, String airfieldName) {
            this.date = date;
            this.airfieldId = airfieldId;
            this.airfieldName = airfieldName;
        }

        private void add(FlightRow row) {
            Instant takeoffAt = Instant.parse(row.takeoffAt());
            Instant landingAt = takeoffAt.plusSeconds(row.duration());
            flightCount++;
            totalDurationSeconds += row.duration();
            if (firstTakeoffAt == null || takeoffAt.isBefore(firstTakeoffAt)) {
                firstTakeoffAt = takeoffAt;
            }
            if (lastLandingAt == null || landingAt.isAfter(lastLandingAt)) {
                lastLandingAt = landingAt;
            }
        }

        private ExpectedGroup group() {
            return new ExpectedGroup(date, airfieldId, airfieldName, flightCount, totalDurationSeconds,
                    firstTakeoffAt, lastLandingAt);
        }
    }
}
