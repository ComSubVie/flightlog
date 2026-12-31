package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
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
        "spring.datasource.url=jdbc:h2:mem:flightlog-timezone-statistics;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class UserTimezoneStatisticsApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "StrongTestPassword123!";
    private static final ZoneId UTC = ZoneId.of("UTC");
    private static final ZoneId VIENNA = ZoneId.of("Europe/Vienna");
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private static final List<FixtureFlight> STATISTICS_FLIGHTS = List.of(
            new FixtureFlight("2024-12-31T23:30:00Z", 60, 1),
            new FixtureFlight("2025-01-01T00:30:00Z", 120, 1),
            new FixtureFlight("2025-01-01T04:30:00Z", 180, 1),
            new FixtureFlight("2025-01-02T05:30:00Z", 240, 1),
            new FixtureFlight("2025-01-03T06:30:00Z", 300, 1));

    @Autowired
    private MockMvc mockMvc;

    private String adminToken;
    private Session utcUser;
    private Session viennaUser;
    private Session newYorkUser;
    private Session defaultUser;
    private long managerUserId;
    private long pilotA;
    private long modelA;
    private long pilotYear;
    private long modelYear;
    private long pilotP;
    private long sortA;
    private long sortB;
    private long sortEmpty;
    private String sortPrefix;
    private int currentYear;

    @BeforeAll
    void createSyntheticFixture() throws Exception {
        adminToken = login("test-admin").token();
        utcUser = createUser("tz-utc", "UTC", "SYSTEM");
        viennaUser = createUser("tz-vienna", "Europe/Vienna", "DARK");
        newYorkUser = createUser("tz-new-york", "America/New_York", "LIGHT");
        Session defaultSession = createAccount("tz-default", "ADMIN");
        defaultUser = new Session(defaultSession.token(), defaultSession.userId());
        managerUserId = createAccount("tz-manager", "PILOT").userId();

        long airfield = createAirfield("TZ Public Field");
        pilotA = createPilot(adminToken, "TZ Statistics Pilot");
        modelA = createModel(adminToken, pilotA, "TZ Statistics Model");
        for (FixtureFlight flight : STATISTICS_FLIGHTS) {
            createFlight(adminToken, pilotA, airfield, modelA, flight.takeoffAt(), flight.duration());
        }
        createMaintenance(modelA, "2024-12-31");

        currentYear = LocalDate.now(VIENNA).getYear();
        pilotYear = createPilot(adminToken, "TZ Year Pilot");
        modelYear = createModel(adminToken, pilotYear, "TZ Year Model");
        createFlight(adminToken, pilotYear, airfield, modelYear,
                (currentYear - 1) + "-12-31T23:30:00Z", 10);
        createFlight(adminToken, pilotYear, airfield, modelYear, currentYear + "-01-01T12:00:00Z", 20);

        pilotP = createPilot(adminToken, "TZ Pilot P");
        long modelP = createModel(adminToken, pilotP, "TZ Pilot P Model");
        createFlight(adminToken, pilotP, airfield, modelP, "2025-01-03T23:30:00Z", 10);

        sortPrefix = "TZ Sort Pilot";
        sortA = createPilot(adminToken, sortPrefix + " A");
        sortB = createPilot(adminToken, sortPrefix + " B");
        sortEmpty = createPilot(adminToken, sortPrefix + " Empty");
        long sortModelA = createModel(adminToken, sortA, "TZ Sort Model A");
        long sortModelB = createModel(adminToken, sortB, "TZ Sort Model B");
        createFlight(adminToken, sortA, airfield, sortModelA, "2025-01-03T23:30:00Z", 10);
        createFlight(adminToken, sortB, airfield, sortModelB, "2025-01-03T10:00:00Z", 10);
    }

    @Test
    void flightStatisticsUsePreferredTimezoneWhileTotalsAndNonTimeValuesStayEqual() throws Exception {
        JsonNode defaultResponse = flightStatistics(defaultUser.token(), Map.of("pilotId", String.valueOf(pilotA)));
        JsonNode utc = flightStatistics(utcUser.token(), Map.of("pilotId", String.valueOf(pilotA)));
        JsonNode vienna = flightStatistics(viennaUser.token(), Map.of("pilotId", String.valueOf(pilotA)));
        JsonNode newYork = flightStatistics(newYorkUser.token(), Map.of("pilotId", String.valueOf(pilotA)));
        assertEquals(utc, defaultResponse, "user without a preference receives the unchanged UTC result");

        assertDaily(utc, List.of("2024-12-31", "2025-01-01", "2025-01-02", "2025-01-03"), List.of(1L, 2L, 1L, 1L),
                "UTC daily buckets");
        assertDaily(vienna, List.of("2025-01-01", "2025-01-02", "2025-01-03"), List.of(3L, 1L, 1L),
                "Europe/Vienna daily buckets");
        assertDaily(newYork, List.of("2024-12-31", "2025-01-01", "2025-01-02", "2025-01-03"),
                List.of(3L, 0L, 1L, 1L), "America/New_York daily buckets");

        assertMonths(utc, List.of(2024, 2025), List.of(12, 1), List.of(1L, 4L), "UTC monthly buckets");
        assertMonths(vienna, List.of(2025), List.of(1), List.of(5L), "Vienna monthly buckets");
        assertMonths(newYork, List.of(2024, 2025), List.of(12, 1), List.of(3L, 2L), "New York monthly buckets");

        assertWeekday(vienna, "WEDNESDAY", 3);
        assertWeekday(vienna, "THURSDAY", 1);
        assertWeekday(vienna, "FRIDAY", 1);
        assertWeekday(utc, "TUESDAY", 1);
        assertWeekday(utc, "WEDNESDAY", 2);
        assertWeekday(newYork, "TUESDAY", 3);
        assertWeekday(newYork, "WEDNESDAY", 0);
        assertHour(vienna, Map.of("0", 1L, "1", 1L, "5", 1L, "6", 1L, "7", 1L));
        assertHour(utc, Map.of("23", 1L, "0", 1L, "4", 1L, "5", 1L, "6", 1L));
        assertHour(newYork, Map.of("18", 1L, "19", 1L, "23", 1L, "0", 1L, "1", 1L));
        assertMonth(vienna, "1", 5);
        assertMonth(utc, "12", 1);
        assertMonth(utc, "1", 4);
        assertMonth(newYork, "12", 3);
        assertMonth(newYork, "1", 2);

        JsonNode viennaYears = vienna.path("yearOverYear").path("years");
        assertEquals(1, viennaYears.size(), "Vienna year range");
        assertEquals(2025, viennaYears.path(0).path("year").asInt());
        assertEquals(5, viennaYears.path(0).path("flights").asInt());
        JsonNode utcYears = utc.path("yearOverYear").path("years");
        assertEquals(2, utcYears.size(), "UTC year range");
        assertEquals(2024, utcYears.path(0).path("year").asInt());
        assertEquals(1, utcYears.path(0).path("flights").asInt());
        assertEquals(2025, utcYears.path(1).path("year").asInt());
        assertEquals(4, utcYears.path(1).path("flights").asInt());
        JsonNode newYorkYears = newYork.path("yearOverYear").path("years");
        assertEquals(2, newYorkYears.size(), "New York year range");
        assertEquals(3, newYorkYears.path(0).path("flights").asInt());
        assertEquals(2, newYorkYears.path(1).path("flights").asInt());

        for (String field : List.of("summary", "durationDistribution", "rankings", "batteryUsage")) {
            assertEquals(utc.path(field), vienna.path(field), field + " equal across UTC and Vienna");
            assertEquals(utc.path(field), newYork.path(field), field + " equal across UTC and New York");
            assertEquals(utc.path(field), defaultResponse.path(field), field + " equal for default and UTC");
        }
        assertNotEquals(utc.path("timeline"), vienna.path("timeline"), "different preferences change time buckets");
        assertNotEquals(utc.path("timePatterns"), newYork.path("timePatterns"),
                "different preferences change time patterns");
        assertEquals(5, utc.path("summary").path("flightCount").asInt(), "total flights unchanged");
        assertTrue(utc.path("timeline").equals(defaultResponse.path("timeline")),
                "user without preference keeps UTC time groups");

        JsonNode viennaDec31 = flightStatistics(viennaUser.token(), Map.of("pilotId", String.valueOf(pilotA),
                "fromDate", "2024-12-31", "toDate", "2024-12-31"));
        assertEquals(1, viennaDec31.path("summary").path("flightCount").asInt(),
                "UTC date filter includes only the UTC Dec 31 flight");
        assertDaily(viennaDec31, List.of("2025-01-01"), List.of(1L),
                "UTC date filter can show a different local bucket date");
        JsonNode viennaJan1 = flightStatistics(viennaUser.token(), Map.of("pilotId", String.valueOf(pilotA),
                "fromDate", "2025-01-01", "toDate", "2025-01-01"));
        assertEquals(2, viennaJan1.path("summary").path("flightCount").asInt(),
                "UTC date filter includes both UTC Jan 1 flights");
        assertDaily(viennaJan1, List.of("2025-01-01"), List.of(2L), "UTC Jan 1 filter local bucket");
        JsonNode utcJan1 = flightStatistics(utcUser.token(), Map.of("pilotId", String.valueOf(pilotA),
                "fromDate", "2025-01-01", "toDate", "2025-01-01"));
        assertEquals(viennaJan1.path("summary"), utcJan1.path("summary"),
                "explicit UTC filter bounds are independent of preference");
        assertEquals(viennaJan1.path("durationDistribution"), utcJan1.path("durationDistribution"),
                "explicit UTC filter non-time values are independent of preference");

        JsonNode utcDays = flightDays(utcUser.token(), pilotA);
        JsonNode viennaDays = flightDays(viennaUser.token(), pilotA);
        assertEquals(utcDays, viennaDays, "flying-day groups stay UTC under a non-UTC preference");
        assertEquals(List.of("2025-01-03", "2025-01-02", "2025-01-01", "2024-12-31"),
                dailyGroupDates(utcDays), "flying-day group dates remain UTC");
        assertEquals(List.of(1L, 1L, 2L, 1L), dailyGroupCounts(utcDays), "flying-day group counts");
    }

    @Test
    void pilotAndModelStatisticsUsePreferredTimezoneDatesActivityAndCurrentYear() throws Exception {
        Map<String, JsonNode> pilotResponses = new LinkedHashMap<>();
        Map<String, JsonNode> modelResponses = new LinkedHashMap<>();
        Map<String, ZoneId> zones = Map.of("UTC", UTC, "Europe/Vienna", VIENNA, "America/New_York", NEW_YORK);
        Map<String, String> tokens = Map.of("UTC", utcUser.token(), "Europe/Vienna", viennaUser.token(),
                "America/New_York", newYorkUser.token());
        for (String zoneName : List.of("UTC", "Europe/Vienna", "America/New_York")) {
            JsonNode pilot = ok(tokens.get(zoneName), "/api/pilots/" + pilotA + "/statistics");
            JsonNode model = ok(tokens.get(zoneName), "/api/models/" + modelA + "/statistics");
            pilotResponses.put(zoneName, pilot);
            modelResponses.put(zoneName, model);
            ZoneId zone = zones.get(zoneName);
            List<String> dailyDates = expectedDailyDates(STATISTICS_FLIGHTS, zone);
            assertEquals(dailyDates.get(0), pilot.path("summary").path("firstFlightDate").asText(),
                    zoneName + " pilot firstFlightDate");
            assertEquals(dailyDates.get(dailyDates.size() - 1), pilot.path("summary").path("lastFlightDate").asText(),
                    zoneName + " pilot lastFlightDate");
            assertEquals(dailyDates.get(0), model.path("summary").path("firstFlightDate").asText(),
                    zoneName + " model firstFlightDate");
            assertEquals(dailyDates.get(dailyDates.size() - 1), model.path("summary").path("lastFlightDate").asText(),
                    zoneName + " model lastFlightDate");
            assertEquals(expectedDailyDates(STATISTICS_FLIGHTS, zone), dailyDates(pilot.path("activity")
                    .path("daily")), zoneName + " pilot daily range");
            assertEquals(expectedDailyCounts(STATISTICS_FLIGHTS, zone), dailyCounts(pilot.path("activity")
                    .path("daily")), zoneName + " pilot daily counts");
            assertEquals(expectedMonthly(STATISTICS_FLIGHTS, zone), monthKeys(pilot.path("activity")
                    .path("monthly")), zoneName + " pilot monthly range");
            assertEquals(expectedMonthly(STATISTICS_FLIGHTS, zone), monthKeys(model.path("activity")
                    .path("monthly")), zoneName + " model monthly range");
            assertFlightsSinceLastMaintenance(zoneName, model, STATISTICS_FLIGHTS, zone);
            assertModelMaintenanceDate(model);
            assertPilotActivity(zoneName, pilot, zone);
        }
        assertPilotActivity("UTC", pilotResponses.get("UTC"), UTC);
        assertPilotActivity("Europe/Vienna", pilotResponses.get("Europe/Vienna"), VIENNA);
        assertPilotActivity("America/New_York", pilotResponses.get("America/New_York"), NEW_YORK);
        JsonNode utcPilot = pilotResponses.get("UTC");
        JsonNode viennaPilot = pilotResponses.get("Europe/Vienna");
        JsonNode newYorkPilot = pilotResponses.get("America/New_York");
        assertNotEquals(utcPilot.path("activity").path("daily"), viennaPilot.path("activity").path("daily"),
                "pilot daily ranges differ by preference");
        assertNotEquals(utcPilot.path("activity").path("daily"), newYorkPilot.path("activity").path("daily"),
                "pilot daily ranges differ for New York");
        assertEquals(utcPilot.path("footprint"), viennaPilot.path("footprint"),
                "pilot footprint equal across preferences");
        assertEquals(utcPilot.path("footprint"), newYorkPilot.path("footprint"),
                "pilot footprint equal for New York");
        assertEquals(utcPilot.path("summary").path("averageDurationSeconds"),
                viennaPilot.path("summary").path("averageDurationSeconds"),
                "pilot average duration equal across preferences");
        assertEquals(modelResponses.get("UTC").path("footprint"), modelResponses.get("Europe/Vienna")
                .path("footprint"), "model footprint equal across preferences");

        for (String zoneName : List.of("UTC", "Europe/Vienna", "America/New_York")) {
            ZoneId zone = zones.get(zoneName);
            JsonNode yearPilot = ok(tokens.get(zoneName), "/api/pilots/" + pilotYear + "/statistics");
            int expectedCurrentYear = LocalDate.now(zone).getYear();
            long expectedCount = List.of(
                    (currentYear - 1) + "-12-31T23:30:00Z", currentYear + "-01-01T12:00:00Z").stream()
                    .map(Instant::parse)
                    .filter(instant -> LocalDate.ofInstant(instant, zone).getYear() == expectedCurrentYear)
                    .count();
            assertEquals(expectedCurrentYear, yearPilot.path("summary").path("currentYear").asInt(),
                    zoneName + " currentYear uses preferred timezone calendar year");
            assertEquals(expectedCount, yearPilot.path("summary").path("currentYearFlightCount").asLong(),
                    zoneName + " currentYearFlightCount uses preferred timezone local dates");
            assertTrue(yearPilot.path("summary").path("currentYearFlightCount").asLong() > 0,
                    zoneName + " fixture has a current-year local flight");
        }
        JsonNode utcYear = ok(utcUser.token(), "/api/pilots/" + pilotYear + "/statistics");
        JsonNode viennaYear = ok(viennaUser.token(), "/api/pilots/" + pilotYear + "/statistics");
        assertNotEquals(utcYear.path("summary").path("currentYearFlightCount"),
                viennaYear.path("summary").path("currentYearFlightCount"),
                "preferred timezone changes currentYearFlightCount");
    }

    @Test
    void pilotResponsesAndSortingUsePreferredTimezoneDatesForEveryOperation() throws Exception {
        assertPilotOperations(utcUser.token(), "2025-01-03", "UTC");
        assertPilotOperations(viennaUser.token(), "2025-01-04", "Europe/Vienna");
        assertPilotOperations(newYorkUser.token(), "2025-01-03", "America/New_York");

        for (Session caller : List.of(utcUser, viennaUser, newYorkUser)) {
            String unknownZone = caller == utcUser ? "UTC" : caller == viennaUser ? "Europe/Vienna"
                    : "America/New_York";
            JsonNode asc = pilotsSortedByLastFlight(caller.token(), "asc");
            List<Long> ascIds = pilotIds(asc);
            if (unknownZone.equals("Europe/Vienna")) {
                assertEquals(List.of(sortB, sortA, sortEmpty), ascIds,
                        unknownZone + " ascending lastFlightDate uses local dates");
            } else {
                assertEquals(List.of(sortA, sortB, sortEmpty), ascIds,
                        unknownZone + " ascending lastFlightDate tie and null order");
            }
            JsonNode desc = pilotsSortedByLastFlight(caller.token(), "desc");
            assertEquals(List.of(sortA, sortB, sortEmpty), pilotIds(desc),
                    unknownZone + " descending lastFlightDate keeps tie and null order");
        }
        JsonNode viennaList = okRawJson(get("/api/pilots").header("Authorization", "Bearer " + viennaUser.token())
                .param("search", sortPrefix).param("size", "100"));
        assertEquals("2025-01-04", pilotRow(viennaList, sortA).path("lastFlightDate").asText(),
                "Vienna sortA lastFlightDate");
        assertEquals("2025-01-03", pilotRow(viennaList, sortB).path("lastFlightDate").asText(),
                "Vienna sortB lastFlightDate");
        assertTrue(pilotRow(viennaList, sortEmpty).path("lastFlightDate").isNull(),
                "empty pilot keeps null lastFlightDate");
        JsonNode utcList = okRawJson(get("/api/pilots").header("Authorization", "Bearer " + utcUser.token())
                .param("search", sortPrefix).param("size", "100"));
        assertEquals("2025-01-03", pilotRow(utcList, sortA).path("lastFlightDate").asText(),
                "UTC sortA lastFlightDate");
        assertEquals("2025-01-03", pilotRow(utcList, sortB).path("lastFlightDate").asText(),
                "UTC sortB lastFlightDate");
    }

    private void assertPilotOperations(String token, String expectedLastFlightDate, String zoneName) throws Exception {
        JsonNode list = ok(token, "/api/pilots?size=100");
        assertEquals(expectedLastFlightDate, pilotRow(list, pilotP).path("lastFlightDate").asText(),
                zoneName + " list lastFlightDate");
        assertEquals(expectedLastFlightDate, ok(token, "/api/pilots/" + pilotP).path("lastFlightDate").asText(),
                zoneName + " get lastFlightDate");
        String created = okRawWithStatus(json(post("/api/pilots"), token)
                .content(MAPPER.writeValueAsString(Map.of("name", "TZ Created " + UUID.randomUUID()))), 201);
        assertTrue(tree(created).path("lastFlightDate").isNull(), zoneName + " create lastFlightDate null");
        JsonNode updated = tree(okRaw(json(put("/api/pilots/{id}", pilotP), token)
                .content(MAPPER.writeValueAsString(Map.of("name", "TZ Pilot P")))));
        assertEquals(expectedLastFlightDate, updated.path("lastFlightDate").asText(),
                zoneName + " update lastFlightDate");
        JsonNode added = tree(okRaw(json(post("/api/pilots/{id}/managers", pilotP), token)
                .content(MAPPER.writeValueAsString(Map.of("userId", managerUserId)))));
        assertEquals(expectedLastFlightDate, added.path("lastFlightDate").asText(),
                zoneName + " manager add lastFlightDate");
        JsonNode removed = tree(okRaw(json(delete("/api/pilots/{id}/managers/{userId}", pilotP, managerUserId),
                token)));
        assertEquals(expectedLastFlightDate, removed.path("lastFlightDate").asText(),
                zoneName + " manager remove lastFlightDate");
        byte[] png = pngImage();
        String uploadBody = mockMvc.perform(multipart(HttpMethod.PUT, "/api/pilots/{id}/image", pilotP)
                        .file(new MockMultipartFile("file", "pilot.png", "image/png", png))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode uploaded = tree(uploadBody);
        assertEquals(expectedLastFlightDate, uploaded.path("lastFlightDate").asText(),
                zoneName + " image upload lastFlightDate");
        JsonNode deleted = tree(okRaw(delete("/api/pilots/{id}/image", pilotP)
                .header("Authorization", "Bearer " + token)));
        assertEquals(expectedLastFlightDate, deleted.path("lastFlightDate").asText(),
                zoneName + " image delete lastFlightDate");
    }

    private void assertPilotActivity(String zoneName, JsonNode pilot, ZoneId zone) {
        JsonNode activity = pilot.path("activity");
        List<String> dates = expectedDailyDates(STATISTICS_FLIGHTS, zone);
        List<Long> counts = expectedDailyCounts(STATISTICS_FLIGHTS, zone);
        assertEquals(dates, dailyDates(activity.path("daily")), zoneName + " activity daily dates");
        assertEquals(counts, dailyCounts(activity.path("daily")), zoneName + " activity daily counts");
        assertEquals(longestStreak(counts), activity.path("longestStreakDays").asInt(),
                zoneName + " longestStreakDays");
        assertEquals(latestStreak(counts), activity.path("latestStreakDays").asInt(),
                zoneName + " latestStreakDays");
        long best = counts.stream().mapToLong(Long::longValue).max().orElse(0);
        int firstBest = counts.indexOf(best);
        assertEquals(dates.get(firstBest), activity.path("busiestDay").path("date").asText(),
                zoneName + " busiestDay date");
        assertEquals(best, activity.path("busiestDay").path("flights").asLong(),
                zoneName + " busiestDay flights");
    }

    private void assertModelMaintenanceDate(JsonNode model) {
        assertEquals("2024-12-31", model.path("activity").path("lastMaintenanceDate").asText(),
                "lastMaintenanceDate is stored and not shifted");
    }

    private void assertFlightsSinceLastMaintenance(String zoneName, JsonNode model,
            List<FixtureFlight> flights, ZoneId zone) {
        long expected = flights.stream()
                .filter(flight -> LocalDate.ofInstant(Instant.parse(flight.takeoffAt()), zone)
                        .isAfter(LocalDate.of(2024, 12, 31)))
                .count();
        assertEquals(expected, model.path("activity").path("flightsSinceLastMaintenance").asLong(),
                zoneName + " flightsSinceLastMaintenance uses local dates");
    }

    private JsonNode pilotsSortedByLastFlight(String token, String order) throws Exception {
        return okRawJson(get("/api/pilots").header("Authorization", "Bearer " + token)
                .param("search", sortPrefix).param("sort", "lastFlightDate").param("order", order)
                .param("size", "100"));
    }

    private JsonNode flightStatistics(String token, Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/flight-statistics").header("Authorization",
                "Bearer " + token);
        params.forEach(request::param);
        return tree(okRaw(request));
    }

    private JsonNode flightDays(String token, long pilotId) throws Exception {
        return ok(token, "/api/flight-days?pilotId=" + pilotId + "&size=100");
    }

    private void assertDaily(JsonNode response, List<String> expectedDates, List<Long> expectedFlights,
            String label) {
        JsonNode daily = response.path("timeline").path("daily");
        assertEquals(expectedDates, dailyDates(daily), label + " dates");
        assertEquals(expectedFlights, dailyCounts(daily), label + " flights");
    }

    private void assertMonths(JsonNode response, List<Integer> expectedYears, List<Integer> expectedMonths,
            List<Long> expectedFlights, String label) {
        JsonNode monthly = response.path("timeline").path("monthly");
        assertEquals(expectedYears, integralValues(monthly, "year"), label + " years");
        assertEquals(expectedMonths, integralValues(monthly, "month"), label + " months");
        assertEquals(expectedFlights, longValues(monthly, "flights"), label + " flights");
    }

    private void assertWeekday(JsonNode response, String key, long expected) {
        assertEquals(expected, period(response.path("timePatterns").path("weekdays"), key).path("flights").asLong(),
                "weekday " + key);
    }

    private void assertHour(JsonNode response, Map<String, Long> expectedByHour) {
        JsonNode hours = response.path("timePatterns").path("hours");
        for (int hour = 0; hour < 24; hour++) {
            String key = String.valueOf(hour);
            long expected = expectedByHour.getOrDefault(key, 0L);
            assertEquals(expected, period(hours, key).path("flights").asLong(), "hour " + key);
        }
    }

    private void assertMonth(JsonNode response, String key, long expected) {
        assertEquals(expected, period(response.path("timePatterns").path("months"), key).path("flights").asLong(),
                "month " + key);
    }

    private static JsonNode period(JsonNode periods, String key) {
        for (JsonNode entry : periods) {
            if (key.equals(entry.path("key").asText())) {
                return entry;
            }
        }
        throw new AssertionError("Missing period key " + key);
    }

    private static List<String> dailyDates(JsonNode daily) {
        return textValues(daily, "date");
    }

    private static List<Long> dailyCounts(JsonNode daily) {
        return longValues(daily, "flights");
    }

    private static List<String> dailyGroupDates(JsonNode page) {
        return textValues(page.path("content"), "date");
    }

    private static List<Long> dailyGroupCounts(JsonNode page) {
        return longValues(page.path("content"), "flightCount");
    }

    private static List<String> expectedDailyDates(List<FixtureFlight> flights, ZoneId zone) {
        LocalDate first = flights.stream().map(flight -> LocalDate.ofInstant(Instant.parse(flight.takeoffAt()), zone))
                .min(LocalDate::compareTo).orElseThrow();
        LocalDate last = flights.stream().map(flight -> LocalDate.ofInstant(Instant.parse(flight.takeoffAt()), zone))
                .max(LocalDate::compareTo).orElseThrow();
        List<String> dates = new ArrayList<>();
        for (LocalDate date = first; !date.isAfter(last); date = date.plusDays(1)) {
            dates.add(date.toString());
        }
        return dates;
    }

    private static List<Long> expectedDailyCounts(List<FixtureFlight> flights, ZoneId zone) {
        LocalDate first = flights.stream().map(flight -> LocalDate.ofInstant(Instant.parse(flight.takeoffAt()), zone))
                .min(LocalDate::compareTo).orElseThrow();
        LocalDate last = flights.stream().map(flight -> LocalDate.ofInstant(Instant.parse(flight.takeoffAt()), zone))
                .max(LocalDate::compareTo).orElseThrow();
        List<Long> counts = new ArrayList<>();
        for (LocalDate date = first; !date.isAfter(last); date = date.plusDays(1)) {
            LocalDate current = date;
            counts.add(flights.stream().filter(flight -> LocalDate.ofInstant(Instant.parse(flight.takeoffAt()), zone)
                    .equals(current)).count());
        }
        return counts;
    }

    private static List<String> expectedMonthly(List<FixtureFlight> flights, ZoneId zone) {
        LocalDate first = flights.stream().map(flight -> LocalDate.ofInstant(Instant.parse(flight.takeoffAt()), zone))
                .min(LocalDate::compareTo).orElseThrow();
        LocalDate last = flights.stream().map(flight -> LocalDate.ofInstant(Instant.parse(flight.takeoffAt()), zone))
                .max(LocalDate::compareTo).orElseThrow();
        List<String> months = new ArrayList<>();
        LocalDate month = first.withDayOfMonth(1);
        LocalDate lastMonth = last.withDayOfMonth(1);
        while (!month.isAfter(lastMonth)) {
            months.add(month.getYear() + "-" + month.getMonthValue());
            month = month.plusMonths(1);
        }
        return months;
    }

    private static List<String> monthKeys(JsonNode monthly) {
        List<String> keys = new ArrayList<>();
        for (JsonNode entry : monthly) {
            keys.add(entry.path("year").asInt() + "-" + entry.path("month").asInt());
        }
        return keys;
    }

    private static int longestStreak(List<Long> counts) {
        int longest = 0;
        int current = 0;
        for (Long count : counts) {
            if (count > 0) {
                current++;
                longest = Math.max(longest, current);
            } else {
                current = 0;
            }
        }
        return longest;
    }

    private static int latestStreak(List<Long> counts) {
        int current = 0;
        for (int index = counts.size() - 1; index >= 0; index--) {
            if (counts.get(index) <= 0) {
                break;
            }
            current++;
        }
        return current;
    }

    private JsonNode pilotRow(JsonNode page, long pilotId) {
        for (JsonNode row : page.path("content")) {
            if (row.path("id").asLong() == pilotId) {
                return row;
            }
        }
        throw new AssertionError("Pilot " + pilotId + " not found in page");
    }

    private static List<Long> pilotIds(JsonNode page) {
        return longValues(page.path("content"), "id");
    }

    private JsonNode ok(String token, String path) throws Exception {
        return tree(okRaw(get(path).header("Authorization", "Bearer " + token)));
    }

    private JsonNode okRawJson(MockHttpServletRequestBuilder request) throws Exception {
        return tree(okRaw(request));
    }

    private String okRaw(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String encode(String value) {
        return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8)
                .replace("+", "%20");
    }

    private Session createUser(String prefix, String timezone, String theme) throws Exception {
        Session session = createAccount(prefix, "ADMIN");
        JsonNode response = tree(okRaw(json(put("/api/me/preferences"), session.token())
                .content(MAPPER.writeValueAsString(Map.of("theme", theme, "timezone", timezone)))));
        assertEquals(timezone, response.path("timezone").asText());
        return session;
    }

    private Session createAccount(String prefix, String role) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("name", username, "username", username,
                                "email", "synthetic-" + username + "@example.org", "password", PASSWORD))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long userId = tree(response).path("userId").longValue();
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), adminToken)
                        .content(MAPPER.writeValueAsString(Map.of("role", role))))
                .andExpect(status().isOk());
        return new Session(login(username).token(), userId);
    }

    private Session login(String username) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new Session(tree(response).path("token").asText(), tree(response).path("userId").longValue());
    }

    private long createPilot(String token, String name) throws Exception {
        String response = okRawWithStatus(json(post("/api/pilots"), token)
                .content(MAPPER.writeValueAsString(Map.of("name", name))), 201);
        return tree(response).path("id").longValue();
    }

    private long createModel(String token, long pilotId, String name) throws Exception {
        String response = okRawWithStatus(json(post("/api/models"), token)
                .content(MAPPER.writeValueAsString(Map.of("pilotId", pilotId, "name", name,
                        "status", "READY", "type", "PLANE"))), 201);
        return tree(response).path("id").longValue();
    }

    private long createAirfield(String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("latitude", 47.0);
        body.put("longitude", 15.0);
        body.put("visibility", "PUBLIC");
        String response = okRawWithStatus(json(post("/api/airfields"), adminToken)
                .content(MAPPER.writeValueAsString(body)), 201);
        return tree(response).path("id").longValue();
    }

    private long createFlight(String token, long pilotId, long airfieldId, long modelId, String takeoffAt,
            int durationSeconds) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("airfieldId", airfieldId);
        body.put("modelId", modelId);
        body.put("batteryIds", List.of());
        body.put("takeoffAt", takeoffAt);
        body.put("durationSeconds", durationSeconds);
        body.put("takeoffLandingCount", 1);
        body.put("event", "Synthetic timezone flight");
        String response = okRawWithStatus(json(post("/api/flights"), token)
                .content(MAPPER.writeValueAsString(body)), 201);
        return tree(response).path("id").longValue();
    }

    private void createMaintenance(long modelId, String date) throws Exception {
        okRawWithStatus(json(post("/api/models/{modelId}/maintenance", modelId), adminToken)
                .content(MAPPER.writeValueAsString(Map.of("date", date, "testEntry", false))), 201);
    }

    private String okRawWithStatus(MockHttpServletRequestBuilder request, int status) throws Exception {
        return mockMvc.perform(request).andExpect(status().is(status))
                .andReturn().getResponse().getContentAsString();
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token);
    }

    private static JsonNode tree(String payload) throws Exception {
        return MAPPER.readTree(payload);
    }

    private static List<String> textValues(JsonNode array, String field) {
        assertTrue(array.isArray(), "expected array for " + field);
        List<String> values = new ArrayList<>();
        for (JsonNode entry : array) {
            JsonNode value = entry.path(field);
            assertTrue(value.isTextual(), field + " must be text");
            values.add(value.asText());
        }
        return values;
    }

    private static List<Long> longValues(JsonNode array, String field) {
        assertTrue(array.isArray(), "expected array for " + field);
        List<Long> values = new ArrayList<>();
        for (JsonNode entry : array) {
            JsonNode value = entry.path(field);
            assertTrue(value.isIntegralNumber(), field + " must be integral");
            values.add(value.longValue());
        }
        return values;
    }

    private static List<Integer> integralValues(JsonNode array, String field) {
        assertTrue(array.isArray(), "expected array for " + field);
        List<Integer> values = new ArrayList<>();
        for (JsonNode entry : array) {
            JsonNode value = entry.path(field);
            assertTrue(value.isIntegralNumber(), field + " must be integral");
            values.add(value.intValue());
        }
        return values;
    }

    private static byte[] pngImage() throws Exception {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private record FixtureFlight(String takeoffAt, int duration, int takeoffLandingCount) {
    }

    private record Session(String token, long userId) {
    }
}
