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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
        "spring.datasource.url=jdbc:h2:mem:flightlog-register-search;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RegisterSearchApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "StrongTestPassword123!";
    private static final String PILOT_SEARCH_DESCRIPTION = "Optional pilot search text. Missing, empty, or "
            + "whitespace-only values apply no filter; otherwise surrounding whitespace is trimmed and a "
            + "case-insensitive substring match is applied to the non-null name, description, and registration "
            + "fields.";
    private static final String AIRFIELD_SEARCH_DESCRIPTION = "Optional airfield search text. Missing, empty, or "
            + "whitespace-only values apply no filter; otherwise surrounding whitespace is trimmed and a "
            + "case-insensitive substring match is applied to the non-null name and madbId fields.";
    private static final String FLIGHT_SEARCH_DESCRIPTION = "Optional flight search text. Missing, empty, or "
            + "whitespace-only values apply no filter; otherwise surrounding whitespace is trimmed and a "
            + "case-insensitive substring match is applied to the flight event, weather, pilot name, model name, "
            + "readable airfield name, and any associated battery name.";
    private static final Set<String> PILOT_PROPERTIES = Set.of("id", "name", "description", "registration",
            "imageUrl", "managerIds", "flightCount", "totalDurationSeconds", "lastFlightDate");
    private static final Set<String> AIRFIELD_PROPERTIES = Set.of("id", "name", "latitude", "longitude",
            "elevationMeters", "types", "websiteUrl", "madbId", "ownerPilotId", "visibility", "canEdit",
            "aeroclub", "flightCount", "lastFlightDate");
    private static final Set<String> FLIGHT_PROPERTIES = Set.of("id", "pilotId", "airfieldId", "modelId",
            "modelImageUrl", "batteryIds", "takeoffAt", "durationSeconds", "takeoffLandingCount", "event",
            "batteryConnectionMode", "purpose", "weather", "temperatureCelsius", "windSpeedKmh", "windGustKmh",
            "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds", "weatherCategory",
            "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds");
    private static final Set<String> PAGE_PROPERTIES = Set.of("content", "page", "size", "totalElements",
            "totalPages");
    private static final Set<String> ERROR_PROPERTIES = Set.of("timestamp", "status", "error", "message",
            "fieldErrors");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String adminToken;
    private String pilotToken;
    private String viewerToken;
    private long managedPilotId;
    private long otherPilotId;
    private long thirdPilotId;
    private long unmatchedPilotId;
    private long publicAirfieldId;
    private long secondPublicAirfieldId;
    private long ownerPrivateAirfieldId;
    private long hiddenPrivateAirfieldId;
    private long sharedPrivateAirfieldId;
    private long firstModelId;
    private long secondModelId;
    private long thirdModelId;
    private long firstBatteryId;
    private long secondBatteryId;
    private long thirdBatteryId;
    private long firstFlightId;
    private long secondFlightId;
    private long thirdFlightId;
    private long fourthFlightId;

    @BeforeAll
    void createSyntheticFixture() throws Exception {
        adminToken = login("test-admin", PASSWORD);
        Account pilotAccount = createAccount("search-pilot");
        Account viewerAccount = createAccount("search-viewer");
        role(adminToken, pilotAccount.userId(), "PILOT");
        role(adminToken, viewerAccount.userId(), "VIEWER");
        pilotToken = login(pilotAccount.username(), PASSWORD);
        viewerToken = login(viewerAccount.username(), PASSWORD);

        managedPilotId = createPilot("Search Alpha Pilot", "Glider enthusiast", "D-SRCH");
        otherPilotId = createPilot("Bravo Search Pilot", "Tow plane search marker", "D-BRAV");
        thirdPilotId = createPilot("Charlie Delta Pilot", "Search hidden airfield owner", "D-CHAR");
        unmatchedPilotId = createPilot("Echo Foxtrot Pilot", "Local club member", "D-ECHO");
        addManager(adminToken, managedPilotId, pilotAccount.userId());

        publicAirfieldId = createAirfield("Search Meadow", "AT101", "PUBLIC", null);
        secondPublicAirfieldId = createAirfield("Bravo Field", "2005", "PUBLIC", null);
        ownerPrivateAirfieldId = createAirfield("Secret Owner Strip", null, "PRIVATE", managedPilotId);
        hiddenPrivateAirfieldId = createAirfield("Hidden Unshared Strip", null, "PRIVATE", otherPilotId);
        sharedPrivateAirfieldId = createAirfield("Shared Search Strip", "AT777", "PRIVATE", thirdPilotId);
        shareAirfield(adminToken, sharedPrivateAirfieldId, managedPilotId);

        firstModelId = createModel(managedPilotId, "Search Model Alpha");
        secondModelId = createModel(otherPilotId, "Bravo Model");
        thirdModelId = createModel(thirdPilotId, "Charlie Search Model");

        firstBatteryId = createBattery(managedPilotId, "Search Pack Delta");
        secondBatteryId = createBattery(otherPilotId, "Other Pack Echo");
        thirdBatteryId = createBattery(thirdPilotId, "Charlie Search Pack");

        firstFlightId = createFlight(managedPilotId, firstModelId, publicAirfieldId, List.of(firstBatteryId),
                "Dawn Search Sortie", "Clear sky", "2025-02-01T10:00:00Z", 600);
        secondFlightId = createFlight(otherPilotId, secondModelId, hiddenPrivateAirfieldId,
                List.of(secondBatteryId), "Hidden Field Flight", "Search weather marker",
                "2025-02-02T10:00:00Z", 300);
        thirdFlightId = createFlight(thirdPilotId, thirdModelId, sharedPrivateAirfieldId,
                List.of(thirdBatteryId), "Evening Charlie Flight", "Windy", "2025-02-03T10:00:00Z", 120);
        fourthFlightId = createFlight(managedPilotId, firstModelId, publicAirfieldId, List.of(firstBatteryId),
                "Second Dawn Flight", "Calm", "2025-02-04T10:00:00Z", 900);
    }

    @Test
    void registerSearchApiPilotSearchMatchesFieldsBlankSortPagingAndRoles() throws Exception {
        var state = snapshotState();
        List<Long> baseline = listIds(adminToken, "/api/pilots", Map.of());
        assertEquals(List.of(managedPilotId, otherPilotId, thirdPilotId, unmatchedPilotId), baseline,
                "pilot baseline order");
        JsonNode unfilteredPaged = listPage(adminToken, "/api/pilots", Map.of("size", "2"));
        assertEquals(4, unfilteredPaged.path("totalElements").longValue(), "unfiltered pilot totalElements");
        assertEquals(2, unfilteredPaged.path("totalPages").intValue(), "unfiltered pilot totalPages");
        for (Map<String, String> blank : List.of(Map.of("search", ""), Map.of("search", "   "),
                Map.of("search", "\t  "))) {
            assertEquals(baseline, listIds(adminToken, "/api/pilots", blank),
                    "blank pilot search applies no filter: " + blank);
        }
        assertEquals(baseline, listIds(adminToken, "/api/pilots", Map.of()),
                "missing pilot search applies no filter");

        assertEquals(List.of(managedPilotId), listIds(adminToken, "/api/pilots", Map.of("search", "aLpHa")),
                "pilot name mixed-case substring");
        assertEquals(List.of(managedPilotId), listIds(adminToken, "/api/pilots", Map.of("search", "  GLIDER  ")),
                "pilot description match ignores surrounding whitespace");
        assertEquals(List.of(managedPilotId), listIds(adminToken, "/api/pilots", Map.of("search", "d-srch")),
                "pilot registration mixed-case substring");
        assertEquals(List.of(thirdPilotId), listIds(adminToken, "/api/pilots", Map.of("search", "CHARLIE")),
                "second pilot name match");
        JsonNode noMatch = listPage(adminToken, "/api/pilots", Map.of("search", "no-such-pilot"));
        assertEquals(0, noMatch.path("content").size(), "no match content");
        assertEquals(0, noMatch.path("totalElements").longValue(), "no match totalElements");
        assertEquals(0, noMatch.path("totalPages").intValue(), "no match totalPages");

        JsonNode defaultFiltered = listPage(adminToken, "/api/pilots", Map.of("search", "search"));
        assertEquals(List.of(managedPilotId, otherPilotId, thirdPilotId), ids(defaultFiltered),
                "default filtered pilot order keeps baseline order and excludes the unmatched pilot");
        assertEquals(3, defaultFiltered.path("totalElements").longValue(), "filtered pilot totalElements");
        assertEquals(1, defaultFiltered.path("totalPages").intValue(), "filtered pilot totalPages");
        JsonNode narrowed = listPage(adminToken, "/api/pilots", Map.of("search", "glider", "size", "2"));
        assertEquals(List.of(managedPilotId), ids(narrowed), "narrowed pilot search returns managed pilot");
        assertEquals(1, narrowed.path("totalElements").longValue(), "narrowed pilot totalElements");
        assertEquals(1, narrowed.path("totalPages").intValue(), "narrowed pilot totalPages");
        assertTrue(narrowed.path("totalElements").longValue()
                < unfilteredPaged.path("totalElements").longValue(), "filtered pilot total smaller than unfiltered");
        assertTrue(narrowed.path("totalPages").intValue()
                < unfilteredPaged.path("totalPages").intValue(), "filtered pilot pages smaller than unfiltered");
        JsonNode sortedDesc = listPage(adminToken, "/api/pilots",
                Map.of("search", "search", "sort", "flightCount", "order", "desc", "size", "2"));
        assertEquals(3, sortedDesc.path("totalElements").longValue(), "sorted filtered totalElements");
        assertEquals(2, sortedDesc.path("totalPages").intValue(), "sorted filtered totalPages");
        assertEquals(managedPilotId, sortedDesc.path("content").get(0).path("id").longValue(),
                "flightCount desc first pilot");
        assertEquals(2, sortedDesc.path("content").get(0).path("flightCount").intValue(),
                "flightCount desc first pilot count");
        assertEquals(List.of(otherPilotId, thirdPilotId, managedPilotId),
                listIds(adminToken, "/api/pilots", Map.of("search", "search", "sort", "flightCount",
                        "order", "asc")), "flightCount asc filtered tie order");
        JsonNode ascending = listPage(adminToken, "/api/pilots",
                Map.of("search", "search", "sort", "flightCount", "order", "asc", "size", "2"));
        assertEquals(3, ascending.path("totalElements").longValue(), "ascending totalElements");
        assertEquals(2, ascending.path("totalPages").intValue(), "ascending totalPages");
        assertEquals(2, ascending.path("content").size(), "ascending first page size");
        assertEquals(otherPilotId, ascending.path("content").get(0).path("id").longValue(),
                "ascending first page row");
        JsonNode secondPage = listPage(adminToken, "/api/pilots",
                Map.of("search", "search", "size", "2", "page", "1"));
        assertEquals(1, secondPage.path("content").size(), "second filtered page size");
        assertEquals(3, secondPage.path("totalElements").longValue(), "second page totalElements");
        assertEquals(thirdPilotId, secondPage.path("content").get(0).path("id").longValue(),
                "second filtered page row");

        JsonNode adminResult = listPage(adminToken, "/api/pilots", Map.of("search", "search", "size", "2"));
        JsonNode pilotResult = listPage(pilotToken, "/api/pilots", Map.of("search", "search", "size", "2"));
        JsonNode viewerResult = listPage(viewerToken, "/api/pilots", Map.of("search", "search", "size", "2"));
        assertEquals(adminResult, pilotResult, "PILOT receives the same filtered pilots as ADMIN");
        assertEquals(adminResult, viewerResult, "VIEWER receives the same filtered pilots as ADMIN");
        JsonNode pilotNarrow = listPage(pilotToken, "/api/pilots", Map.of("search", "glider", "size", "2"));
        JsonNode viewerNarrow = listPage(viewerToken, "/api/pilots", Map.of("search", "glider", "size", "2"));
        assertEquals(narrowed, pilotNarrow, "PILOT receives the same narrowed pilots as ADMIN");
        assertEquals(narrowed, viewerNarrow, "VIEWER receives the same narrowed pilots as ADMIN");
        assertEquals(PILOT_PROPERTIES, fieldNames(adminResult.path("content").get(0)),
                "filtered pilot response fields");

        mockMvc.perform(get("/api/pilots").param("search", "search"))
                .andExpect(status().isUnauthorized());
        assertEquals(state, snapshotState(), "pilot search writes no row or audit entry");
    }

    @Test
    void registerSearchApiAirfieldSearchMatchesNameAndMadbIdWithRoleVisibility() throws Exception {
        var state = snapshotState();
        List<Long> adminBaseline = listIds(adminToken, "/api/airfields", Map.of());
        for (Map<String, String> blank : List.of(Map.of("search", ""), Map.of("search", "   "))) {
            assertEquals(adminBaseline, listIds(adminToken, "/api/airfields", blank),
                    "blank airfield search applies no filter");
        }
        assertEquals(adminBaseline, listIds(adminToken, "/api/airfields", Map.of()),
                "missing airfield search applies no filter");

        assertEquals(List.of(publicAirfieldId, sharedPrivateAirfieldId),
                listIds(adminToken, "/api/airfields", Map.of("search", "  sEaRcH  ")),
                "airfield name mixed-case substring with trim");
        assertEquals(List.of(secondPublicAirfieldId),
                listIds(adminToken, "/api/airfields", Map.of("search", "2005")),
                "airfield madbId decimal substring");
        assertEquals(List.of(sharedPrivateAirfieldId),
                listIds(adminToken, "/api/airfields", Map.of("search", "at7")),
                "airfield madbId mixed-case substring");
        assertEquals(List.of(ownerPrivateAirfieldId),
                listIds(adminToken, "/api/airfields", Map.of("search", "SECRET owner")),
                "ADMIN matches private airfield name");
        JsonNode noMatch = listPage(adminToken, "/api/airfields", Map.of("search", "no-such-airfield"));
        assertEquals(0, noMatch.path("content").size(), "airfield no match content");
        assertEquals(0, noMatch.path("totalElements").longValue(), "airfield no match totalElements");
        assertEquals(0, noMatch.path("totalPages").intValue(), "airfield no match totalPages");

        assertEquals(List.of(publicAirfieldId, sharedPrivateAirfieldId),
                listIds(pilotToken, "/api/airfields", Map.of("search", "search")),
                "PILOT sees only permitted search matches");
        assertEquals(List.of(ownerPrivateAirfieldId),
                listIds(pilotToken, "/api/airfields", Map.of("search", "secret owner")),
                "PILOT matches owner-managed private airfield");
        assertEquals(List.of(), listIds(pilotToken, "/api/airfields", Map.of("search", "hidden unshared")),
                "PILOT never matches an unshared private airfield name");
        assertEquals(List.of(publicAirfieldId),
                listIds(viewerToken, "/api/airfields", Map.of("search", "search")),
                "VIEWER sees only public search matches");
        assertEquals(List.of(), listIds(viewerToken, "/api/airfields", Map.of("search", "shared search")),
                "VIEWER never matches a shared private airfield name");
        assertEquals(List.of(), listIds(viewerToken, "/api/airfields", Map.of("search", "secret owner")),
                "VIEWER never matches an owner private airfield name");
        assertEquals(List.of(), listIds(viewerToken, "/api/airfields", Map.of("search", "hidden unshared")),
                "VIEWER never matches an unshared private airfield name");

        assertEquals(List.of(ownerPrivateAirfieldId, sharedPrivateAirfieldId),
                listIds(pilotToken, "/api/airfields", Map.of("search", "strip", "pilotId",
                        String.valueOf(managedPilotId))),
                "PILOT managed pilotId keeps visibility for filtered set");
        assertEquals(List.of(ownerPrivateAirfieldId, sharedPrivateAirfieldId),
                listIds(pilotToken, "/api/airfields", Map.of("search", "strip", "pilotId",
                        String.valueOf(otherPilotId))),
                "PILOT unmanaged pilotId keeps visibility for filtered set");

        JsonNode adminStrip = listPage(adminToken, "/api/airfields",
                Map.of("search", "strip", "sort", "name", "order", "asc", "size", "2"));
        assertEquals(3, adminStrip.path("totalElements").longValue(), "filtered airfield totalElements");
        assertEquals(2, adminStrip.path("totalPages").intValue(), "filtered airfield totalPages");
        assertEquals(hiddenPrivateAirfieldId, adminStrip.path("content").get(0).path("id").longValue(),
                "airfield name asc first row");
        assertEquals(ownerPrivateAirfieldId, adminStrip.path("content").get(1).path("id").longValue(),
                "airfield name asc second row");
        JsonNode adminStripDesc = listPage(adminToken, "/api/airfields",
                Map.of("search", "strip", "sort", "name", "order", "desc"));
        assertEquals(List.of(sharedPrivateAirfieldId, ownerPrivateAirfieldId, hiddenPrivateAirfieldId),
                ids(adminStripDesc), "airfield name desc filtered order");
        JsonNode pilotStrip = listPage(pilotToken, "/api/airfields",
                Map.of("search", "strip", "sort", "name", "order", "asc"));
        assertEquals(List.of(ownerPrivateAirfieldId, sharedPrivateAirfieldId), ids(pilotStrip),
                "PILOT filtered sorted airfields");
        assertEquals(2, pilotStrip.path("totalElements").longValue(), "PILOT filtered totalElements");
        assertEquals(1, pilotStrip.path("totalPages").intValue(), "PILOT filtered totalPages");
        assertEquals(AIRFIELD_PROPERTIES, fieldNames(pilotStrip.path("content").get(0)),
                "filtered airfield response fields");

        assertEquals(List.of(publicAirfieldId, sharedPrivateAirfieldId),
                listIds(adminToken, "/api/airfields", Map.of("search", "search")),
                "ADMIN airfield search excludes unmatched names");
        mockMvc.perform(get("/api/airfields").param("search", "search"))
                .andExpect(status().isUnauthorized());
        assertEquals(state, snapshotState(), "airfield search writes no row or audit entry");
    }

    @Test
    void registerSearchApiAirfieldExistingQueryParametersKeepBaselineBindingAndErrors() throws Exception {
        for (Map<String, String> blank : List.of(Map.of("page", ""), Map.of("size", ""),
                Map.of("page", "", "size", ""))) {
            MockHttpServletRequestBuilder request = get("/api/airfields");
            blank.forEach(request::param);
            request.header("Authorization", "Bearer " + adminToken);
            var response = mockMvc.perform(request).andReturn().getResponse();
            response.setCharacterEncoding("UTF-8");
            assertEquals(200, response.getStatus(), blank + " response " + response.getContentAsString());
            JsonNode page = tree(response.getContentAsString());
            assertPageShape(page, blank + " response");
            assertEquals(0, page.path("page").intValue(), blank + " default page");
            assertEquals(20, page.path("size").intValue(), blank + " default size");
        }
        for (Map<String, String> invalid : List.of(Map.of("page", "abc"), Map.of("size", "abc"),
                Map.of("pilotId", "abc"))) {
            MockHttpServletRequestBuilder request = get("/api/airfields");
            invalid.forEach(request::param);
            request.header("Authorization", "Bearer " + adminToken);
            var response = mockMvc.perform(request).andReturn().getResponse();
            response.setCharacterEncoding("UTF-8");
            assertEquals(400, response.getStatus(), invalid + " response " + response.getContentAsString());
            JsonNode error = tree(response.getContentAsString());
            assertErrorShape(error, invalid + " response");
            assertEquals(400, error.path("status").intValue(), invalid + " status");
            assertEquals("Request could not be parsed", error.path("message").asText(), invalid + " message");
            assertEquals(0, error.path("fieldErrors").size(), invalid + " empty fieldErrors");
        }
    }

    @Test
    void registerSearchApiFlightSearchMatchesFieldsHiddenAirfieldAndCombinesFilters() throws Exception {
        var state = snapshotState();
        List<Long> adminBaseline = listIds(adminToken, "/api/flights", Map.of());
        assertEquals(List.of(firstFlightId, secondFlightId, thirdFlightId, fourthFlightId), adminBaseline,
                "flight baseline order");
        for (Map<String, String> blank : List.of(Map.of("search", ""), Map.of("search", "   "))) {
            assertEquals(adminBaseline, listIds(adminToken, "/api/flights", blank),
                    "blank flight search applies no filter");
        }
        assertEquals(adminBaseline, listIds(adminToken, "/api/flights", Map.of()),
                "missing flight search applies no filter");

        assertEquals(List.of(firstFlightId),
                listIds(adminToken, "/api/flights", Map.of("search", "  DAWN search sortie  ")),
                "flight event mixed-case substring with trim");
        assertEquals(List.of(secondFlightId),
                listIds(adminToken, "/api/flights", Map.of("search", "WEATHER MARKER")),
                "flight weather match");
        assertEquals(List.of(thirdFlightId),
                listIds(adminToken, "/api/flights", Map.of("search", "charlie delta")),
                "flight pilot name match");
        assertEquals(List.of(firstFlightId, fourthFlightId),
                listIds(adminToken, "/api/flights", Map.of("search", "MODEL ALPHA")),
                "flight model name match");
        assertEquals(List.of(thirdFlightId),
                listIds(adminToken, "/api/flights", Map.of("search", "CHARLIE SEARCH MODEL")),
                "flight third model name match");
        assertEquals(List.of(firstFlightId, fourthFlightId),
                listIds(adminToken, "/api/flights", Map.of("search", "search meadow")),
                "flight readable airfield name match");
        assertEquals(List.of(secondFlightId),
                listIds(adminToken, "/api/flights", Map.of("search", "pack echo")),
                "flight battery name match");
        assertEquals(List.of(firstFlightId, fourthFlightId),
                listIds(adminToken, "/api/flights", Map.of("search", "pack delta")),
                "flight first battery name match");

        assertEquals(List.of(secondFlightId),
                listIds(adminToken, "/api/flights", Map.of("search", "hidden unshared")),
                "ADMIN matches hidden airfield name");
        assertEquals(List.of(), listIds(pilotToken, "/api/flights", Map.of("search", "hidden unshared")),
                "PILOT never matches an unreadable airfield name");
        assertEquals(List.of(), listIds(viewerToken, "/api/flights", Map.of("search", "hidden unshared")),
                "VIEWER never matches an unreadable airfield name");
        assertEquals(List.of(), listIds(viewerToken, "/api/flights", Map.of("search", "shared search strip")),
                "VIEWER never matches a private shared airfield name");
        assertEquals(List.of(thirdFlightId),
                listIds(pilotToken, "/api/flights", Map.of("search", "shared search strip")),
                "PILOT matches a readable shared airfield name");
        assertEquals(List.of(firstFlightId, fourthFlightId),
                listIds(viewerToken, "/api/flights", Map.of("search", "search meadow")),
                "VIEWER matches a public airfield name");

        List<Long> searchHits = List.of(firstFlightId, secondFlightId, thirdFlightId, fourthFlightId);
        assertEquals(searchHits, listIds(adminToken, "/api/flights", Map.of("search", "search")),
                "flight general search keeps default order");
        assertEquals(List.of(firstFlightId, fourthFlightId),
                listIds(adminToken, "/api/flights", Map.of("search", "dawn")),
                "narrowing flight search keeps default order");
        assertEquals(List.of(fourthFlightId),
                listIds(adminToken, "/api/flights",
                        Map.of("search", "flight", "pilotId", String.valueOf(managedPilotId))),
                "search combines with pilotId by AND");
        assertEquals(List.of(firstFlightId),
                listIds(adminToken, "/api/flights",
                        Map.of("search", "sortie", "pilotId", String.valueOf(managedPilotId))),
                "search excludes a pilotId filter row when the term does not match");
        assertEquals(List.of(),
                listIds(adminToken, "/api/flights",
                        Map.of("search", "sortie", "modelId", String.valueOf(secondModelId))),
                "search combines with modelId by AND");
        assertEquals(List.of(fourthFlightId),
                listIds(adminToken, "/api/flights",
                        Map.of("search", "flight", "airfieldId", String.valueOf(publicAirfieldId))),
                "search combines with airfieldId by AND");
        assertEquals(List.of(),
                listIds(adminToken, "/api/flights",
                        Map.of("search", "sortie", "batteryId", String.valueOf(secondBatteryId))),
                "search combines with batteryId by AND");
        assertEquals(List.of(thirdFlightId),
                listIds(adminToken, "/api/flights",
                        Map.of("search", "windy", "fromDate", "2025-02-02", "toDate", "2025-02-03")),
                "search combines with UTC date filters and excludes the other range row");
        assertEquals(List.of(),
                listIds(adminToken, "/api/flights",
                        Map.of("search", "second", "fromDate", "2025-02-02", "toDate", "2025-02-03")),
                "search excludes every row in the UTC date range when the term matches elsewhere");
        assertEquals(List.of(firstFlightId),
                listIds(adminToken, "/api/flights",
                        Map.of("search", "sortie", "pilotId", String.valueOf(managedPilotId),
                                "modelId", String.valueOf(firstModelId),
                                "airfieldId", String.valueOf(publicAirfieldId),
                                "batteryId", String.valueOf(firstBatteryId),
                                "fromDate", "2025-02-01", "toDate", "2025-02-01")),
                "search combines with every filter by AND");
        assertEquals(List.of(),
                listIds(adminToken, "/api/flights",
                        Map.of("search", "second", "pilotId", String.valueOf(managedPilotId),
                                "modelId", String.valueOf(firstModelId),
                                "airfieldId", String.valueOf(publicAirfieldId),
                                "batteryId", String.valueOf(firstBatteryId),
                                "fromDate", "2025-02-01", "toDate", "2025-02-01")),
                "search excludes the only all-filter row when the term does not match");

        JsonNode ascending = listPage(adminToken, "/api/flights",
                Map.of("search", "dawn", "sort", "takeoffAt", "order", "asc", "size", "1"));
        assertEquals(2, ascending.path("totalElements").longValue(), "filtered flight totalElements");
        assertEquals(2, ascending.path("totalPages").intValue(), "filtered flight totalPages");
        assertEquals(List.of(firstFlightId), ids(ascending), "filtered flight asc first page");
        JsonNode secondPage = listPage(adminToken, "/api/flights",
                Map.of("search", "dawn", "sort", "takeoffAt", "order", "asc", "size", "1", "page", "1"));
        assertEquals(List.of(fourthFlightId), ids(secondPage), "filtered flight asc second page");
        JsonNode descending = listPage(adminToken, "/api/flights",
                Map.of("search", "dawn", "sort", "takeoffAt", "order", "desc"));
        assertEquals(List.of(fourthFlightId, firstFlightId), ids(descending), "filtered flight desc order");
        JsonNode threeMatches = listPage(adminToken, "/api/flights",
                Map.of("search", "flight", "sort", "takeoffAt", "order", "asc", "size", "2"));
        assertEquals(3, threeMatches.path("totalElements").longValue(), "three-match filtered totalElements");
        assertEquals(2, threeMatches.path("totalPages").intValue(), "three-match filtered totalPages");
        assertEquals(List.of(secondFlightId, thirdFlightId), ids(threeMatches),
                "three-match filtered asc first page");

        JsonNode inaccessible = listPage(viewerToken, "/api/flights",
                Map.of("search", "search", "airfieldId", String.valueOf(hiddenPrivateAirfieldId)));
        JsonNode unknown = listPage(viewerToken, "/api/flights",
                Map.of("search", "search", "airfieldId", "999999"));
        assertEquals(0, inaccessible.path("content").size(), "inaccessible airfield filter content");
        assertEquals(0, inaccessible.path("totalElements").longValue(), "inaccessible filter totalElements");
        assertEquals(0, inaccessible.path("totalPages").intValue(), "inaccessible filter totalPages");
        assertEquals(unknown, inaccessible, "inaccessible airfield filter matches unknown ID page");
        assertFilterError(Map.of("search", "search", "fromDate", "2025-02-05", "toDate", "2025-02-01"),
                400, "fromDate must not be after toDate");

        JsonNode viewerSearch = listPage(viewerToken, "/api/flights", Map.of("search", "search"));
        JsonNode pilotSearch = listPage(pilotToken, "/api/flights", Map.of("search", "search"));
        JsonNode adminSearch = listPage(adminToken, "/api/flights", Map.of("search", "search"));
        assertEquals(ids(adminSearch), ids(pilotSearch), "role parity for filtered flights with PILOT");
        assertEquals(ids(adminSearch), ids(viewerSearch), "role parity for filtered flights with VIEWER");
        assertEquals(List.of(firstFlightId, fourthFlightId),
                listIds(adminToken, "/api/flights", Map.of("search", "dawn")),
                "ADMIN narrowing flight search");
        assertEquals(List.of(firstFlightId, fourthFlightId),
                listIds(pilotToken, "/api/flights", Map.of("search", "dawn")),
                "PILOT narrowing flight search parity");
        assertEquals(List.of(firstFlightId, fourthFlightId),
                listIds(viewerToken, "/api/flights", Map.of("search", "dawn")),
                "VIEWER narrowing flight search parity");
        assertEquals(List.of(secondFlightId),
                listIds(pilotToken, "/api/flights", Map.of("search", "weather marker")),
                "PILOT narrowing weather search parity");
        assertEquals(List.of(secondFlightId),
                listIds(viewerToken, "/api/flights", Map.of("search", "weather marker")),
                "VIEWER narrowing weather search parity");
        assertEquals(4, viewerSearch.path("content").size(), "viewer filtered rows");
        assertEquals(FLIGHT_PROPERTIES, fieldNames(viewerSearch.path("content").get(0)),
                "filtered flight response fields");
        assertTrue(viewerSearch.path("content").get(1).path("airfieldId").isNull(),
                "viewer filtered flight keeps hidden airfield redaction");
        assertTrue(viewerSearch.path("content").get(2).path("airfieldId").isNull(),
                "viewer filtered flight keeps private shared airfield redaction");
        assertEquals(publicAirfieldId, viewerSearch.path("content").get(0).path("airfieldId").longValue(),
                "viewer filtered flight keeps readable airfield id");
        assertEquals(hiddenPrivateAirfieldId,
                adminSearch.path("content").get(1).path("airfieldId").longValue(),
                "admin filtered flight keeps airfield id");

        mockMvc.perform(get("/api/flights").param("search", "search"))
                .andExpect(status().isUnauthorized());
        assertEquals(state, snapshotState(), "flight search writes no row or audit entry");
    }

    @Test
    void registerSearchOpenApiContractDocumentsExactSearchParameters() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode root = tree(document);
        assertSearchParameter(root, "/api/pilots",
                List.of("page", "size", "search", "sort", "order"), PILOT_SEARCH_DESCRIPTION,
                List.of("name", "description", "registration"));
        assertSearchParameter(root, "/api/airfields",
                List.of("page", "size", "pilotId", "search", "sort", "order"), AIRFIELD_SEARCH_DESCRIPTION,
                List.of("name", "madbId"));
        assertSearchParameter(root, "/api/flights",
                List.of("pilotId", "modelId", "airfieldId", "batteryId", "search", "fromDate", "toDate", "page",
                        "size", "sort", "order"), FLIGHT_SEARCH_DESCRIPTION,
                List.of("event", "weather", "pilot name", "model name", "airfield name", "battery name"));
        for (String path : List.of("/api/pilots", "/api/airfields", "/api/flights")) {
            JsonNode operation = root.path("paths").path(path).path("get");
            Set<String> statuses = new LinkedHashSet<>();
            operation.path("responses").fieldNames().forEachRemaining(statuses::add);
            assertEquals(Set.of("200", "400", "401"), statuses, path + " response status inventory");
            JsonNode parameters = operation.path("parameters");
            JsonNode sort = parameter(parameters, "sort");
            assertEquals("string", sort.path("schema").path("type").asText(), path + " sort type");
            assertEquals("string", sort.path("schema").path("type").asText(), path + " sort type");
            JsonNode page = parameter(parameters, "page");
            assertEquals("integer", page.path("schema").path("type").asText(), path + " page type");
        }
        JsonNode schemas = root.path("components").path("schemas");
        assertSchemaProperties(schemas, "PilotResponse", PILOT_PROPERTIES);
        assertSchemaProperties(schemas, "AirfieldResponse", AIRFIELD_PROPERTIES);
        assertSchemaProperties(schemas, "FlightResponse", FLIGHT_PROPERTIES);
        assertEquals("integer", parameter(root.path("paths").path("/api/airfields").path("get")
                .path("parameters"), "pilotId").path("schema").path("type").asText(),
                "airfield pilotId type unchanged");
        assertEquals("integer", parameter(root.path("paths").path("/api/flights").path("get")
                .path("parameters"), "batteryId").path("schema").path("type").asText(),
                "flight batteryId type unchanged");
        assertEquals("date", parameter(root.path("paths").path("/api/flights").path("get")
                .path("parameters"), "fromDate").path("schema").path("format").asText(),
                "flight fromDate format unchanged");
    }

    private void assertSearchParameter(JsonNode root, String path, List<String> expectedOrder,
            String expectedDescription, List<String> matchedFields) {
        JsonNode parameters = root.path("paths").path(path).path("get").path("parameters");
        List<String> names = new ArrayList<>();
        for (JsonNode parameter : parameters) {
            names.add(parameter.path("name").asText());
            assertEquals("query", parameter.path("in").asText(), path + " " + parameter.path("name")
                    + " location");
            assertTrue(parameter.path("required").isBoolean() && !parameter.path("required").asBoolean(),
                    path + " " + parameter.path("name") + " required false");
        }
        assertEquals(expectedOrder, names, path + " exact query parameter order");
        JsonNode search = parameter(parameters, "search");
        assertEquals("string", search.path("schema").path("type").asText(), path + " search type");
        assertFalse(search.path("schema").has("format"), path + " search schema format");
        assertFalse(search.path("schema").has("enum"), path + " search schema enum");
        assertFalse(search.path("schema").has("allowableValues"), path + " search schema allowableValues");
        String description = search.path("description").asText();
        assertEquals(expectedDescription, description, path + " search description");
        assertEquals(expectedDescription, search.path("schema").path("description").asText(),
                path + " search schema description");
        assertFalse(description.isBlank(), path + " search description nonblank");
        for (String token : List.of("trimmed", "case-insensitive substring", "whitespace-only", "no filter")) {
            assertTrue(description.contains(token), path + " search description states " + token);
        }
        for (String field : matchedFields) {
            assertTrue(description.contains(field), path + " search description names " + field);
        }
    }

    private void assertSchemaProperties(JsonNode schemas, String name, Set<String> expected) {
        JsonNode schema = schemas.path(name);
        Set<String> properties = new LinkedHashSet<>();
        schema.path("properties").fieldNames().forEachRemaining(properties::add);
        assertEquals(expected, properties, name + " properties");
    }

    private void assertFilterError(Map<String, String> params, int expectedStatus, String expectedMessage)
            throws Exception {
        MockHttpServletRequestBuilder request = get("/api/flights");
        params.forEach(request::param);
        request.header("Authorization", "Bearer " + adminToken);
        var response = mockMvc.perform(request).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        assertEquals(expectedStatus, response.getStatus(), "flight filter error response");
        JsonNode error = tree(response.getContentAsString());
        assertErrorShape(error, "flight filter error response");
        assertEquals(expectedMessage, error.path("message").asText(), "flight filter error message");
    }

    private JsonNode parameter(JsonNode parameters, String name) {
        for (JsonNode parameter : parameters) {
            if (name.equals(parameter.path("name").asText())) {
                return parameter;
            }
        }
        throw new AssertionError("Missing query parameter " + name);
    }

    private Map<String, Long> snapshotState() {
        Map<String, Long> snapshot = new LinkedHashMap<>();
        for (String table : List.of("pilots", "models", "airfields", "batteries", "flights", "audit_entries")) {
            snapshot.put(table, jdbcTemplate.queryForObject("select count(*) from " + table, Long.class));
        }
        return snapshot;
    }

    private JsonNode listPage(String token, String path, Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder request = get(path);
        params.forEach(request::param);
        request.header("Authorization", "Bearer " + token);
        var response = mockMvc.perform(request).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        assertEquals(200, response.getStatus(), path + " " + params + " response "
                + response.getContentAsString());
        JsonNode page = tree(response.getContentAsString());
        assertPageShape(page, path + " " + params);
        return page;
    }

    private List<Long> listIds(String token, String path, Map<String, String> params) throws Exception {
        return ids(listPage(token, path, params));
    }

    private List<Long> ids(JsonNode page) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode row : page.path("content")) {
            ids.add(row.path("id").longValue());
        }
        return ids;
    }

    private void assertPageShape(JsonNode page, String label) {
        assertTrue(page.isObject(), label + " page object");
        assertEquals(PAGE_PROPERTIES, fieldNames(page), label + " page properties");
        assertTrue(page.path("content").isArray(), label + " content array");
        for (JsonNode row : page.path("content")) {
            assertTrue(row.isObject(), label + " content row object");
        }
        assertTrue(page.path("page").isIntegralNumber(), label + " page integral number");
        assertTrue(page.path("size").isIntegralNumber(), label + " size integral number");
        assertTrue(page.path("totalElements").isIntegralNumber(), label + " totalElements integral number");
        assertTrue(page.path("totalPages").isIntegralNumber(), label + " totalPages integral number");
    }

    private void assertErrorShape(JsonNode error, String label) {
        assertTrue(error.isObject(), label + " error object");
        assertEquals(ERROR_PROPERTIES, fieldNames(error), label + " error properties");
        assertTrue(error.path("status").isIntegralNumber(), label + " status integral number");
        assertTrue(error.path("message").isTextual(), label + " message text");
        assertTrue(error.path("fieldErrors").isObject(), label + " fieldErrors object");
    }

    private Set<String> fieldNames(JsonNode node) {
        Set<String> names = new LinkedHashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private JsonNode tree(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception exception) {
            throw new AssertionError("Response could not be parsed as JSON", exception);
        }
    }

    private long createPilot(String name, String description, String registration) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", description);
        body.put("registration", registration);
        String response = mockMvc.perform(json(post("/api/pilots"), adminToken)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private void addManager(String token, long pilotId, long userId) throws Exception {
        mockMvc.perform(json(post("/api/pilots/{id}/managers", pilotId), token)
                        .content(MAPPER.writeValueAsString(Map.of("userId", userId))))
                .andExpect(status().isOk());
    }

    private long createModel(long pilotId, String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("name", name);
        body.put("status", "READY");
        body.put("type", "PLANE");
        String response = mockMvc.perform(json(post("/api/models"), adminToken)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private long createAirfield(String name, String madbId, String visibility, Long ownerPilotId)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("latitude", 47.5);
        body.put("longitude", 11.25);
        body.put("visibility", visibility);
        if (madbId != null) {
            body.put("madbId", madbId);
        }
        if (ownerPilotId != null) {
            body.put("ownerPilotId", ownerPilotId);
        }
        String response = mockMvc.perform(json(post("/api/airfields"), adminToken)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private void shareAirfield(String token, long airfieldId, long pilotId) throws Exception {
        mockMvc.perform(json(post("/api/airfields/{id}/shares", airfieldId), token)
                        .content(MAPPER.writeValueAsString(Map.of("pilotId", pilotId))))
                .andExpect(status().isOk());
    }

    private long createBattery(long pilotId, String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("name", name);
        body.put("cellCount", 3);
        body.put("capacity", 2200);
        body.put("cRating", 20);
        String response = mockMvc.perform(json(post("/api/batteries"), adminToken)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private long createFlight(long pilotId, long modelId, long airfieldId, List<Long> batteryIds,
            String event, String weather, String takeoffAt, int durationSeconds) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("modelId", modelId);
        body.put("airfieldId", airfieldId);
        body.put("batteryIds", batteryIds);
        body.put("takeoffAt", takeoffAt);
        body.put("durationSeconds", durationSeconds);
        body.put("takeoffLandingCount", 1);
        body.put("event", event);
        body.put("weather", weather);
        String response = mockMvc.perform(json(post("/api/flights"), adminToken)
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

    private void role(String token, long userId, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), token)
                        .content(MAPPER.writeValueAsString(Map.of("role", role))))
                .andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token);
    }

    private record Account(String username, long userId) {
    }
}
