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
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-flight-statistics;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FlightStatisticsApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "StrongTestPassword123!";
    private static final String STATISTICS_PATH = "/api/flight-statistics";
    private static final String PARSE_ERROR = "Request could not be parsed";
    private static final String RANGE_ERROR = "fromDate must not be after toDate";
    private static final String OPERATION_DESCRIPTION = "Returns headline totals, a flight timeline, duration "
            + "distribution, time patterns, rankings, battery usage, and year-over-year statistics for the matching "
            + "flights. All authenticated roles can read it; airfields the caller cannot read are grouped as one "
            + "hidden entry in airfield rankings. The response is a single aggregate object and is not paginated.";
    private static final String MAXIMUM_DESCRIPTION = "Exclusive upper bound in seconds; null only for the final "
            + "open-ended bucket.";
    private static final String AIRFIELD_ID_DESCRIPTION = "Readable airfield ID; null only for the combined "
            + "hidden-airfield entry.";
    private static final String AIRFIELD_NAME_DESCRIPTION = "Readable airfield name; null only for the combined "
            + "hidden-airfield entry.";
    private static final String AVERAGE_PACKS_DESCRIPTION = "Mean number of distinct batteries per matching flight, "
            + "rounded half up to two decimal places; 0 when no flights match.";
    private static final Map<String, String> PARAMETER_DESCRIPTIONS = parameterDescriptions();
    private static final List<FlightRow> FLIGHT_ROWS = List.of(
            row(0, 0, 0, "2023-12-30T10:00:00Z", 1, 1),
            row(0, 0, 0, "2023-12-30T23:30:00Z", 59, 1, 0),
            row(0, 0, 1, "2023-12-31T00:00:00Z", 60, 2, 0, 1),
            row(1, 1, 0, "2023-12-31T23:59:59.999999Z", 119, 1, 2),
            row(1, 1, 2, "2025-01-01T00:00:00Z", 120, 1),
            row(1, 1, 2, "2025-01-01T05:00:00Z", 299, 3, 2),
            row(2, 2, 3, "2025-01-01T12:00:00Z", 300, 1, 3),
            row(2, 2, 3, "2025-01-02T00:00:00Z", 599, 1, 3),
            row(2, 2, 0, "2025-01-02T06:15:00Z", 600, 1),
            row(0, 3, 0, "2025-01-02T23:59:59.999999Z", 899, 1, 0),
            row(0, 3, 0, "2025-01-03T10:00:00Z", 900, 2, 1),
            row(0, 3, 1, "2025-01-03T11:00:00Z", 1799, 1, 0, 1),
            row(1, 3, 0, "2025-01-04T10:00:00Z", 1800, 1, 2),
            row(1, 3, 3, "2025-01-04T12:00:00Z", 3599, 1),
            row(2, 2, 3, "2025-01-05T10:00:00Z", 3600, 1, 3),
            row(2, 2, 0, "2025-01-05T11:00:00Z", 3601, 1, 3),
            row(0, 0, 0, "2025-01-05T12:00:00Z", 100, 1, 0),
            row(0, 0, 0, "2025-01-05T13:00:00Z", 101, 1, 1),
            row(0, 0, 2, "2025-01-06T00:00:00Z", 100, 1, 0, 1),
            row(1, 1, 0, "2025-01-06T10:00:00Z", 100, 1, 2),
            row(2, 2, 3, "2025-01-06T23:00:00Z", 50, 1, 3),
            row(2, 2, 0, "2025-01-07T01:00:00Z", 25, 1),
            row(0, 3, 0, "2025-01-07T02:00:00Z", 3600, 1, 0),
            row(1, 3, 3, "2025-01-07T03:00:00Z", 1800, 1, 2),
            row(1, 3, 0, "2025-01-07T04:00:00Z", 1, 1),
            row(2, 2, 3, "2025-01-07T23:30:00Z", 30, 1, 3),
            row(3, 4, 4, "2025-01-08T10:00:00Z", 100, 1),
            row(3, 4, 5, "2025-01-08T11:00:00Z", 100, 1),
            row(3, 4, 6, "2025-01-08T12:00:00Z", 200, 1));

    @Autowired
    private MockMvc mockMvc;

    private String adminToken;
    private String pilotToken;
    private String viewerToken;
    private final long[] pilotIds = new long[4];
    private final long[] modelIds = new long[5];
    private final long[] airfieldIds = new long[7];
    private final long[] batteryIds = new long[4];
    private final long[] flightIds = new long[FLIGHT_ROWS.size()];
    private final String[] pilotNames = {"Statistics Alpha Pilot", "Statistics Bravo Pilot",
        "Statistics Charlie Pilot", "Statistics Delta Pilot"};
    private final String[] modelNames = {"Statistics Alpha Model", "Statistics Bravo Model",
        "Statistics Charlie Model", "Statistics Shared Model", "Statistics Delta Model"};
    private final String[] airfieldNames = {"Statistics Public Field", "Statistics Hidden Owner Field",
        "Statistics Shared Private Field", "Statistics Public Field Two", "Statistics Tie Public Field",
        "Statistics Tie Hidden Field", "Statistics Tie Shared Field"};

    @BeforeAll
    void createSyntheticFixture() throws Exception {
        adminToken = loginAdmin();
        Account pilotAccount = createAccount("statistics-pilot");
        Account viewerAccount = createAccount("statistics-viewer");
        role(adminToken, pilotAccount.userId(), "PILOT");
        role(adminToken, viewerAccount.userId(), "VIEWER");
        pilotToken = login(pilotAccount.username(), PASSWORD);
        viewerToken = login(viewerAccount.username(), PASSWORD);
        createPilots(pilotAccount);
        createModels();
        createAirfields();
        createBatteries();
        createFlights();
        retireBattery(adminToken, batteryIds[3]);
    }

    @Test
    void statisticsMetricsMatchTheFullDatasetForEveryRoleAndReadOnly() throws Exception {
        String flightsBefore = listBody(adminToken, "/api/flights?size=100");
        String pilotsBefore = listBody(adminToken, "/api/pilots?size=100");
        String auditBefore = listBody(adminToken, "/api/flights/" + flightIds[0] + "/audit?size=100");

        Map<String, JsonNode> responses = new LinkedHashMap<>();
        Map<String, Set<Integer>> hidden = Map.of("ADMIN", Set.of(), "PILOT", Set.of(1, 5),
                "VIEWER", Set.of(1, 2, 5, 6));
        Map<String, String> tokens = Map.of("ADMIN", adminToken, "PILOT", pilotToken, "VIEWER", viewerToken);
        for (String role : List.of("ADMIN", "PILOT", "VIEWER")) {
            JsonNode response = statisticsOk(tokens.get(role), Map.of());
            responses.put(role, response);
            assertCompleteStatistics(response, FLIGHT_ROWS, hidden.get(role), role + " unfiltered");
        }

        JsonNode admin = responses.get("ADMIN");
        JsonNode summary = admin.path("summary");
        assertIntegral(summary.path("flightCount"), 29, "flightCount");
        assertIntegral(summary.path("totalDurationSeconds"), 24662, "totalDurationSeconds");
        assertIntegral(summary.path("averageDurationSeconds"), 850, "averageDurationSeconds");
        assertIntegral(summary.path("medianDurationSeconds"), 120, "medianDurationSeconds");
        assertIntegral(summary.path("totalTakeoffs"), 33, "totalTakeoffs");
        assertIntegral(summary.path("totalLandings"), 33, "totalLandings");
        JsonNode distribution = admin.path("durationDistribution");
        assertIntegral(distribution.path("shortestDurationSeconds"), 1, "shortestDurationSeconds");
        assertIntegral(distribution.path("longestDurationSeconds"), 3601, "longestDurationSeconds");
        assertIntegral(distribution.path("p10Seconds"), 29, "p10Seconds");
        assertIntegral(distribution.path("p25Seconds"), 100, "p25Seconds");
        assertIntegral(distribution.path("p50Seconds"), 120, "p50Seconds");
        assertIntegral(distribution.path("p75Seconds"), 900, "p75Seconds");
        assertIntegral(distribution.path("p90Seconds"), 3599, "p90Seconds");
        assertEquals(summary.path("medianDurationSeconds"), distribution.path("p50Seconds"), "p50 equals median");
        assertEquals(List.of(6L, 8L, 3L, 2L, 2L, 2L, 3L, 3L), integralList(distribution.path("histogram"),
                "flights"), "histogram bucket counts");
        assertEquals(List.of("Under 1 min", "1 to under 2 min", "2 to under 5 min", "5 to under 10 min",
                "10 to under 15 min", "15 to under 30 min", "30 to under 60 min", "60 min or more"),
                textList(distribution.path("histogram"), "label"), "histogram bucket labels");

        JsonNode timeline = admin.path("timeline");
        assertEquals(376, timeline.path("daily").size(), "daily timeline entry count");
        assertEquals("2023-12-30", timeline.path("daily").path(0).path("date").asText(), "first daily date");
        assertIntegral(timeline.path("daily").path(0).path("flights"), 2, "first daily flights");
        assertEquals("2023-12-31", timeline.path("daily").path(1).path("date").asText(), "second daily date");
        assertIntegral(timeline.path("daily").path(1).path("flights"), 2, "second daily flights");
        assertEquals("2024-01-01", timeline.path("daily").path(2).path("date").asText(), "first zero daily date");
        assertIntegral(timeline.path("daily").path(2).path("flights"), 0, "zero daily flights");
        assertEquals("2025-01-08", timeline.path("daily").path(375).path("date").asText(), "last daily date");
        assertIntegral(timeline.path("daily").path(375).path("flights"), 3, "last daily flights");
        assertEquals(14, timeline.path("monthly").size(), "monthly timeline entry count");
        assertIntegral(timeline.path("monthly").path(0).path("year"), 2023, "first monthly year");
        assertIntegral(timeline.path("monthly").path(0).path("month"), 12, "first monthly month");
        assertIntegral(timeline.path("monthly").path(0).path("flights"), 4, "first monthly flights");
        assertIntegral(timeline.path("monthly").path(0).path("totalDurationSeconds"), 239, "first monthly time");
        assertIntegral(timeline.path("monthly").path(6).path("flights"), 0, "zero monthly flights");
        assertIntegral(timeline.path("monthly").path(13).path("year"), 2025, "last monthly year");
        assertIntegral(timeline.path("monthly").path(13).path("month"), 1, "last monthly month");
        assertIntegral(timeline.path("monthly").path(13).path("flights"), 25, "last monthly flights");
        assertIntegral(timeline.path("monthly").path(13).path("totalDurationSeconds"), 24423,
                "last monthly time");

        JsonNode patterns = admin.path("timePatterns");
        assertEquals(List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"),
                periodKeys(patterns.path("weekdays")), "weekday keys");
        assertEquals(List.of(3L, 5L, 6L, 3L, 2L, 4L, 6L), periodFlights(patterns.path("weekdays")),
                "weekday flight sums");
        assertEquals(List.of(250L, 5456L, 1119L, 2098L, 2699L, 5459L, 7581L),
                periodDurations(patterns.path("weekdays")), "weekday duration sums");
        assertEquals(24, patterns.path("hours").size(), "hour group count");
        assertEquals("0", patterns.path("hours").path(0).path("key").asText(), "first hour key");
        assertEquals("23", patterns.path("hours").path(23).path("key").asText(), "last hour key");
        assertEquals(List.of(4L, 1L, 1L, 1L, 1L, 1L, 1L, 0L, 0L, 0L, 6L, 3L, 4L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L,
                0L, 5L), periodFlights(patterns.path("hours")), "hour flight sums");
        assertEquals(12, patterns.path("months").size(), "month group count");
        assertEquals("1", patterns.path("months").path(0).path("key").asText(), "first month key");
        assertEquals("12", patterns.path("months").path(11).path("key").asText(), "last month key");
        assertEquals(List.of(25L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 4L),
                periodFlights(patterns.path("months")), "month flight sums");

        JsonNode rankings = admin.path("rankings");
        assertEquals(List.of(pilotIds[0], pilotIds[2], pilotIds[1], pilotIds[3]), rankingIds(rankings, "pilots"),
                "pilot ranking order");
        assertEquals(List.of(modelIds[3], modelIds[2], modelIds[0], modelIds[1], modelIds[4]),
                rankingIds(rankings, "models"), "model ranking order");
        assertEquals(List.of(airfieldIds[0], airfieldIds[3], airfieldIds[2], airfieldIds[1], airfieldIds[6],
                airfieldIds[4], airfieldIds[5]), airfieldRankingIds(rankings), "airfield ranking order");

        JsonNode batteryUsage = admin.path("batteryUsage");
        assertIntegral(batteryUsage.path("totalBatteryPacks"), 23, "totalBatteryPacks");
        assertDecimal(batteryUsage.path("averageBatteryPacksPerFlight"), "0.79",
                "averageBatteryPacksPerFlight");
        assertEquals(List.of(batteryIds[0], batteryIds[3], batteryIds[2], batteryIds[1]),
                batteryIds(batteryUsage), "battery usage order");
        assertEquals(List.of(7L, 6L, 5L, 5L), batteryFlights(batteryUsage), "battery usage flights");
        assertEquals(List.of(6617L, 8180L, 4118L, 2960L), batteryDurations(batteryUsage),
                "battery usage durations");

        JsonNode years = admin.path("yearOverYear").path("years");
        assertEquals(3, years.size(), "year entries");
        assertEquals(List.of(2023L, 2024L, 2025L), integralList(years, "year"), "year keys");
        assertEquals(List.of(4L, 0L, 25L), integralList(years, "flights"), "year flights");
        assertEquals(List.of(239L, 0L, 24423L), integralList(years, "totalDurationSeconds"), "year durations");
        for (JsonNode year : years) {
            assertEquals(12, year.path("months").size(), "year months");
            assertEquals(1, year.path("months").path(0).path("month").intValue(), "year first month");
            assertEquals(12, year.path("months").path(11).path("month").intValue(), "year last month");
        }

        for (String role : List.of("PILOT", "VIEWER")) {
            JsonNode response = responses.get(role);
            for (String section : List.of("summary", "timeline", "durationDistribution", "timePatterns",
                    "batteryUsage", "yearOverYear")) {
                assertEquals(admin.path(section), response.path(section), role + " " + section + " parity");
            }
            assertEquals(admin.path("rankings").path("pilots"), response.path("rankings").path("pilots"),
                    role + " pilot ranking parity");
            assertEquals(admin.path("rankings").path("models"), response.path("rankings").path("models"),
                    role + " model ranking parity");
        }

        mockMvc.perform(get(STATISTICS_PATH)).andExpect(status().isUnauthorized());
        String unauthenticated = mockMvc.perform(get(STATISTICS_PATH)).andReturn().getResponse()
                .getContentAsString();
        assertApiError(tree(unauthenticated), 401, "Authentication required");

        assertEquals(flightsBefore, listBody(adminToken, "/api/flights?size=100"), "flights unchanged");
        assertEquals(pilotsBefore, listBody(adminToken, "/api/pilots?size=100"), "pilots unchanged");
        assertEquals(auditBefore, listBody(adminToken, "/api/flights/" + flightIds[0] + "/audit?size=100"),
                "flight audit unchanged");
    }

    @Test
    void filtersSelectExactSubsetsAndBlankValuesApplyNoFilter() throws Exception {
        assertFilter(Map.of("pilotId", String.valueOf(pilotIds[0])), subset(0, null, null, null, null, null));
        JsonNode p1 = statisticsOk(adminToken, Map.of("pilotId", String.valueOf(pilotIds[0])));
        assertIntegral(p1.path("summary").path("flightCount"), 10, "P1 flightCount");
        assertIntegral(p1.path("summary").path("totalDurationSeconds"), 7619, "P1 totalDurationSeconds");
        assertIntegral(p1.path("summary").path("averageDurationSeconds"), 762, "P1 averageDurationSeconds");
        assertIntegral(p1.path("summary").path("medianDurationSeconds"), 101, "P1 median");
        assertIntegral(p1.path("durationDistribution").path("p10Seconds"), 53, "P1 p10");
        assertIntegral(p1.path("durationDistribution").path("p25Seconds"), 70, "P1 p25");
        assertIntegral(p1.path("durationDistribution").path("p75Seconds"), 900, "P1 p75");
        assertIntegral(p1.path("durationDistribution").path("p90Seconds"), 1979, "P1 p90");
        assertEquals(List.of(2L, 4L, 0L, 0L, 1L, 2L, 0L, 1L),
                integralList(p1.path("durationDistribution").path("histogram"), "flights"), "P1 histogram");
        assertDecimal(p1.path("batteryUsage").path("averageBatteryPacksPerFlight"), "1.20", "P1 battery average");

        assertFilter(Map.of("modelId", String.valueOf(modelIds[3])), subset(null, 3, null, null, null, null));
        JsonNode m4 = statisticsOk(adminToken, Map.of("modelId", String.valueOf(modelIds[3])));
        assertIntegral(m4.path("summary").path("flightCount"), 8, "M4 flightCount");
        assertIntegral(m4.path("summary").path("totalDurationSeconds"), 14398, "M4 totalDurationSeconds");
        assertIntegral(m4.path("summary").path("averageDurationSeconds"), 1800, "M4 averageDurationSeconds");
        assertIntegral(m4.path("summary").path("medianDurationSeconds"), 1800, "M4 median");
        assertDecimal(m4.path("batteryUsage").path("averageBatteryPacksPerFlight"), "0.88", "M4 battery average");

        assertFilter(Map.of("airfieldId", String.valueOf(airfieldIds[0])), subset(null, null, 0, null, null, null));
        JsonNode a1 = statisticsOk(adminToken, Map.of("airfieldId", String.valueOf(airfieldIds[0])));
        assertIntegral(a1.path("summary").path("flightCount"), 14, "A1 flightCount");
        assertIntegral(a1.path("summary").path("totalDurationSeconds"), 11906, "A1 totalDurationSeconds");

        assertFilter(Map.of("batteryId", String.valueOf(batteryIds[0])), subset(null, null, null, 0, null, null));
        JsonNode b1 = statisticsOk(adminToken, Map.of("batteryId", String.valueOf(batteryIds[0])));
        assertIntegral(b1.path("summary").path("flightCount"), 7, "B1 multi-battery flight counted once");
        assertIntegral(b1.path("summary").path("totalDurationSeconds"), 6617, "B1 totalDurationSeconds");

        assertFilter(Map.of("pilotId", String.valueOf(pilotIds[1])), subset(1, null, null, null, null, null));
        JsonNode p2 = statisticsOk(adminToken, Map.of("pilotId", String.valueOf(pilotIds[1])));
        assertDecimal(p2.path("batteryUsage").path("averageBatteryPacksPerFlight"), "0.63",
                "P2 half-up battery average");

        assertFilter(Map.of("pilotId", String.valueOf(pilotIds[0]), "modelId", String.valueOf(modelIds[3])),
                subset(0, 3, null, null, null, null));
        JsonNode p1m4 = statisticsOk(adminToken,
                Map.of("pilotId", String.valueOf(pilotIds[0]), "modelId", String.valueOf(modelIds[3])));
        assertIntegral(p1m4.path("summary").path("flightCount"), 4, "P1 M4 flightCount");
        assertIntegral(p1m4.path("summary").path("totalDurationSeconds"), 7198, "P1 M4 totalDurationSeconds");

        assertFilter(Map.of("pilotId", String.valueOf(pilotIds[0]), "airfieldId",
                String.valueOf(airfieldIds[1])), subset(0, null, 1, null, null, null));
        Map<String, String> allFilters = new LinkedHashMap<>();
        allFilters.put("pilotId", String.valueOf(pilotIds[1]));
        allFilters.put("modelId", String.valueOf(modelIds[3]));
        allFilters.put("airfieldId", String.valueOf(airfieldIds[0]));
        allFilters.put("batteryId", String.valueOf(batteryIds[2]));
        allFilters.put("fromDate", "2025-01-04");
        allFilters.put("toDate", "2025-01-04");
        assertFilter(allFilters, subset(1, 3, 0, 2, "2025-01-04", "2025-01-04"));
        JsonNode combined = statisticsOk(adminToken, allFilters);
        assertIntegral(combined.path("summary").path("flightCount"), 1, "combined flightCount");
        assertIntegral(combined.path("summary").path("totalDurationSeconds"), 1800, "combined total");

        assertFilter(Map.of("fromDate", "2023-12-31", "toDate", "2023-12-31"),
                subset(null, null, null, null, "2023-12-31", "2023-12-31"));
        JsonNode day = statisticsOk(adminToken, Map.of("fromDate", "2023-12-31", "toDate", "2023-12-31"));
        assertIntegral(day.path("summary").path("flightCount"), 2, "inclusive UTC date boundaries");
        assertIntegral(day.path("summary").path("totalDurationSeconds"), 179, "inclusive boundary total");
        assertFilter(Map.of("fromDate", "2025-01-01"), subset(null, null, null, null, "2025-01-01", null));
        JsonNode from = statisticsOk(adminToken, Map.of("fromDate", "2025-01-01"));
        assertIntegral(from.path("summary").path("flightCount"), 25, "fromDate flightCount");
        assertIntegral(from.path("summary").path("totalDurationSeconds"), 24423, "fromDate total");
        assertFilter(Map.of("toDate", "2023-12-31"), subset(null, null, null, null, null, "2023-12-31"));
        JsonNode to = statisticsOk(adminToken, Map.of("toDate", "2023-12-31"));
        assertIntegral(to.path("summary").path("flightCount"), 4, "toDate flightCount");
        assertIntegral(to.path("summary").path("totalDurationSeconds"), 239, "toDate total");
        assertFilter(Map.of("fromDate", "2025-01-07", "toDate", "2025-01-08"),
                subset(null, null, null, null, "2025-01-07", "2025-01-08"));
        JsonNode lastMicros = statisticsOk(adminToken, Map.of("fromDate", "2025-01-07", "toDate", "2025-01-08"));
        assertIntegral(lastMicros.path("summary").path("flightCount"), 8, "last microsecond boundary count");
        assertIntegral(lastMicros.path("summary").path("totalDurationSeconds"), 5856,
                "last microsecond boundary total");

        Map<String, String> blank = new LinkedHashMap<>();
        for (String name : List.of("pilotId", "modelId", "airfieldId", "batteryId", "fromDate", "toDate")) {
            blank.put(name, "");
        }
        JsonNode blankResponse = statisticsOk(adminToken, blank);
        assertEquals(statisticsOk(adminToken, Map.of()), blankResponse, "blank query values apply no filter");
        assertIntegral(blankResponse.path("summary").path("flightCount"), 29, "blank filter flightCount");

        Map<String, String> zeroBatteryFilters = new LinkedHashMap<>();
        zeroBatteryFilters.put("pilotId", String.valueOf(pilotIds[1]));
        zeroBatteryFilters.put("modelId", String.valueOf(modelIds[3]));
        zeroBatteryFilters.put("airfieldId", String.valueOf(airfieldIds[0]));
        zeroBatteryFilters.put("fromDate", "2025-01-07");
        zeroBatteryFilters.put("toDate", "2025-01-07");
        JsonNode zeroBattery = statisticsOk(adminToken, zeroBatteryFilters);
        assertIntegral(zeroBattery.path("summary").path("flightCount"), 1, "no-battery flight count");
        assertIntegral(zeroBattery.path("batteryUsage").path("totalBatteryPacks"), 0, "no-battery packs");
        assertDecimal(zeroBattery.path("batteryUsage").path("averageBatteryPacksPerFlight"), "0",
                "no-battery average");
        assertEquals(0, zeroBattery.path("batteryUsage").path("batteries").size(), "no-battery list");
    }

    @Test
    void invalidParametersReturnStandardErrorsAndUnknownOrEmptyResultsAreZeroShaped() throws Exception {
        assertBadRequest(Map.of("fromDate", "2025-01-02", "toDate", "2025-01-01"), RANGE_ERROR);
        for (Map<String, String> invalid : List.of(
                Map.of("pilotId", "abc"), Map.of("modelId", "12.5"), Map.of("airfieldId", "x"),
                Map.of("batteryId", "1x"), Map.of("fromDate", "2025-02-30"), Map.of("toDate", "not-a-date"))) {
            assertBadRequest(invalid, PARSE_ERROR);
        }
        for (String role : List.of("ADMIN", "PILOT", "VIEWER")) {
            String token = Map.of("ADMIN", adminToken, "PILOT", pilotToken, "VIEWER", viewerToken).get(role);
            for (String parameter : List.of("pilotId", "modelId", "airfieldId", "batteryId")) {
                JsonNode unknown = statisticsOk(token, Map.of(parameter, "999999"));
                assertCompleteStatistics(unknown, List.of(), Set.of(), role + " unknown " + parameter);
            }
            JsonNode emptyDate = statisticsOk(token, Map.of("fromDate", "2030-01-01"));
            assertCompleteStatistics(emptyDate, List.of(), Set.of(), role + " empty date range");
        }
    }

    @Test
    void hiddenAirfieldsAreGroupedWithoutLeakingIdentity() throws Exception {
        List<FlightRow> rows = subset(3, null, null, null, null, null);
        Map<String, String> query = Map.of("pilotId", String.valueOf(pilotIds[3]));
        Map<String, String> tokens = Map.of("ADMIN", adminToken, "PILOT", pilotToken, "VIEWER", viewerToken);
        Map<String, Set<Integer>> hidden = Map.of("ADMIN", Set.of(), "PILOT", Set.of(5),
                "VIEWER", Set.of(5, 6));
        for (String role : List.of("ADMIN", "PILOT", "VIEWER")) {
            String body = statisticsRaw(tokens.get(role), query);
            JsonNode response = tree(body);
            assertCompleteStatistics(response, rows, hidden.get(role), role + " hidden airfield filter");
            assertIntegral(response.path("summary").path("flightCount"), 3,
                    role + " hidden flights included in F1 count");
            assertIntegral(response.path("summary").path("totalDurationSeconds"), 400,
                    role + " hidden flights included in F1 time");
            assertIntegral(response.path("summary").path("totalTakeoffs"), 3, role + " hidden F1 takeoffs");
            assertEquals(1, response.path("timeline").path("daily").size(), role + " hidden F2 daily entry");
            assertIntegral(response.path("timeline").path("daily").path(0).path("flights"), 3,
                    role + " hidden flights included in F2");
            long histogramTotal = response.path("durationDistribution").path("histogram").findValuesAsText(
                    "flights").stream().mapToLong(Long::parseLong).sum();
            assertEquals(3, histogramTotal, role + " hidden flights included in F3 histogram");
            assertIntegral(response.path("durationDistribution").path("longestDurationSeconds"), 200,
                    role + " hidden F3 longest");
            assertEquals(3, periodFlights(response.path("timePatterns").path("weekdays")).stream()
                    .mapToLong(Long::longValue).sum(), role + " hidden flights included in F4");
            assertIntegral(response.path("timePatterns").path("weekdays").path(2).path("flights"), 3,
                    role + " hidden flights included in F4 Wednesday");
            assertEquals(0, response.path("batteryUsage").path("totalBatteryPacks").intValue(),
                    role + " hidden F6 packs");
            assertDecimal(response.path("batteryUsage").path("averageBatteryPacksPerFlight"), "0",
                    role + " hidden F6 average");
            assertIntegral(response.path("yearOverYear").path("years").path(0).path("flights"), 3,
                    role + " hidden flights included in F7");
            assertIntegral(response.path("yearOverYear").path("years").path(0)
                    .path("totalDurationSeconds"), 400, role + " hidden F7 time");

            JsonNode airfields = response.path("rankings").path("airfields");
            if (role.equals("ADMIN")) {
                assertEquals(List.of(airfieldIds[6], airfieldIds[4], airfieldIds[5]), airfieldIds(airfields),
                        "ADMIN separate readable airfield entries");
                assertEquals(List.of(airfieldNames[6], airfieldNames[4], airfieldNames[5]),
                        airfieldNames(airfields), "ADMIN real airfield names");
            } else if (role.equals("PILOT")) {
                assertEquals(3, airfields.size(), "PILOT airfield entries");
                assertEquals(airfieldIds[6], airfields.path(0).path("airfieldId").longValue(),
                        "PILOT readable shared airfield first");
                assertIntegral(airfields.path(1).path("airfieldId"), airfieldIds[4], "PILOT readable public id");
                assertTrue(airfields.path(1).path("airfieldId").isIntegralNumber(), "PILOT readable id type");
                assertEquals(airfieldNames[4], airfields.path(1).path("name").asText(), "PILOT readable name");
                assertTrue(airfields.path(2).path("airfieldId").isNull(), "PILOT hidden id is null");
                assertTrue(airfields.path(2).path("name").isNull(), "PILOT hidden name is null");
                assertIntegral(airfields.path(2).path("flights"), 1, "PILOT hidden flights");
                assertIntegral(airfields.path(2).path("totalDurationSeconds"), 100, "PILOT hidden time");
            } else {
                assertEquals(2, airfields.size(), "VIEWER airfield entries");
                assertTrue(airfields.path(0).path("airfieldId").isNull(), "VIEWER hidden id is null");
                assertTrue(airfields.path(0).path("name").isNull(), "VIEWER hidden name is null");
                assertIntegral(airfields.path(0).path("flights"), 2, "VIEWER hidden combined flights");
                assertIntegral(airfields.path(0).path("totalDurationSeconds"), 300,
                        "VIEWER hidden combined time");
                assertIntegral(airfields.path(1).path("airfieldId"), airfieldIds[4], "VIEWER public id");
            }
            if (!role.equals("ADMIN")) {
                boolean viewer = role.equals("VIEWER");
                Set<Long> hiddenIds = viewer
                        ? Set.of(airfieldIds[5], airfieldIds[6]) : Set.of(airfieldIds[5]);
                Set<String> hiddenNames = viewer
                        ? Set.of(airfieldNames[5], airfieldNames[6]) : Set.of(airfieldNames[5]);
                List<String> hiddenCoordinates = viewer
                        ? List.of("48.6", "15.7", "48.7", "15.8") : List.of("48.6", "15.7");
                for (String hiddenName : hiddenNames) {
                    assertFalse(body.contains(hiddenName), role + " body must not leak hidden airfield name");
                }
                for (String coordinate : hiddenCoordinates) {
                    assertFalse(body.contains(coordinate),
                            role + " body must not leak hidden airfield coordinate " + coordinate);
                }
                for (Long hiddenId : hiddenIds) {
                    assertFalse(body.contains("/api/airfields/" + hiddenId),
                            role + " body must not leak hidden airfield link");
                }
                assertNoHiddenIdentity(response, hiddenIds, hiddenNames, role + " hidden identity scan");
            }
        }

        Map<String, String> unknownQuery = Map.of("airfieldId", "999999");
        JsonNode adminUnknown = statisticsOk(adminToken, unknownQuery);
        assertCompleteStatistics(adminUnknown, List.of(), Set.of(), "ADMIN unknown airfield filter");
        for (String role : List.of("PILOT", "VIEWER")) {
            String token = role.equals("PILOT") ? pilotToken : viewerToken;
            JsonNode unknown = statisticsOk(token, unknownQuery);
            assertCompleteStatistics(unknown, List.of(), Set.of(), role + " unknown airfield filter");
            JsonNode unreadable = statisticsOk(token, Map.of("airfieldId", String.valueOf(airfieldIds[5])));
            assertEquals(unknown, unreadable, role + " unreadable airfield filter matches unknown shape");
            assertCompleteStatistics(unreadable, List.of(), Set.of(), role + " unreadable airfield filter");
        }
        JsonNode viewerShared = statisticsOk(viewerToken, Map.of("airfieldId", String.valueOf(airfieldIds[6])));
        assertEquals(adminUnknown, viewerShared, "VIEWER unreadable shared airfield filter matches unknown");
        JsonNode adminPrivate = statisticsOk(adminToken, Map.of("airfieldId", String.valueOf(airfieldIds[5])));
        assertIntegral(adminPrivate.path("summary").path("flightCount"), 1, "ADMIN reads private airfield filter");
        assertIntegral(adminPrivate.path("summary").path("totalDurationSeconds"), 100,
                "ADMIN private airfield filter time");
    }

    @Test
    void openApiContractDescribesStatisticsEndpointAndSchemasExactly() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode operation = tree(document).path("paths").path(STATISTICS_PATH).path("get");
        assertTrue(operation.isObject(), "GET /api/flight-statistics must exist");
        assertEquals("getFlightStatistics", operation.path("operationId").asText(), "operationId");
        assertEquals(List.of("Statistics"), textValues(operation.path("tags")), "operation tags");
        assertEquals("Get aggregated flight statistics", operation.path("summary").asText(), "summary");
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
        List<String> expectedNames = List.of("pilotId", "modelId", "airfieldId", "batteryId", "fromDate", "toDate");
        assertEquals(expectedNames, parameterNames, "exact query parameter inventory");
        for (String name : expectedNames) {
            JsonNode parameter = parameters.get(name);
            assertEquals("query", parameter.path("in").asText(), name + " location");
            assertTrue(parameter.path("required").isBoolean(), name + " explicit required boolean");
            assertFalse(parameter.path("required").booleanValue(), name + " required");
            assertEquals(PARAMETER_DESCRIPTIONS.get(name), parameter.path("description").asText(),
                    name + " parameter description");
            JsonNode schema = parameter.path("schema");
            if (name.endsWith("Id")) {
                assertEquals("integer", schema.path("type").asText(), name + " type");
                assertEquals("int64", schema.path("format").asText(), name + " format");
            } else {
                assertEquals("string", schema.path("type").asText(), name + " type");
                assertEquals("date", schema.path("format").asText(), name + " format");
            }
        }
        JsonNode responses = operation.path("responses");
        assertEquals(Set.of("200", "400", "401"), fieldNames(responses), "exact response status inventory");
        assertEquals("#/components/schemas/FlightStatisticsResponse",
                responses.path("200").path("content").path("application/json").path("schema").path("$ref").asText(),
                "200 response schema");
        for (String status : List.of("400", "401")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    responses.path(status).path("content").path("application/json").path("schema").path("$ref")
                            .asText(), status + " response schema");
        }
        assertFalse(responses.has("403"), "no 403 documented");
        assertFalse(responses.has("404"), "no 404 documented");
        assertFalse(responses.has("409"), "no 409 documented");

        JsonNode schemas = tree(document).path("components").path("schemas");
        assertSchema(schemas, "FlightStatisticsResponse", Set.of("summary", "timeline", "durationDistribution",
                "timePatterns", "rankings", "batteryUsage", "yearOverYear"), Set.of(),
                Map.of("summary", "#/components/schemas/FlightStatisticsSummaryResponse",
                        "timeline", "#/components/schemas/FlightStatisticsTimelineResponse",
                        "durationDistribution",
                        "#/components/schemas/FlightStatisticsDurationDistributionResponse",
                        "timePatterns", "#/components/schemas/FlightStatisticsTimePatternsResponse",
                        "rankings", "#/components/schemas/FlightStatisticsRankingsResponse",
                        "batteryUsage", "#/components/schemas/FlightStatisticsBatteryUsageResponse",
                        "yearOverYear", "#/components/schemas/FlightStatisticsYearOverYearResponse"));
        assertSchema(schemas, "FlightStatisticsSummaryResponse", Set.of("flightCount", "totalDurationSeconds",
                "averageDurationSeconds", "medianDurationSeconds", "totalTakeoffs", "totalLandings"), Set.of(),
                Map.of());
        assertLongFields(schemas.path("FlightStatisticsSummaryResponse"), Set.of("flightCount",
                "totalDurationSeconds", "averageDurationSeconds", "medianDurationSeconds", "totalTakeoffs",
                "totalLandings"));
        assertSchema(schemas, "FlightStatisticsTimelineResponse", Set.of("daily", "monthly"), Set.of(),
                Map.of());
        assertArrayRef(schemas, "FlightStatisticsTimelineResponse", "daily",
                "#/components/schemas/FlightStatisticsDayResponse");
        assertArrayRef(schemas, "FlightStatisticsTimelineResponse", "monthly",
                "#/components/schemas/FlightStatisticsMonthResponse");
        assertSchema(schemas, "FlightStatisticsDayResponse", Set.of("date", "flights"), Set.of(), Map.of());
        assertProperty(schemas.path("FlightStatisticsDayResponse").path("properties").path("date"), "string",
                "date", null, null);
        assertLongFields(schemas.path("FlightStatisticsDayResponse"), Set.of("flights"));
        assertSchema(schemas, "FlightStatisticsMonthResponse", Set.of("year", "month", "flights",
                "totalDurationSeconds"), Set.of(), Map.of());
        assertProperty(schemas.path("FlightStatisticsMonthResponse").path("properties").path("year"), "integer",
                "int32", 1, null);
        assertProperty(schemas.path("FlightStatisticsMonthResponse").path("properties").path("month"), "integer",
                "int32", 1, 12);
        assertLongFields(schemas.path("FlightStatisticsMonthResponse"), Set.of("flights",
                "totalDurationSeconds"));
        assertSchema(schemas, "FlightStatisticsDurationDistributionResponse", Set.of("histogram",
                "shortestDurationSeconds", "longestDurationSeconds", "p10Seconds", "p25Seconds", "p50Seconds",
                "p75Seconds", "p90Seconds"), Set.of(), Map.of());
        assertArrayRef(schemas, "FlightStatisticsDurationDistributionResponse", "histogram",
                "#/components/schemas/FlightStatisticsDurationBucketResponse");
        assertLongFields(schemas.path("FlightStatisticsDurationDistributionResponse"), Set.of(
                "shortestDurationSeconds", "longestDurationSeconds", "p10Seconds", "p25Seconds", "p50Seconds",
                "p75Seconds", "p90Seconds"));
        assertSchema(schemas, "FlightStatisticsDurationBucketResponse", Set.of("label", "minimumSeconds",
                "maximumSeconds", "flights"), Set.of("maximumSeconds"), Map.of());
        JsonNode bucketProperties = schemas.path("FlightStatisticsDurationBucketResponse").path("properties");
        assertProperty(bucketProperties.path("label"), "string", null, null, null);
        assertLongFields(schemas.path("FlightStatisticsDurationBucketResponse"), Set.of("minimumSeconds",
                "flights"));
        JsonNode maximumSeconds = bucketProperties.path("maximumSeconds");
        assertEquals(Set.of("integer", "null"), textSet(maximumSeconds.path("type"), "maximumSeconds types"),
                "maximumSeconds types");
        assertEquals("int64", maximumSeconds.path("format").asText(), "maximumSeconds format");
        assertEquals(0, maximumSeconds.path("minimum").intValue(), "maximumSeconds minimum");
        assertEquals(MAXIMUM_DESCRIPTION, maximumSeconds.path("description").asText(),
                "maximumSeconds description");
        assertSchema(schemas, "FlightStatisticsTimePatternsResponse", Set.of("weekdays", "hours", "months"),
                Set.of(), Map.of());
        for (String field : List.of("weekdays", "hours", "months")) {
            assertArrayRef(schemas, "FlightStatisticsTimePatternsResponse", field,
                    "#/components/schemas/FlightStatisticsPeriodResponse");
        }
        assertSchema(schemas, "FlightStatisticsPeriodResponse", Set.of("key", "flights",
                "totalDurationSeconds"), Set.of(), Map.of());
        assertProperty(schemas.path("FlightStatisticsPeriodResponse").path("properties").path("key"), "string",
                null, null, null);
        assertLongFields(schemas.path("FlightStatisticsPeriodResponse"), Set.of("flights",
                "totalDurationSeconds"));
        assertSchema(schemas, "FlightStatisticsRankingsResponse", Set.of("pilots", "models", "airfields"),
                Set.of(), Map.of());
        assertArrayRef(schemas, "FlightStatisticsRankingsResponse", "pilots",
                "#/components/schemas/FlightStatisticsRankingResponse");
        assertArrayRef(schemas, "FlightStatisticsRankingsResponse", "models",
                "#/components/schemas/FlightStatisticsRankingResponse");
        assertArrayRef(schemas, "FlightStatisticsRankingsResponse", "airfields",
                "#/components/schemas/FlightStatisticsAirfieldRankingResponse");
        assertSchema(schemas, "FlightStatisticsRankingResponse", Set.of("id", "name", "flights",
                "totalDurationSeconds"), Set.of(), Map.of());
        assertProperty(schemas.path("FlightStatisticsRankingResponse").path("properties").path("name"), "string",
                null, null, null);
        JsonNode rankingId = schemas.path("FlightStatisticsRankingResponse").path("properties").path("id");
        assertEquals("integer", rankingId.path("type").asText(), "ranking id type");
        assertEquals("int64", rankingId.path("format").asText(), "ranking id format");
        assertEquals(0, rankingId.path("minimum").intValue(), "ranking id minimum");
        assertLongFields(schemas.path("FlightStatisticsRankingResponse"), Set.of("flights",
                "totalDurationSeconds"));
        assertSchema(schemas, "FlightStatisticsAirfieldRankingResponse", Set.of("airfieldId", "name", "flights",
                "totalDurationSeconds"), Set.of("airfieldId", "name"), Map.of());
        JsonNode airfieldProperties = schemas.path("FlightStatisticsAirfieldRankingResponse").path("properties");
        JsonNode airfieldId = airfieldProperties.path("airfieldId");
        assertEquals(Set.of("integer", "null"), textSet(airfieldId.path("type"), "airfieldId types"),
                "airfieldId types");
        assertEquals("int64", airfieldId.path("format").asText(), "airfieldId format");
        assertFalse(airfieldId.has("minimum"), "airfieldId must not set minimum");
        assertEquals(AIRFIELD_ID_DESCRIPTION, airfieldId.path("description").asText(), "airfieldId description");
        JsonNode airfieldName = airfieldProperties.path("name");
        assertEquals(Set.of("string", "null"), textSet(airfieldName.path("type"), "airfield name types"),
                "airfield name types");
        assertEquals(AIRFIELD_NAME_DESCRIPTION, airfieldName.path("description").asText(),
                "airfield name description");
        assertLongFields(schemas.path("FlightStatisticsAirfieldRankingResponse"), Set.of("flights",
                "totalDurationSeconds"));
        assertSchema(schemas, "FlightStatisticsBatteryUsageResponse", Set.of("totalBatteryPacks",
                "averageBatteryPacksPerFlight", "batteries"), Set.of(), Map.of());
        assertArrayRef(schemas, "FlightStatisticsBatteryUsageResponse", "batteries",
                "#/components/schemas/FlightStatisticsBatteryResponse");
        assertLongFields(schemas.path("FlightStatisticsBatteryUsageResponse"), Set.of("totalBatteryPacks"));
        JsonNode averagePacks = schemas.path("FlightStatisticsBatteryUsageResponse").path("properties")
                .path("averageBatteryPacksPerFlight");
        assertEquals("number", averagePacks.path("type").asText(), "average packs type");
        assertFalse(averagePacks.has("format"), "average packs must not set format");
        assertFalse(averagePacks.has("maximum"), "average packs must not set maximum");
        assertEquals(0, averagePacks.path("minimum").intValue(), "average packs minimum");
        assertEquals(AVERAGE_PACKS_DESCRIPTION, averagePacks.path("description").asText(),
                "average packs description");
        assertSchema(schemas, "FlightStatisticsBatteryResponse", Set.of("batteryId", "name", "flights",
                "totalDurationSeconds"), Set.of(), Map.of());
        assertLongFields(schemas.path("FlightStatisticsBatteryResponse"), Set.of("batteryId", "flights",
                "totalDurationSeconds"));
        assertProperty(schemas.path("FlightStatisticsBatteryResponse").path("properties").path("name"), "string",
                null, null, null);
        assertSchema(schemas, "FlightStatisticsYearOverYearResponse", Set.of("years"), Set.of(), Map.of());
        assertArrayRef(schemas, "FlightStatisticsYearOverYearResponse", "years",
                "#/components/schemas/FlightStatisticsYearResponse");
        assertSchema(schemas, "FlightStatisticsYearResponse", Set.of("year", "flights", "totalDurationSeconds",
                "months"), Set.of(), Map.of());
        assertProperty(schemas.path("FlightStatisticsYearResponse").path("properties").path("year"), "integer",
                "int32", 1, null);
        assertLongFields(schemas.path("FlightStatisticsYearResponse"), Set.of("flights",
                "totalDurationSeconds"));
        assertArrayRef(schemas, "FlightStatisticsYearResponse", "months",
                "#/components/schemas/FlightStatisticsMonthResponse");
        assertPreferredTimezoneDescriptions(schemas);
    }

    private void assertPreferredTimezoneDescriptions(JsonNode schemas) {
        JsonNode response = schemas.path("FlightStatisticsResponse").path("properties");
        assertEquals("Graphical flight timeline with zero-filled daily and monthly buckets in the caller's "
                + "preferred timezone.", response.path("timeline").path("description").asText());
        assertEquals("Fixed weekday, hour-of-day, and month groups in the caller's preferred timezone with "
                + "zero-filled entries.", response.path("timePatterns").path("description").asText());
        assertEquals("Zero-filled year totals with twelve months each in the caller's preferred timezone.",
                response.path("yearOverYear").path("description").asText());
        JsonNode timeline = schemas.path("FlightStatisticsTimelineResponse").path("properties");
        assertEquals("One entry per calendar day in the caller's preferred timezone from the earliest to the "
                + "latest matching takeoff date, including days with 0 flights; empty when no flight matches.",
                timeline.path("daily").path("description").asText());
        assertEquals("One entry per calendar month in the caller's preferred timezone from the earliest to the "
                + "latest matching takeoff month, including months with 0 flights; empty when no flight matches.",
                timeline.path("monthly").path("description").asText());
        JsonNode day = schemas.path("FlightStatisticsDayResponse").path("properties");
        assertEquals("Calendar date in YYYY-MM-DD format in the caller's preferred timezone for this timeline "
                + "bucket.", day.path("date").path("description").asText());
        assertEquals("Number of matching flights taking off on this date in the caller's preferred timezone; 0 "
                + "for days without flights.", day.path("flights").path("description").asText());
        JsonNode month = schemas.path("FlightStatisticsMonthResponse").path("properties");
        assertEquals("Calendar year of the month in the caller's preferred timezone; at least 1.",
                month.path("year").path("description").asText());
        assertEquals("Calendar month from 1 through 12 in the caller's preferred timezone.",
                month.path("month").path("description").asText());
        assertEquals("Number of matching flights taking off in this month in the caller's preferred timezone; 0 "
                + "for months without flights.", month.path("flights").path("description").asText());
        assertEquals("Sum of durationSeconds in seconds for matching flights in this month in the caller's "
                + "preferred timezone; 0 for months without flights.",
                month.path("totalDurationSeconds").path("description").asText());
        assertEquals("Group key: the weekday name, the hour number from 0 through 23, or the month number from 1 "
                + "through 12 in the caller's preferred timezone.",
                schemas.path("FlightStatisticsPeriodResponse").path("properties").path("key")
                        .path("description").asText());
        assertEquals("One entry per calendar year in the caller's preferred timezone from the earliest to the "
                + "latest matching takeoff year, including years with 0 flights; empty when no flight matches.",
                schemas.path("FlightStatisticsYearOverYearResponse").path("properties").path("years")
                        .path("description").asText());
        JsonNode patterns = schemas.path("FlightStatisticsTimePatternsResponse").path("properties");
        assertEquals("Twenty-four entries in order with decimal string key values \"0\" through \"23\" for the "
                + "takeoff hour in the caller's preferred timezone; every entry is present with 0 values when no "
                + "flight matches.", patterns.path("hours").path("description").asText());
        assertEquals("Twelve entries in order with decimal string key values \"1\" through \"12\" for the "
                + "takeoff month in the caller's preferred timezone; every entry is present with 0 values when no "
                + "flight matches.", patterns.path("months").path("description").asText());
        JsonNode year = schemas.path("FlightStatisticsYearResponse").path("properties");
        assertEquals("Calendar year in the caller's preferred timezone; at least 1.",
                year.path("year").path("description").asText());
        assertEquals("Number of matching flights taking off in this year in the caller's preferred timezone; 0 "
                + "for years without flights.", year.path("flights").path("description").asText());
        assertEquals("Sum of durationSeconds in seconds for matching flights in this year in the caller's "
                + "preferred timezone; 0 for years without flights.",
                year.path("totalDurationSeconds").path("description").asText());
        assertEquals("Always twelve entries for months 1 through 12 in order in the caller's preferred timezone, "
                + "with 0 values for months without flights.", year.path("months").path("description").asText());
    }

    private void createPilots(Account pilotAccount) throws Exception {
        for (int index = 0; index < pilotNames.length; index++) {
            pilotIds[index] = createPilot(adminToken, pilotNames[index]);
        }
        addManager(adminToken, pilotIds[0], pilotAccount.userId());
        addManager(adminToken, pilotIds[3], pilotAccount.userId());
    }

    private void createModels() throws Exception {
        modelIds[0] = createModel(adminToken, pilotIds[0], modelNames[0]);
        modelIds[1] = createModel(adminToken, pilotIds[1], modelNames[1]);
        modelIds[2] = createModel(adminToken, pilotIds[2], modelNames[2]);
        modelIds[3] = createModel(adminToken, pilotIds[0], modelNames[3]);
        associatePilot(adminToken, modelIds[3], pilotIds[1]);
        modelIds[4] = createModel(adminToken, pilotIds[3], modelNames[4]);
    }

    private void createAirfields() throws Exception {
        airfieldIds[0] = createAirfield(adminToken, airfieldNames[0], 48.1, 15.2, null, "PUBLIC");
        airfieldIds[1] = createAirfield(adminToken, airfieldNames[1], 48.2, 15.3, pilotIds[1], "PRIVATE");
        airfieldIds[2] = createAirfield(adminToken, airfieldNames[2], 48.3, 15.4, pilotIds[1], "PRIVATE");
        shareAirfield(adminToken, airfieldIds[2], pilotIds[0]);
        airfieldIds[3] = createAirfield(adminToken, airfieldNames[3], 48.4, 15.5, null, "PUBLIC");
        airfieldIds[4] = createAirfield(adminToken, airfieldNames[4], 48.5, 15.6, null, "PUBLIC");
        airfieldIds[5] = createAirfield(adminToken, airfieldNames[5], 48.6, 15.7, pilotIds[1], "PRIVATE");
        airfieldIds[6] = createAirfield(adminToken, airfieldNames[6], 48.7, 15.8, pilotIds[1], "PRIVATE");
        shareAirfield(adminToken, airfieldIds[6], pilotIds[3]);
    }

    private void createBatteries() throws Exception {
        batteryIds[0] = createBattery(adminToken, pilotIds[0], "Statistics Alpha Pack One");
        batteryIds[1] = createBattery(adminToken, pilotIds[0], "Statistics Alpha Pack Two");
        batteryIds[2] = createBattery(adminToken, pilotIds[1], "Statistics Bravo Pack");
        batteryIds[3] = createBattery(adminToken, pilotIds[2], "Statistics Charlie Retired Pack");
    }

    private void createFlights() throws Exception {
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

    private JsonNode statisticsOk(String token, Map<String, String> params) throws Exception {
        String body = statisticsRaw(token, params);
        return tree(body);
    }

    private String statisticsRaw(String token, Map<String, String> params) throws Exception {
        return mockMvc.perform(statisticsRequest(token, params)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private MockHttpServletRequestBuilder statisticsRequest(String token, Map<String, String> params) {
        MockHttpServletRequestBuilder request = get(STATISTICS_PATH).accept(MediaType.APPLICATION_JSON);
        params.forEach(request::param);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return request;
    }

    private void assertBadRequest(Map<String, String> params, String expectedMessage) throws Exception {
        var response = mockMvc.perform(statisticsRequest(adminToken, params))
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
        JsonNode response = statisticsOk(adminToken, params);
        assertCompleteStatistics(response, rows, Set.of(), "filter " + params);
    }

    private void assertCompleteStatistics(JsonNode response, List<FlightRow> rows, Set<Integer> hiddenAirfields,
            String label) {
        assertEquals(Set.of("summary", "timeline", "durationDistribution", "timePatterns", "rankings",
                "batteryUsage", "yearOverYear"), fieldNames(response), label + " response properties");
        assertSummary(response.path("summary"), rows, label);
        assertTimeline(response.path("timeline"), rows, label);
        assertDurationDistribution(response.path("durationDistribution"), rows, label);
        assertTimePatterns(response.path("timePatterns"), rows, label);
        assertRankings(response.path("rankings"), rows, hiddenAirfields, label);
        assertBatteryUsage(response.path("batteryUsage"), rows, label);
        assertYearOverYear(response.path("yearOverYear"), rows, label);
    }

    private void assertSummary(JsonNode summary, List<FlightRow> rows, String label) {
        assertEquals(Set.of("flightCount", "totalDurationSeconds", "averageDurationSeconds",
                "medianDurationSeconds", "totalTakeoffs", "totalLandings"), fieldNames(summary),
                label + " summary properties");
        long total = rows.stream().mapToLong(FlightRow::duration).sum();
        long takeoffs = rows.stream().mapToLong(FlightRow::count).sum();
        assertIntegral(summary.path("flightCount"), rows.size(), label + " flightCount");
        assertIntegral(summary.path("totalDurationSeconds"), total, label + " totalDurationSeconds");
        assertIntegral(summary.path("averageDurationSeconds"), expectedAverage(total, rows.size()),
                label + " averageDurationSeconds");
        assertIntegral(summary.path("medianDurationSeconds"), expectedPercentile(durations(rows), 50),
                label + " medianDurationSeconds");
        assertIntegral(summary.path("totalTakeoffs"), takeoffs, label + " totalTakeoffs");
        assertIntegral(summary.path("totalLandings"), takeoffs, label + " totalLandings");
    }

    private void assertTimeline(JsonNode timeline, List<FlightRow> rows, String label) {
        assertEquals(Set.of("daily", "monthly"), fieldNames(timeline), label + " timeline properties");
        Map<LocalDate, Long> daily = new TreeMap<>();
        Map<YearMonth, long[]> monthly = new TreeMap<>();
        for (FlightRow row : rows) {
            LocalDate date = utcDate(row);
            daily.merge(date, 1L, Long::sum);
            long[] totals = monthly.computeIfAbsent(YearMonth.from(date), key -> new long[2]);
            totals[0]++;
            totals[1] += row.duration();
        }
        assertTrue(timeline.path("daily").isArray(), label + " daily must be an array");
        assertTrue(timeline.path("monthly").isArray(), label + " monthly must be an array");
        if (rows.isEmpty()) {
            assertEquals(0, timeline.path("daily").size(), label + " empty daily");
            assertEquals(0, timeline.path("monthly").size(), label + " empty monthly");
            return;
        }
        List<FlightRow> ordered = new ArrayList<>(rows);
        LocalDate first = ordered.stream().map(FlightStatisticsApiTest::utcDate).min(LocalDate::compareTo)
                .orElseThrow();
        LocalDate last = ordered.stream().map(FlightStatisticsApiTest::utcDate).max(LocalDate::compareTo)
                .orElseThrow();
        int dailyIndex = 0;
        for (LocalDate date = first; !date.isAfter(last); date = date.plusDays(1)) {
            JsonNode entry = timeline.path("daily").path(dailyIndex++);
            assertEquals(Set.of("date", "flights"), fieldNames(entry), label + " daily entry properties");
            assertEquals(date.toString(), entry.path("date").asText(), label + " daily date");
            assertIntegral(entry.path("flights"), daily.getOrDefault(date, 0L), label + " daily flights");
        }
        assertEquals(dailyIndex, timeline.path("daily").size(), label + " daily entry count");
        YearMonth firstMonth = YearMonth.from(first);
        YearMonth lastMonth = YearMonth.from(last);
        int monthlyIndex = 0;
        for (YearMonth month = firstMonth; !month.isAfter(lastMonth); month = month.plusMonths(1)) {
            JsonNode entry = timeline.path("monthly").path(monthlyIndex++);
            assertEquals(Set.of("year", "month", "flights", "totalDurationSeconds"), fieldNames(entry),
                    label + " monthly entry properties");
            assertIntegral(entry.path("year"), month.getYear(), label + " monthly year");
            assertIntegral(entry.path("month"), month.getMonthValue(), label + " monthly month");
            long[] totals = monthly.getOrDefault(month, new long[2]);
            assertIntegral(entry.path("flights"), totals[0], label + " monthly flights");
            assertIntegral(entry.path("totalDurationSeconds"), totals[1], label + " monthly time");
        }
        assertEquals(monthlyIndex, timeline.path("monthly").size(), label + " monthly entry count");
    }

    private void assertDurationDistribution(JsonNode distribution, List<FlightRow> rows, String label) {
        assertEquals(Set.of("histogram", "shortestDurationSeconds", "longestDurationSeconds", "p10Seconds",
                "p25Seconds", "p50Seconds", "p75Seconds", "p90Seconds"), fieldNames(distribution),
                label + " duration distribution properties");
        List<Integer> sorted = durations(rows);
        long[] boundaries = {0, 60, 120, 300, 600, 900, 1800, 3600};
        String[] labels = {"Under 1 min", "1 to under 2 min", "2 to under 5 min", "5 to under 10 min",
            "10 to under 15 min", "15 to under 30 min", "30 to under 60 min", "60 min or more"};
        long[] counts = new long[boundaries.length];
        for (int duration : sorted) {
            int bucket = 0;
            while (bucket + 1 < boundaries.length && duration >= boundaries[bucket + 1]) {
                bucket++;
            }
            counts[bucket]++;
        }
        JsonNode histogram = distribution.path("histogram");
        assertEquals(boundaries.length, histogram.size(), label + " histogram bucket count");
        for (int index = 0; index < boundaries.length; index++) {
            JsonNode bucket = histogram.path(index);
            assertEquals(Set.of("label", "minimumSeconds", "maximumSeconds", "flights"), fieldNames(bucket),
                    label + " bucket properties");
            assertEquals(labels[index], bucket.path("label").asText(), label + " bucket label");
            assertIntegral(bucket.path("minimumSeconds"), boundaries[index], label + " bucket minimum");
            JsonNode maximum = bucket.path("maximumSeconds");
            if (index + 1 < boundaries.length) {
                assertTrue(maximum.isIntegralNumber(), label + " bucket maximum type");
                assertEquals(boundaries[index + 1], maximum.longValue(), label + " bucket maximum");
            } else {
                assertTrue(maximum.isNull(), label + " final bucket maximum must be null");
            }
            assertIntegral(bucket.path("flights"), counts[index], label + " bucket flights");
        }
        long shortest = sorted.isEmpty() ? 0 : sorted.get(0);
        long longest = sorted.isEmpty() ? 0 : sorted.get(sorted.size() - 1);
        assertIntegral(distribution.path("shortestDurationSeconds"), shortest, label + " shortest");
        assertIntegral(distribution.path("longestDurationSeconds"), longest, label + " longest");
        assertIntegral(distribution.path("p10Seconds"), expectedPercentile(sorted, 10), label + " p10");
        assertIntegral(distribution.path("p25Seconds"), expectedPercentile(sorted, 25), label + " p25");
        assertIntegral(distribution.path("p50Seconds"), expectedPercentile(sorted, 50), label + " p50");
        assertIntegral(distribution.path("p75Seconds"), expectedPercentile(sorted, 75), label + " p75");
        assertIntegral(distribution.path("p90Seconds"), expectedPercentile(sorted, 90), label + " p90");
    }

    private void assertTimePatterns(JsonNode patterns, List<FlightRow> rows, String label) {
        assertEquals(Set.of("weekdays", "hours", "months"), fieldNames(patterns), label + " time patterns");
        List<String> weekdayKeys = List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY",
                "SUNDAY");
        Map<DayOfWeek, long[]> weekdayTotals = new HashMap<>();
        long[][] hourTotals = new long[24][2];
        long[][] monthTotals = new long[12][2];
        for (FlightRow row : rows) {
            Instant instant = Instant.parse(row.takeoffAt());
            LocalDate date = LocalDate.ofInstant(instant, ZoneOffset.UTC);
            long[] weekday = weekdayTotals.computeIfAbsent(date.getDayOfWeek(), key -> new long[2]);
            weekday[0]++;
            weekday[1] += row.duration();
            int hour = LocalTime.ofInstant(instant, ZoneOffset.UTC).getHour();
            hourTotals[hour][0]++;
            hourTotals[hour][1] += row.duration();
            int month = date.getMonthValue() - 1;
            monthTotals[month][0]++;
            monthTotals[month][1] += row.duration();
        }
        JsonNode weekdays = patterns.path("weekdays");
        assertEquals(weekdayKeys, periodKeys(weekdays), label + " weekday keys and order");
        for (int index = 0; index < weekdayKeys.size(); index++) {
            long[] totals = weekdayTotals.getOrDefault(DayOfWeek.valueOf(weekdayKeys.get(index)), new long[2]);
            assertPeriod(weekdays.path(index), weekdayKeys.get(index), totals[0], totals[1], label);
        }
        JsonNode hours = patterns.path("hours");
        assertEquals(24, hours.size(), label + " hour entry count");
        for (int hour = 0; hour < 24; hour++) {
            assertPeriod(hours.path(hour), String.valueOf(hour), hourTotals[hour][0], hourTotals[hour][1], label);
        }
        JsonNode months = patterns.path("months");
        assertEquals(12, months.size(), label + " month entry count");
        for (int month = 0; month < 12; month++) {
            assertPeriod(months.path(month), String.valueOf(month + 1), monthTotals[month][0],
                    monthTotals[month][1], label);
        }
    }

    private void assertPeriod(JsonNode entry, String key, long flights, long duration, String label) {
        assertEquals(Set.of("key", "flights", "totalDurationSeconds"), fieldNames(entry),
                label + " period properties");
        assertEquals(key, entry.path("key").asText(), label + " period key");
        assertIntegral(entry.path("flights"), flights, label + " period flights");
        assertIntegral(entry.path("totalDurationSeconds"), duration, label + " period time");
    }

    private void assertRankings(JsonNode rankings, List<FlightRow> rows, Set<Integer> hiddenAirfields,
            String label) {
        assertEquals(Set.of("pilots", "models", "airfields"), fieldNames(rankings), label + " ranking properties");
        assertRankingList(rankings.path("pilots"), rows, true, label + " pilot rankings");
        assertRankingList(rankings.path("models"), rows, false, label + " model rankings");
        assertAirfieldRankings(rankings.path("airfields"), rows, hiddenAirfields, label);
    }

    private void assertRankingList(JsonNode rankings, List<FlightRow> rows, boolean pilot, String label) {
        Map<Long, long[]> totals = new TreeMap<>();
        Map<Long, String> names = new TreeMap<>();
        for (FlightRow row : rows) {
            int index = pilot ? row.pilot() : row.model();
            long id = pilot ? pilotIds[index] : modelIds[index];
            names.put(id, pilot ? pilotNames[index] : modelNames[index]);
            long[] values = totals.computeIfAbsent(id, key -> new long[2]);
            values[0]++;
            values[1] += row.duration();
        }
        List<Map.Entry<Long, long[]>> expected = new ArrayList<>(totals.entrySet());
        expected.sort(Comparator.<Map.Entry<Long, long[]>>comparingLong(entry -> -entry.getValue()[0])
                .thenComparingLong(entry -> -entry.getValue()[1])
                .thenComparingLong(Map.Entry::getKey));
        assertEquals(expected.size(), rankings.size(), label + " entry count");
        for (int index = 0; index < expected.size(); index++) {
            JsonNode entry = rankings.path(index);
            assertEquals(Set.of("id", "name", "flights", "totalDurationSeconds"), fieldNames(entry),
                    label + " entry properties");
            Map.Entry<Long, long[]> expectedEntry = expected.get(index);
            assertIntegral(entry.path("id"), expectedEntry.getKey(), label + " id");
            assertEquals(names.get(expectedEntry.getKey()), entry.path("name").asText(), label + " name");
            assertIntegral(entry.path("flights"), expectedEntry.getValue()[0], label + " flights");
            assertIntegral(entry.path("totalDurationSeconds"), expectedEntry.getValue()[1], label + " time");
        }
    }

    private void assertAirfieldRankings(JsonNode rankings, List<FlightRow> rows, Set<Integer> hiddenAirfields,
            String label) {
        Map<Long, long[]> totals = new TreeMap<>();
        Map<Long, String> names = new TreeMap<>();
        long[] hiddenTotals = new long[2];
        boolean hasHidden = false;
        for (FlightRow row : rows) {
            if (hiddenAirfields.contains(row.airfield())) {
                hasHidden = true;
                hiddenTotals[0]++;
                hiddenTotals[1] += row.duration();
            } else {
                long id = airfieldIds[row.airfield()];
                names.put(id, airfieldNames[row.airfield()]);
                long[] values = totals.computeIfAbsent(id, key -> new long[2]);
                values[0]++;
                values[1] += row.duration();
            }
        }
        List<AirfieldExpected> expected = new ArrayList<>();
        totals.forEach((id, values) -> expected.add(new AirfieldExpected(id, names.get(id), values[0], values[1],
                false)));
        if (hasHidden) {
            expected.add(new AirfieldExpected(null, null, hiddenTotals[0], hiddenTotals[1], true));
        }
        expected.sort(Comparator.<AirfieldExpected>comparingLong(entry -> -entry.flights())
                .thenComparingLong(entry -> -entry.duration())
                .thenComparing(AirfieldExpected::hidden)
                .thenComparing(entry -> entry.id() == null ? Long.MAX_VALUE : entry.id()));
        assertEquals(expected.size(), rankings.size(), label + " airfield entry count");
        for (int index = 0; index < expected.size(); index++) {
            JsonNode entry = rankings.path(index);
            assertEquals(Set.of("airfieldId", "name", "flights", "totalDurationSeconds"), fieldNames(entry),
                    label + " airfield entry properties");
            AirfieldExpected expectedEntry = expected.get(index);
            if (expectedEntry.hidden()) {
                assertTrue(entry.path("airfieldId").isNull(), label + " hidden airfieldId null");
                assertTrue(entry.path("name").isNull(), label + " hidden name null");
            } else {
                assertIntegral(entry.path("airfieldId"), expectedEntry.id(), label + " airfield id");
                assertEquals(expectedEntry.name(), entry.path("name").asText(), label + " airfield name");
            }
            assertIntegral(entry.path("flights"), expectedEntry.flights(), label + " airfield flights");
            assertIntegral(entry.path("totalDurationSeconds"), expectedEntry.duration(),
                    label + " airfield time");
        }
    }

    private void assertBatteryUsage(JsonNode usage, List<FlightRow> rows, String label) {
        assertEquals(Set.of("totalBatteryPacks", "averageBatteryPacksPerFlight", "batteries"),
                fieldNames(usage), label + " battery usage properties");
        long packs = rows.stream().mapToLong(row -> row.batteries().length).sum();
        assertIntegral(usage.path("totalBatteryPacks"), packs, label + " totalBatteryPacks");
        BigDecimal average = rows.isEmpty() ? BigDecimal.ZERO : BigDecimal.valueOf(packs)
                .divide(BigDecimal.valueOf(rows.size()), 2, RoundingMode.HALF_UP);
        BigDecimal actualAverage = usage.path("averageBatteryPacksPerFlight").decimalValue();
        assertEquals(0, average.compareTo(actualAverage), label + " averageBatteryPacksPerFlight " + actualAverage);
        Map<Long, long[]> totals = new TreeMap<>();
        Map<Long, String> names = new TreeMap<>();
        for (FlightRow row : rows) {
            for (int battery : row.batteries()) {
                long id = batteryIds[battery];
                names.put(id, batteryNames[battery]);
                long[] values = totals.computeIfAbsent(id, key -> new long[2]);
                values[0]++;
                values[1] += row.duration();
            }
        }
        List<Map.Entry<Long, long[]>> expected = new ArrayList<>(totals.entrySet());
        expected.sort(Comparator.<Map.Entry<Long, long[]>>comparingLong(entry -> -entry.getValue()[0])
                .thenComparingLong(entry -> -entry.getValue()[1])
                .thenComparingLong(Map.Entry::getKey));
        JsonNode batteries = usage.path("batteries");
        assertEquals(expected.size(), batteries.size(), label + " battery entry count");
        for (int index = 0; index < expected.size(); index++) {
            JsonNode entry = batteries.path(index);
            assertEquals(Set.of("batteryId", "name", "flights", "totalDurationSeconds"), fieldNames(entry),
                    label + " battery entry properties");
            Map.Entry<Long, long[]> expectedEntry = expected.get(index);
            assertIntegral(entry.path("batteryId"), expectedEntry.getKey(), label + " batteryId");
            assertEquals(names.get(expectedEntry.getKey()), entry.path("name").asText(), label + " battery name");
            assertIntegral(entry.path("flights"), expectedEntry.getValue()[0], label + " battery flights");
            assertIntegral(entry.path("totalDurationSeconds"), expectedEntry.getValue()[1],
                    label + " battery time");
        }
    }

    private void assertYearOverYear(JsonNode yearOverYear, List<FlightRow> rows, String label) {
        assertEquals(Set.of("years"), fieldNames(yearOverYear), label + " year over year properties");
        JsonNode years = yearOverYear.path("years");
        assertTrue(years.isArray(), label + " years array");
        if (rows.isEmpty()) {
            assertEquals(0, years.size(), label + " empty years");
            return;
        }
        Map<Integer, long[]> yearTotals = new TreeMap<>();
        Map<Integer, long[][]> monthTotals = new TreeMap<>();
        for (FlightRow row : rows) {
            LocalDate date = utcDate(row);
            long[] totals = yearTotals.computeIfAbsent(date.getYear(), key -> new long[2]);
            totals[0]++;
            totals[1] += row.duration();
            long[][] months = monthTotals.computeIfAbsent(date.getYear(), key -> new long[12][2]);
            months[date.getMonthValue() - 1][0]++;
            months[date.getMonthValue() - 1][1] += row.duration();
        }
        int firstYear = ((TreeMap<Integer, long[]>) yearTotals).firstKey();
        int lastYear = ((TreeMap<Integer, long[]>) yearTotals).lastKey();
        int index = 0;
        for (int year = firstYear; year <= lastYear; year++) {
            JsonNode entry = years.path(index++);
            assertEquals(Set.of("year", "flights", "totalDurationSeconds", "months"), fieldNames(entry),
                    label + " year properties");
            assertIntegral(entry.path("year"), year, label + " year");
            long[] totals = yearTotals.getOrDefault(year, new long[2]);
            assertIntegral(entry.path("flights"), totals[0], label + " year flights");
            assertIntegral(entry.path("totalDurationSeconds"), totals[1], label + " year time");
            JsonNode months = entry.path("months");
            assertEquals(12, months.size(), label + " year month count");
            long[][] expectedMonths = monthTotals.getOrDefault(year, new long[12][2]);
            for (int month = 0; month < 12; month++) {
                JsonNode monthEntry = months.path(month);
                assertEquals(Set.of("year", "month", "flights", "totalDurationSeconds"),
                        fieldNames(monthEntry), label + " month properties");
                assertIntegral(monthEntry.path("year"), year, label + " month year");
                assertIntegral(monthEntry.path("month"), month + 1, label + " month number");
                assertIntegral(monthEntry.path("flights"), expectedMonths[month][0], label + " month flights");
                assertIntegral(monthEntry.path("totalDurationSeconds"), expectedMonths[month][1],
                        label + " month time");
            }
        }
        assertEquals(index, years.size(), label + " year entry count");
    }

    private void assertNoHiddenIdentity(JsonNode node, Set<Long> hiddenIds, Set<String> hiddenNames, String label) {
        assertNoHiddenIdentity(node, hiddenIds, hiddenNames, label, "");
    }

    private void assertNoHiddenIdentity(JsonNode node, Set<Long> hiddenIds, Set<String> hiddenNames, String label,
            String path) {
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> {
                String fieldPath = path + "/" + entry.getKey();
                JsonNode value = entry.getValue();
                if (entry.getKey().equals("airfieldId") && value.isIntegralNumber()) {
                    assertFalse(hiddenIds.contains(value.longValue()), label + " leaked hidden airfield ID at "
                            + fieldPath);
                }
                if (value.isTextual()) {
                    for (String hiddenName : hiddenNames) {
                        assertFalse(value.asText().contains(hiddenName), label + " leaked hidden airfield at "
                                + fieldPath);
                    }
                    assertFalse(value.asText().contains("/api/airfields/"), label + " leaked airfield link at "
                            + fieldPath);
                }
                assertNoHiddenIdentity(value, hiddenIds, hiddenNames, label, fieldPath);
            });
        } else if (node.isArray()) {
            for (int index = 0; index < node.size(); index++) {
                assertNoHiddenIdentity(node.path(index), hiddenIds, hiddenNames, label, path + "/" + index);
            }
        }
    }

    private void assertSchema(JsonNode schemas, String name, Set<String> properties, Set<String> nullable,
            Map<String, String> refs) {
        JsonNode schema = schemas.path(name);
        assertTrue(schema.isObject(), name + " schema must exist");
        assertEquals(properties, fieldNames(schema.path("properties")), name + " properties");
        assertEquals(properties, textSet(schema.path("required"), name + " required"), name + " required");
        assertEquals(nullable, nullableProperties(schema), name + " nullable properties");
        schema.path("properties").fields().forEachRemaining(entry -> {
            JsonNode property = entry.getValue();
            assertTrue(property.path("description").isTextual()
                            && !property.path("description").asText().isBlank(),
                    name + "." + entry.getKey() + " must have a nonblank description");
        });
        refs.forEach((property, reference) -> assertEquals(reference,
                schema.path("properties").path(property).path("$ref").asText(), name + "." + property + " ref"));
    }

    private void assertArrayRef(JsonNode schemas, String schemaName, String property, String reference) {
        JsonNode schema = schemas.path(schemaName).path("properties").path(property);
        assertEquals("array", schema.path("type").asText(), schemaName + "." + property + " type");
        assertEquals(reference, schema.path("items").path("$ref").asText(), schemaName + "." + property + " items");
    }

    private void assertLongFields(JsonNode schema, Set<String> fields) {
        fields.forEach(field -> assertProperty(schema.path("properties").path(field), "integer", "int64", 0, null));
    }

    private void assertProperty(JsonNode property, String type, String format, Integer minimum, Integer maximum) {
        assertTrue(property.isObject(), "property must be an object schema");
        assertEquals(type, property.path("type").asText(), "property type");
        if (format == null) {
            assertFalse(property.has("format"), "property must not set format");
        } else {
            assertEquals(format, property.path("format").asText(), "property format");
        }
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

    private void assertIntegral(JsonNode node, long expected, String label) {
        assertTrue(node.isIntegralNumber(), label + " must be an integral number but was " + node);
        assertEquals(expected, node.longValue(), label);
    }

    private void assertDecimal(JsonNode node, String expected, String label) {
        assertTrue(node.isNumber(), label + " must be a number but was " + node);
        assertEquals(0, new BigDecimal(expected).compareTo(node.decimalValue()), label + " was " + node);
    }

    private static long expectedAverage(long total, long count) {
        if (count == 0) {
            return 0;
        }
        return BigDecimal.valueOf(total).divide(BigDecimal.valueOf(count), 20, RoundingMode.HALF_UP)
                .setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static long expectedPercentile(List<Integer> sorted, int percent) {
        if (sorted.isEmpty()) {
            return 0;
        }
        BigDecimal index = BigDecimal.valueOf(sorted.size() - 1)
                .multiply(BigDecimal.valueOf(percent)).movePointLeft(2);
        int lower = index.setScale(0, RoundingMode.FLOOR).intValueExact();
        int upper = Math.min(sorted.size() - 1, lower + 1);
        BigDecimal fraction = index.subtract(BigDecimal.valueOf(lower));
        BigDecimal value = BigDecimal.valueOf(sorted.get(lower))
                .add(BigDecimal.valueOf(sorted.get(upper) - sorted.get(lower)).multiply(fraction));
        return value.setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static List<Integer> durations(List<FlightRow> rows) {
        return rows.stream().map(FlightRow::duration).sorted().toList();
    }

    private static LocalDate utcDate(FlightRow row) {
        return LocalDate.ofInstant(Instant.parse(row.takeoffAt()), ZoneOffset.UTC);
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

    private static List<Long> integralList(JsonNode array, String field) {
        List<Long> values = new ArrayList<>();
        for (JsonNode entry : array) {
            JsonNode value = entry.path(field);
            assertTrue(value.isIntegralNumber(), field + " must be an integral number");
            values.add(value.longValue());
        }
        return values;
    }

    private static List<String> textList(JsonNode array, String field) {
        List<String> values = new ArrayList<>();
        for (JsonNode entry : array) {
            JsonNode value = entry.path(field);
            assertTrue(value.isTextual(), field + " must be text");
            values.add(value.asText());
        }
        return values;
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

    private static List<String> periodKeys(JsonNode periods) {
        return textList(periods, "key");
    }

    private static List<Long> periodFlights(JsonNode periods) {
        return integralList(periods, "flights");
    }

    private static List<Long> periodDurations(JsonNode periods) {
        return integralList(periods, "totalDurationSeconds");
    }

    private static List<Long> rankingIds(JsonNode rankings, String category) {
        return integralList(rankings.path(category), "id");
    }

    private static List<Long> airfieldRankingIds(JsonNode rankings) {
        return integralList(rankings.path("airfields"), "airfieldId");
    }

    private static List<String> airfieldNames(JsonNode airfields) {
        List<String> names = new ArrayList<>();
        for (JsonNode entry : airfields) {
            assertTrue(entry.path("name").isTextual(), "airfield name must be text");
            names.add(entry.path("name").asText());
        }
        return names;
    }

    private static List<Long> airfieldIds(JsonNode airfields) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode entry : airfields) {
            assertTrue(entry.path("airfieldId").isIntegralNumber(), "airfield id must be integral");
            ids.add(entry.path("airfieldId").longValue());
        }
        return ids;
    }

    private static List<Long> batteryIds(JsonNode usage) {
        return integralList(usage.path("batteries"), "batteryId");
    }

    private static List<Long> batteryFlights(JsonNode usage) {
        return integralList(usage.path("batteries"), "flights");
    }

    private static List<Long> batteryDurations(JsonNode usage) {
        return integralList(usage.path("batteries"), "totalDurationSeconds");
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

    private void associatePilot(String token, long modelId, long pilotId) throws Exception {
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), token)
                        .content(MAPPER.writeValueAsString(Map.of("pilotId", pilotId))))
                .andExpect(status().isOk());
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

    private void retireBattery(String token, long batteryId) throws Exception {
        mockMvc.perform(json(post("/api/batteries/{id}/retire", batteryId), token))
                .andExpect(status().isNoContent());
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
        body.put("event", "Synthetic statistics flight");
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

    private static Map<String, String> parameterDescriptions() {
        Map<String, String> descriptions = new LinkedHashMap<>();
        descriptions.put("pilotId", "Optional pilot ID filter. Missing or blank applies no filter; an unknown "
                + "numeric ID returns empty statistics; non-numeric text returns 400.");
        descriptions.put("modelId", "Optional model ID filter. Missing or blank applies no filter; an unknown "
                + "numeric ID returns empty statistics; non-numeric text returns 400.");
        descriptions.put("airfieldId", "Optional airfield ID filter. Missing or blank applies no filter; an unknown "
                + "ID or an airfield the caller cannot read returns empty statistics; non-numeric text returns 400.");
        descriptions.put("batteryId", "Optional battery ID filter; matches flights that use this battery. Missing "
                + "or blank applies no filter; an unknown numeric ID returns empty statistics; non-numeric text "
                + "returns 400.");
        descriptions.put("fromDate", "Optional inclusive UTC start date in YYYY-MM-DD format. Missing or blank "
                + "applies no filter; an invalid date or a fromDate after toDate returns 400.");
        descriptions.put("toDate", "Optional inclusive UTC end date in YYYY-MM-DD format; takeoffs before 00:00 UTC "
                + "on the next day are included. Missing or blank applies no filter; an invalid date returns 400.");
        return descriptions;
    }

    private static final String[] batteryNames = {"Statistics Alpha Pack One", "Statistics Alpha Pack Two",
        "Statistics Bravo Pack", "Statistics Charlie Retired Pack"};

    private static FlightRow row(int pilot, int model, int airfield, String takeoffAt, int duration, int count,
            int... batteries) {
        return new FlightRow(pilot, model, airfield, batteries, takeoffAt, duration, count);
    }

    private record FlightRow(int pilot, int model, int airfield, int[] batteries, String takeoffAt, int duration,
            int count) {
    }

    private record AirfieldExpected(Long id, String name, long flights, long duration, boolean hidden) {
    }

    private record Account(String username, long userId) {
    }
}
