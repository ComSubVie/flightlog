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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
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
        "spring.datasource.url=jdbc:h2:mem:flightlog-pilot-model-statistics;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PilotModelStatisticsApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "StrongTestPassword123!";
    private static final String PILOT_STATISTICS_DESCRIPTION = "Returns all-time flight summary, activity, and "
            + "footprint statistics for one pilot. All authenticated roles can read it; unreadable airfields are "
            + "grouped as one hidden entry. The response is a single aggregate object and is not paginated.";
    private static final String MODEL_STATISTICS_DESCRIPTION = "Returns all-time flight summary, activity, and "
            + "footprint statistics for one model, including flight counts since the latest maintenance entry. All "
            + "authenticated roles can read it; unreadable airfields are grouped as one hidden entry. The response is "
            + "a single aggregate object and is not paginated.";
    private static final String LAST_FLIGHT_DESCRIPTION = "Date of the latest recorded flight for this pilot in "
            + "the caller's preferred timezone, or null when the pilot has no recorded flights.";
    private static final String AIRFIELD_FLIGHT_COUNT_DESCRIPTION = "Total number of recorded flights at this "
            + "airfield; 0 when none exist.";
    private static final String AIRFIELD_LAST_FLIGHT_DESCRIPTION = "Date of the latest recorded flight at this "
            + "airfield in the caller's preferred timezone, or null when the airfield has no recorded flights.";

    @Autowired
    private MockMvc mockMvc;

    private String adminToken;
    private String pilotToken;
    private String viewerToken;
    private long pilotA;
    private long pilotB;
    private long pilotEmpty;
    private long pilotFormer;
    private long modelA;
    private long modelB;
    private long modelC;
    private long publicField;
    private long ownerPrivateField;
    private long sharedPrivateField;
    private long hiddenPrivateField;
    private long batteryA1;
    private long batteryA2;
    private long flightId;
    private String pilotAName = "Statistics P1 Pilot";
    private String pilotBName = "Statistics P2 Pilot";
    private String pilotEmptyName = "Statistics P3 Empty Pilot";
    private String pilotFormerName = "Statistics P4 Former Pilot";
    private String modelAName = "Statistics M1 Model";
    private String modelBName = "Statistics M2 Model";
    private String modelCName = "Statistics M3 Model";
    private String publicFieldName = "Statistics Public Field";
    private String ownerPrivateName = "Statistics Owner Private Field";
    private String sharedPrivateName = "Statistics Shared Private Field";
    private String hiddenPrivateName = "Statistics Hidden Private Field";

    @BeforeAll
    void createSyntheticFixture() throws Exception {
        adminToken = loginAdmin();
        Account pilotAccount = createAccount("statistics-pilot");
        Account viewerAccount = createAccount("statistics-viewer");
        role(adminToken, pilotAccount.userId(), "PILOT");
        role(adminToken, viewerAccount.userId(), "VIEWER");
        pilotToken = login(pilotAccount.username(), PASSWORD);
        viewerToken = login(viewerAccount.username(), PASSWORD);

        pilotA = createPilot(adminToken, pilotAName);
        pilotB = createPilot(adminToken, pilotBName);
        pilotEmpty = createPilot(adminToken, pilotEmptyName);
        pilotFormer = createPilot(adminToken, pilotFormerName);
        addManager(adminToken, pilotA, pilotAccount.userId());

        modelA = createModel(adminToken, pilotA, modelAName);
        modelB = createModel(adminToken, pilotA, modelBName);
        modelC = createModel(adminToken, pilotA, modelCName);
        associatePilot(adminToken, modelA, pilotB);
        associatePilot(adminToken, modelA, pilotEmpty);
        associatePilot(adminToken, modelA, pilotFormer);

        publicField = createAirfield(adminToken, publicFieldName, 47.1, 15.1, null, "PUBLIC");
        ownerPrivateField = createAirfield(adminToken, ownerPrivateName, 47.2, 15.2, pilotA, "PRIVATE");
        sharedPrivateField = createAirfield(adminToken, sharedPrivateName, 47.3, 15.3, pilotB, "PRIVATE");
        shareAirfield(adminToken, sharedPrivateField, pilotA);
        hiddenPrivateField = createAirfield(adminToken, hiddenPrivateName, 12.345678, 23.456789, pilotB,
                "PRIVATE");

        batteryA1 = createBattery(adminToken, pilotA, "Statistics Pack A1");
        batteryA2 = createBattery(adminToken, pilotA, "Statistics Pack A2");

        flightId = createFlight(adminToken, pilotA, publicField, modelA, List.of(batteryA1),
                "2024-12-31T23:50:00Z", 59, 1);
        createFlight(adminToken, pilotA, ownerPrivateField, modelA, List.of(batteryA1, batteryA2),
                "2025-01-01T00:00:00Z", 60, 2);
        createFlight(adminToken, pilotA, hiddenPrivateField, modelB, List.of(batteryA2),
                "2025-01-02T10:00:00Z", 100, 3);
        createFlight(adminToken, pilotA, sharedPrivateField, modelB, List.of(),
                "2025-01-02T12:00:00Z", 101, 1);
        createFlight(adminToken, pilotA, publicField, modelC, List.of(),
                "2025-01-05T10:00:00Z", 100, 1);
        createFlight(adminToken, pilotA, ownerPrivateField, modelC, List.of(),
                "2025-01-05T12:00:00Z", 101, 1);
        createFlight(adminToken, pilotB, publicField, modelA, List.of(),
                "2025-02-05T23:59:59Z", 30, 1);
        createFlight(adminToken, pilotFormer, publicField, modelA, List.of(),
                "2025-02-06T01:00:00Z", 40, 1);
        createMaintenance(modelA, "2025-01-15", false);
        createMaintenance(modelA, "2025-02-01", false);
        createMaintenance(modelA, "2025-02-05", false);
        createMaintenance(modelA, "2025-02-05", true);
        mockMvc.perform(delete("/api/models/{id}/pilots/{pilotId}", modelA, pilotFormer)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void pilotAndModelStatisticsMatchTheFullDatasetForEveryRoleAndReadOnly() throws Exception {
        Map<String, String> tokens = Map.of("ADMIN", adminToken, "PILOT", pilotToken, "VIEWER", viewerToken);
        Map<String, JsonNode> pilotResponses = new LinkedHashMap<>();
        Map<String, JsonNode> modelResponses = new LinkedHashMap<>();
        String beforeFlights = listBody(adminToken, "/api/flights?size=100");
        String beforePilots = listBody(adminToken, "/api/pilots?size=100");
        String beforeModels = listBody(adminToken, "/api/models?size=100");
        String beforeAudit = listBody(adminToken, "/api/flights/" + flightId + "/audit?size=100");
        int currentYear = LocalDate.now(ZoneOffset.UTC).getYear();
        long expectedCurrentYearCount = currentYear == 2024 ? 1 : currentYear == 2025 ? 5 : 0;

        for (String role : List.of("ADMIN", "PILOT", "VIEWER")) {
            String token = tokens.get(role);
            JsonNode pilotResponse = ok(token, "/api/pilots/" + pilotA + "/statistics");
            JsonNode modelResponse = ok(token, "/api/models/" + modelA + "/statistics");
            pilotResponses.put(role, pilotResponse);
            modelResponses.put(role, modelResponse);
            assertPilotStatistics(pilotResponse, role, currentYear, expectedCurrentYearCount);
            assertModelStatistics(modelResponse, role);
            JsonNode repeated = ok(token, "/api/pilots/" + pilotA + "/statistics?page=1&size=1&sort=bad");
            assertEquals(pilotResponse, repeated, role + " statistics ignore pagination and unknown query keys");
            JsonNode repeatedModel = ok(token, "/api/models/" + modelA + "/statistics?page=1&size=1&sort=bad");
            assertEquals(modelResponse, repeatedModel,
                    role + " model statistics ignore pagination and unknown query keys");
        }
        assertRoleParity(pilotResponses, modelResponses);
        assertTrue(ok(adminToken, "/api/pilots/" + pilotEmpty + "/statistics").path("summary")
                .path("currentYear").isIntegralNumber());

        assertEquals(beforeFlights, listBody(adminToken, "/api/flights?size=100"), "statistics changed flights");
        assertEquals(beforePilots, listBody(adminToken, "/api/pilots?size=100"), "statistics changed pilots");
        assertEquals(beforeModels, listBody(adminToken, "/api/models?size=100"), "statistics changed models");
        assertEquals(beforeAudit, listBody(adminToken, "/api/flights/" + flightId + "/audit?size=100"),
                "statistics wrote audit entries");

        mockMvc.perform(get("/api/pilots/" + pilotA + "/statistics")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/models/" + modelA + "/statistics")).andExpect(status().isUnauthorized());
        JsonNode missingPilot = tree(mockMvc.perform(json(get("/api/pilots/{id}/statistics", 999_999L), adminToken))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString());
        assertErrorMessage(missingPilot, "Pilot not found");
        JsonNode missingModel = tree(mockMvc.perform(json(get("/api/models/{id}/statistics", 999_999L), adminToken))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString());
        assertErrorMessage(missingModel, "Model not found");
    }

    private void assertPilotStatistics(JsonNode response, String role, int currentYear,
            long expectedCurrentYearCount) {
        assertEquals(Set.of("summary", "activity", "footprint"), fieldNames(response), role + " root properties");
        JsonNode summary = response.path("summary");
        assertIntegral(summary.path("averageDurationSeconds"), 87, role + " pilot average duration");
        assertEquals("2024-12-31", summary.path("firstFlightDate").asText(), role + " pilot first date");
        assertEquals("2025-01-05", summary.path("lastFlightDate").asText(), role + " pilot last date");
        assertIntegral(summary.path("currentYear"), currentYear, role + " currentYear");
        assertIntegral(summary.path("currentYearFlightCount"), expectedCurrentYearCount,
                role + " currentYearFlightCount");

        JsonNode activity = response.path("activity");
        assertEquals(Set.of("monthly", "daily", "longestStreakDays", "latestStreakDays", "busiestDay"),
                fieldNames(activity), role + " activity properties");
        assertEquals(2, activity.path("monthly").size(), role + " pilot monthly count");
        assertMonth(activity.path("monthly").path(0), 2024, 12, 1, 59, role + " pilot month 1");
        assertMonth(activity.path("monthly").path(1), 2025, 1, 5, 462, role + " pilot month 2");
        assertEquals(6, activity.path("daily").size(), role + " pilot daily count");
        assertDay(activity.path("daily").path(0), "2024-12-31", 1, role + " pilot day 1");
        assertDay(activity.path("daily").path(1), "2025-01-01", 1, role + " pilot day 2");
        assertDay(activity.path("daily").path(2), "2025-01-02", 2, role + " pilot day 3");
        assertDay(activity.path("daily").path(3), "2025-01-03", 0, role + " pilot day 4");
        assertDay(activity.path("daily").path(4), "2025-01-04", 0, role + " pilot day 5");
        assertDay(activity.path("daily").path(5), "2025-01-05", 2, role + " pilot day 6");
        assertIntegral(activity.path("longestStreakDays"), 3, role + " longest streak");
        assertIntegral(activity.path("latestStreakDays"), 1, role + " latest streak");
        assertEquals("2025-01-02", activity.path("busiestDay").path("date").asText(),
                role + " busiest day earliest tie");
        assertIntegral(activity.path("busiestDay").path("flights"), 2, role + " busiest day flights");

        JsonNode footprint = response.path("footprint");
        assertEquals(Set.of("distinctModelCount", "distinctAirfieldCount", "mostUsedModel", "mostUsedAirfield",
                "totalTakeoffs", "totalLandings"), fieldNames(footprint), role + " footprint properties");
        assertIntegral(footprint.path("distinctModelCount"), 3, role + " distinct models");
        assertIntegral(footprint.path("distinctAirfieldCount"), role.equals("VIEWER") ? 2 : 4,
                role + " distinct airfields");
        assertEquals(modelB, footprint.path("mostUsedModel").path("id").longValue(),
                role + " most used model tie duration then id");
        assertEquals(modelBName, footprint.path("mostUsedModel").path("name").asText(),
                role + " most used model name");
        assertIntegral(footprint.path("mostUsedModel").path("flights"), 2, role + " most used model flights");
        assertIntegral(footprint.path("mostUsedModel").path("totalDurationSeconds"), 201,
                role + " most used model duration");
        assertIntegral(footprint.path("totalTakeoffs"), 9, role + " total takeoffs");
        assertIntegral(footprint.path("totalLandings"), 9, role + " total landings");
        if (role.equals("VIEWER")) {
            assertTrue(footprint.path("mostUsedAirfield").path("airfieldId").isNull(),
                    "VIEWER most used airfield hidden id");
            assertTrue(footprint.path("mostUsedAirfield").path("name").isNull(),
                    "VIEWER most used airfield hidden name");
            assertIntegral(footprint.path("mostUsedAirfield").path("flights"), 4,
                    "VIEWER hidden most used flights");
            assertIntegral(footprint.path("mostUsedAirfield").path("totalDurationSeconds"), 362,
                    "VIEWER hidden most used duration");
        } else {
            assertEquals(ownerPrivateField, footprint.path("mostUsedAirfield").path("airfieldId").longValue(),
                    role + " most used airfield id");
            assertEquals(ownerPrivateName, footprint.path("mostUsedAirfield").path("name").asText(),
                    role + " most used airfield name");
            assertIntegral(footprint.path("mostUsedAirfield").path("flights"), 2,
                    role + " most used airfield flights");
            assertIntegral(footprint.path("mostUsedAirfield").path("totalDurationSeconds"), 161,
                    role + " most used airfield duration");
        }
        assertTrue(footprint.path("airfields").isMissingNode(), "pilot footprint has no airfields array");
    }

    private void assertModelStatistics(JsonNode response, String role) {
        assertEquals(Set.of("summary", "activity", "footprint"), fieldNames(response), role + " model root");
        JsonNode summary = response.path("summary");
        assertEquals(Set.of("averageDurationSeconds", "firstFlightDate", "lastFlightDate", "pilotFlights"),
                fieldNames(summary), role + " model summary properties");
        assertIntegral(summary.path("averageDurationSeconds"), 47, role + " model average duration");
        assertEquals("2024-12-31", summary.path("firstFlightDate").asText(), role + " model first date");
        assertEquals("2025-02-06", summary.path("lastFlightDate").asText(), role + " model last date");
        JsonNode pilotFlights = summary.path("pilotFlights");
        assertEquals(4, pilotFlights.size(), role + " model pilotFlights count");
        assertPilotFlights(pilotFlights.path(0), pilotA, pilotAName, 2, role + " pilotFlights 1");
        assertPilotFlights(pilotFlights.path(1), pilotB, pilotBName, 1, role + " pilotFlights 2");
        assertPilotFlights(pilotFlights.path(2), pilotFormer, pilotFormerName, 1, role + " pilotFlights 3");
        assertPilotFlights(pilotFlights.path(3), pilotEmpty, pilotEmptyName, 0, role + " pilotFlights 4");

        JsonNode activity = response.path("activity");
        assertEquals(Set.of("monthly", "lastMaintenanceDate", "flightsSinceLastMaintenance"),
                fieldNames(activity), role + " model activity properties");
        assertEquals(3, activity.path("monthly").size(), role + " model monthly count");
        assertMonth(activity.path("monthly").path(0), 2024, 12, 1, 59, role + " model month 1");
        assertMonth(activity.path("monthly").path(1), 2025, 1, 1, 60, role + " model month 2");
        assertMonth(activity.path("monthly").path(2), 2025, 2, 2, 70, role + " model month 3");
        assertEquals("2025-02-05", activity.path("lastMaintenanceDate").asText(),
                role + " model latest maintenance date includes test entry");
        assertIntegral(activity.path("flightsSinceLastMaintenance"), 1,
                role + " model strict after maintenance count");

        JsonNode footprint = response.path("footprint");
        assertEquals(Set.of("airfields", "averageBatteryPacksPerFlight", "averageTakeoffsPerFlight",
                "averageLandingsPerFlight"), fieldNames(footprint), role + " model footprint properties");
        assertDecimal(footprint.path("averageBatteryPacksPerFlight"), "0.75", role + " model battery average");
        assertDecimal(footprint.path("averageTakeoffsPerFlight"), "1.25", role + " model takeoffs average");
        assertDecimal(footprint.path("averageLandingsPerFlight"), "1.25", role + " model landings average");
        JsonNode airfields = footprint.path("airfields");
        if (role.equals("VIEWER")) {
            assertEquals(2, airfields.size(), role + " model airfields count");
            assertAirfieldEntry(airfields.path(0), publicField, publicFieldName, 3, 129,
                    role + " model airfield 1");
            assertTrue(airfields.path(1).path("airfieldId").isNull(), role + " model hidden airfield id");
            assertTrue(airfields.path(1).path("name").isNull(), role + " model hidden airfield name");
            assertIntegral(airfields.path(1).path("flights"), 1, role + " model hidden airfield flights");
            assertIntegral(airfields.path(1).path("totalDurationSeconds"), 60,
                    role + " model hidden airfield duration");
        } else {
            assertEquals(2, airfields.size(), role + " model airfields count");
            assertAirfieldEntry(airfields.path(0), publicField, publicFieldName, 3, 129,
                    role + " model airfield 1");
            assertAirfieldEntry(airfields.path(1), ownerPrivateField, ownerPrivateName, 1, 60,
                    role + " model airfield 2");
        }
    }

    private void assertRoleParity(Map<String, JsonNode> pilotResponses, Map<String, JsonNode> modelResponses) {
        for (String role : List.of("PILOT", "VIEWER")) {
            assertEquals(pilotResponses.get("ADMIN").path("summary"), pilotResponses.get(role).path("summary"),
                    role + " pilot summary parity");
            assertEquals(pilotResponses.get("ADMIN").path("activity"), pilotResponses.get(role).path("activity"),
                    role + " pilot activity parity");
            assertEquals(pilotResponses.get("ADMIN").path("footprint").path("mostUsedModel"),
                    pilotResponses.get(role).path("footprint").path("mostUsedModel"), role + " pilot model parity");
            assertEquals(pilotResponses.get("ADMIN").path("footprint").path("totalTakeoffs"),
                    pilotResponses.get(role).path("footprint").path("totalTakeoffs"),
                    role + " pilot takeoffs parity");
            assertEquals(pilotResponses.get("ADMIN").path("footprint").path("totalLandings"),
                    pilotResponses.get(role).path("footprint").path("totalLandings"),
                    role + " pilot landings parity");
            assertEquals(modelResponses.get("ADMIN").path("summary"), modelResponses.get(role).path("summary"),
                    role + " model summary parity");
            assertEquals(modelResponses.get("ADMIN").path("activity"), modelResponses.get(role).path("activity"),
                    role + " model activity parity");
            assertEquals(modelResponses.get("ADMIN").path("footprint").path("averageBatteryPacksPerFlight"),
                    modelResponses.get(role).path("footprint").path("averageBatteryPacksPerFlight"),
                    role + " model battery parity");
            assertEquals(modelResponses.get("ADMIN").path("footprint").path("averageTakeoffsPerFlight"),
                    modelResponses.get(role).path("footprint").path("averageTakeoffsPerFlight"),
                    role + " model takeoffs parity");
        }
        String body = pilotResponses.get("PILOT").toString();
        String modelBody = modelResponses.get("PILOT").toString();
        for (String raw : List.of(body, modelBody)) {
            assertFalse(raw.contains(hiddenPrivateName), "PILOT leaked hidden airfield name");
            assertFalse(raw.contains("\"airfieldId\":" + hiddenPrivateField), "PILOT leaked hidden airfield id");
            assertFalse(raw.contains("12.345678") || raw.contains("23.456789"), "PILOT leaked hidden coordinates");
            assertFalse(raw.contains("/api/airfields/"), "PILOT leaked an airfield link");
        }
        for (String raw : List.of(pilotResponses.get("VIEWER").toString(), modelResponses.get("VIEWER").toString())) {
            for (String name : List.of(ownerPrivateName, sharedPrivateName, hiddenPrivateName)) {
                assertFalse(raw.contains(name), "VIEWER leaked private airfield " + name);
            }
            for (long id : List.of(ownerPrivateField, sharedPrivateField, hiddenPrivateField)) {
                assertFalse(raw.contains("\"airfieldId\":" + id), "VIEWER leaked private airfield id " + id);
            }
            assertFalse(raw.contains("/api/airfields/"), "VIEWER leaked an airfield link");
        }
    }

    @Test
    void zeroFlightPilotAndModelReturnZeroAndEmptyShapes() throws Exception {
        long emptyPilotId = createPilot(adminToken, "Statistics Zero Pilot");
        long secondEmptyPilot = createPilot(adminToken, "Statistics Zero Pilot Two");
        long emptyModelId = createModel(adminToken, emptyPilotId, "Statistics Zero Model");
        associatePilot(adminToken, emptyModelId, secondEmptyPilot);
        int currentYear = LocalDate.now(ZoneOffset.UTC).getYear();

        JsonNode pilotStats = ok(viewerToken, "/api/pilots/" + emptyPilotId + "/statistics");
        JsonNode summary = pilotStats.path("summary");
        assertIntegral(summary.path("averageDurationSeconds"), 0, "zero pilot average");
        assertTrue(summary.path("firstFlightDate").isNull(), "zero pilot first date explicit null");
        assertTrue(summary.path("lastFlightDate").isNull(), "zero pilot last date explicit null");
        assertIntegral(summary.path("currentYear"), currentYear, "zero pilot currentYear");
        assertIntegral(summary.path("currentYearFlightCount"), 0, "zero pilot currentYearFlightCount");
        JsonNode activity = pilotStats.path("activity");
        assertEquals(0, activity.path("monthly").size(), "zero pilot monthly empty");
        assertEquals(0, activity.path("daily").size(), "zero pilot daily empty");
        assertIntegral(activity.path("longestStreakDays"), 0, "zero pilot longest streak");
        assertIntegral(activity.path("latestStreakDays"), 0, "zero pilot latest streak");
        assertTrue(activity.path("busiestDay").isNull(), "zero pilot busiest day explicit null");
        JsonNode footprint = pilotStats.path("footprint");
        assertIntegral(footprint.path("distinctModelCount"), 0, "zero pilot distinct models");
        assertIntegral(footprint.path("distinctAirfieldCount"), 0, "zero pilot distinct airfields");
        assertTrue(footprint.path("mostUsedModel").isNull(), "zero pilot most used model null");
        assertTrue(footprint.path("mostUsedAirfield").isNull(), "zero pilot most used airfield null");
        assertIntegral(footprint.path("totalTakeoffs"), 0, "zero pilot takeoffs");
        assertIntegral(footprint.path("totalLandings"), 0, "zero pilot landings");

        JsonNode modelStats = ok(pilotToken, "/api/models/" + emptyModelId + "/statistics");
        JsonNode modelSummary = modelStats.path("summary");
        assertIntegral(modelSummary.path("averageDurationSeconds"), 0, "zero model average");
        assertTrue(modelSummary.path("firstFlightDate").isNull(), "zero model first date null");
        assertTrue(modelSummary.path("lastFlightDate").isNull(), "zero model last date null");
        JsonNode pilotFlights = modelSummary.path("pilotFlights");
        assertEquals(2, pilotFlights.size(), "zero model pilotFlights includes both associated pilots");
        assertPilotFlights(pilotFlights.path(0), emptyPilotId, "Statistics Zero Pilot", 0, "zero model pilot 1");
        assertPilotFlights(pilotFlights.path(1), secondEmptyPilot, "Statistics Zero Pilot Two", 0,
                "zero model pilot 2");
        JsonNode modelActivity = modelStats.path("activity");
        assertEquals(0, modelActivity.path("monthly").size(), "zero model monthly empty");
        assertTrue(modelActivity.path("lastMaintenanceDate").isNull(), "zero model maintenance null");
        assertIntegral(modelActivity.path("flightsSinceLastMaintenance"), 0, "zero model since maintenance");
        JsonNode modelFootprint = modelStats.path("footprint");
        assertEquals(0, modelFootprint.path("airfields").size(), "zero model airfields empty");
        assertDecimal(modelFootprint.path("averageBatteryPacksPerFlight"), "0", "zero model battery average");
        assertDecimal(modelFootprint.path("averageTakeoffsPerFlight"), "0", "zero model takeoffs average");
        assertDecimal(modelFootprint.path("averageLandingsPerFlight"), "0", "zero model landings average");
    }

    @Test
    void halfUpRoundingAndCurrentYearCountsAreExact() throws Exception {
        int currentYear = LocalDate.now(ZoneOffset.UTC).getYear();
        long roundingPilot = createPilot(adminToken, "Statistics Rounding Pilot");
        long roundingModel = createModel(adminToken, roundingPilot, "Statistics Rounding Model");
        long roundingBattery = createBattery(adminToken, roundingPilot, "Statistics Rounding Pack");
        int[] durations = {1, 1, 1, 1, 1, 1, 1, 5};
        for (int index = 0; index < durations.length; index++) {
            createFlight(adminToken, roundingPilot, publicField, roundingModel,
                    index == 0 ? List.of(roundingBattery) : List.of(),
                    "2023-0" + (index + 1) + "-01T10:00:00Z", durations[index], index == 0 ? 2 : 1);
        }
        JsonNode roundingPilotStats = ok(adminToken, "/api/pilots/" + roundingPilot + "/statistics");
        assertIntegral(roundingPilotStats.path("summary").path("averageDurationSeconds"), 2,
                "half-up duration rounding 12/8 = 1.5");
        JsonNode roundingModelStats = ok(adminToken, "/api/models/" + roundingModel + "/statistics");
        assertIntegral(roundingModelStats.path("summary").path("averageDurationSeconds"), 2,
                "half-up model duration rounding 12/8 = 1.5");
        assertDecimal(roundingModelStats.path("footprint").path("averageBatteryPacksPerFlight"), "0.13",
                "half-up battery 1/8 = 0.125");
        assertDecimal(roundingModelStats.path("footprint").path("averageTakeoffsPerFlight"), "1.13",
                "half-up takeoffs 9/8 = 1.125");
        assertDecimal(roundingModelStats.path("footprint").path("averageLandingsPerFlight"), "1.13",
                "half-up landings 9/8 = 1.125");

        long yearPilot = createPilot(adminToken, "Statistics Year Pilot");
        long yearModel = createModel(adminToken, yearPilot, "Statistics Year Model");
        createFlight(adminToken, yearPilot, publicField, yearModel, List.of(),
                (currentYear - 1) + "-12-31T23:50:00Z", 10, 1);
        createFlight(adminToken, yearPilot, publicField, yearModel, List.of(),
                currentYear + "-01-01T00:00:00Z", 20, 1);
        createFlight(adminToken, yearPilot, publicField, yearModel, List.of(),
                currentYear + "-12-31T12:00:00Z", 30, 1);
        JsonNode yearPilotStats = ok(adminToken, "/api/pilots/" + yearPilot + "/statistics");
        assertIntegral(yearPilotStats.path("summary").path("currentYear"), currentYear,
                "server-clock currentYear");
        assertIntegral(yearPilotStats.path("summary").path("currentYearFlightCount"), 2,
                "currentYearFlightCount excludes previous year");
        assertEquals((currentYear - 1) + "-12-31", yearPilotStats.path("summary").path("firstFlightDate").asText(),
                "year pilot first date");
        assertEquals(currentYear + "-12-31", yearPilotStats.path("summary").path("lastFlightDate").asText(),
                "year pilot last date");
        assertEquals(13, yearPilotStats.path("activity").path("monthly").size(),
                "contiguous months across the year boundary");
    }

    @Test
    void maintenanceSelectionUsesLatestDateIncludingTestEntriesAndStrictAfterDate() throws Exception {
        long maintenancePilot = createPilot(adminToken, "Statistics Maintenance Pilot");
        long maintenanceModel = createModel(adminToken, maintenancePilot, "Statistics Maintenance Model");
        createFlight(adminToken, maintenancePilot, publicField, maintenanceModel, List.of(),
                "2025-03-10T23:50:00Z", 10, 1);
        createFlight(adminToken, maintenancePilot, publicField, maintenanceModel, List.of(),
                "2025-03-11T00:00:00Z", 20, 1);
        createFlight(adminToken, maintenancePilot, publicField, maintenanceModel, List.of(),
                "2025-03-05T10:00:00Z", 30, 1);
        createMaintenance(maintenanceModel, "2025-02-01", true);
        createMaintenance(maintenanceModel, "2025-03-01", false);
        createMaintenance(maintenanceModel, "2025-03-10", false);
        createMaintenance(maintenanceModel, "2025-03-10", true);
        JsonNode stats = ok(adminToken, "/api/models/" + maintenanceModel + "/statistics");
        assertEquals("2025-03-10", stats.path("activity").path("lastMaintenanceDate").asText(),
                "latest maintenance date includes test entries and date tie");
        assertIntegral(stats.path("activity").path("flightsSinceLastMaintenance"), 1,
                "strictly after maintenance UTC date");

        long noMaintenancePilot = createPilot(adminToken, "Statistics No Maintenance Pilot");
        long noMaintenanceModel = createModel(adminToken, noMaintenancePilot,
                "Statistics No Maintenance Model");
        createFlight(adminToken, noMaintenancePilot, publicField, noMaintenanceModel, List.of(),
                "2025-04-01T10:00:00Z", 10, 1);
        createFlight(adminToken, noMaintenancePilot, publicField, noMaintenanceModel, List.of(),
                "2025-04-02T10:00:00Z", 20, 1);
        JsonNode noMaintenanceStats = ok(adminToken, "/api/models/" + noMaintenanceModel + "/statistics");
        assertTrue(noMaintenanceStats.path("activity").path("lastMaintenanceDate").isNull(),
                "no maintenance date null");
        assertIntegral(noMaintenanceStats.path("activity").path("flightsSinceLastMaintenance"), 2,
                "no maintenance fallback total flight count");
        assertEquals(ok(adminToken, "/api/models/" + noMaintenanceModel).path("flightCount").longValue(), 2L,
                "no maintenance total matches ModelResponse.flightCount");
    }

    @Test
    void hiddenAirfieldEntrySortsLastOnTieAndHasNullIdentity() throws Exception {
        long tiePilot = createPilot(adminToken, "Statistics Tie Pilot");
        long tieModel = createModel(adminToken, tiePilot, "Statistics Tie Model");
        long tieHidden = createAirfield(adminToken, "Statistics Tie Hidden Field", 11.1, 22.2, pilotFormer,
                "PRIVATE");
        createFlight(adminToken, tiePilot, publicField, tieModel, List.of(), "2025-05-01T10:00:00Z", 100, 1);
        createFlight(adminToken, tiePilot, tieHidden, tieModel, List.of(), "2025-05-02T10:00:00Z", 100, 1);
        JsonNode adminModel = ok(adminToken, "/api/models/" + tieModel + "/statistics");
        JsonNode adminAirfields = adminModel.path("footprint").path("airfields");
        assertEquals(2, adminAirfields.size(), "tie admin airfields count");
        assertAirfieldEntry(adminAirfields.path(0), publicField, publicFieldName, 1, 100,
                "tie admin readable id ascending");
        assertAirfieldEntry(adminAirfields.path(1), tieHidden, "Statistics Tie Hidden Field", 1, 100,
                "tie admin second airfield");
        JsonNode pilotModel = ok(pilotToken, "/api/models/" + tieModel + "/statistics");
        JsonNode pilotAirfields = pilotModel.path("footprint").path("airfields");
        assertEquals(2, pilotAirfields.size(), "tie pilot airfields count");
        assertAirfieldEntry(pilotAirfields.path(0), publicField, publicFieldName, 1, 100,
                "tie pilot readable first");
        assertAirfieldEntry(pilotAirfields.path(1), null, null, 1, 100, "tie pilot hidden last");
        JsonNode pilotStats = ok(pilotToken, "/api/pilots/" + tiePilot + "/statistics");
        assertAirfieldEntry(pilotStats.path("footprint").path("mostUsedAirfield"), publicField, publicFieldName, 1,
                100, "tie pilot most used readable");
        assertFalse(pilotStats.toString().contains("Statistics Tie Hidden Field"), "tie hidden name leaked");
        assertFalse(pilotStats.toString().contains("\"airfieldId\":" + tieHidden), "tie hidden id leaked");
        JsonNode viewerStats = ok(viewerToken, "/api/pilots/" + tiePilot + "/statistics");
        assertFalse(viewerStats.toString().contains("Statistics Tie Hidden Field"), "viewer tie hidden name leaked");
        assertFalse(viewerStats.toString().contains("\"airfieldId\":" + tieHidden), "viewer tie hidden id leaked");
    }

    @Test
    void openApiStatisticsSchemasAndOperationsAreExact() throws Exception {
        JsonNode document = tree(mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertStatisticsOperation(document, "/api/pilots/{id}/statistics", "getPilotStatistics",
                "Get flight statistics for a pilot", PILOT_STATISTICS_DESCRIPTION, "PilotStatisticsResponse");
        assertStatisticsOperation(document, "/api/models/{id}/statistics", "getModelStatistics",
                "Get flight statistics for a model", MODEL_STATISTICS_DESCRIPTION, "ModelStatisticsResponse");

        JsonNode schemas = document.path("components").path("schemas");
        assertResponseSchema(schemas, "PilotStatisticsResponse",
                List.of("summary", "activity", "footprint"), Set.of(),
                Map.of("summary", "#/components/schemas/PilotStatisticsSummaryResponse",
                        "activity", "#/components/schemas/PilotStatisticsActivityResponse",
                        "footprint", "#/components/schemas/PilotStatisticsFootprintResponse"));
        assertResponseSchema(schemas, "PilotStatisticsSummaryResponse",
                List.of("averageDurationSeconds", "firstFlightDate", "lastFlightDate", "currentYear",
                        "currentYearFlightCount"),
                Set.of("firstFlightDate", "lastFlightDate"), Map.of());
        assertResponseSchema(schemas, "PilotStatisticsActivityResponse",
                List.of("monthly", "daily", "longestStreakDays", "latestStreakDays", "busiestDay"),
                Set.of("busiestDay"), Map.of());
        assertResponseSchema(schemas, "PilotStatisticsFootprintResponse",
                List.of("distinctModelCount", "distinctAirfieldCount", "mostUsedModel", "mostUsedAirfield",
                        "totalTakeoffs", "totalLandings"),
                Set.of("mostUsedModel", "mostUsedAirfield"), Map.of());
        assertResponseSchema(schemas, "ModelStatisticsResponse",
                List.of("summary", "activity", "footprint"), Set.of(),
                Map.of("summary", "#/components/schemas/ModelStatisticsSummaryResponse",
                        "activity", "#/components/schemas/ModelStatisticsActivityResponse",
                        "footprint", "#/components/schemas/ModelStatisticsFootprintResponse"));
        assertResponseSchema(schemas, "ModelStatisticsSummaryResponse",
                List.of("averageDurationSeconds", "firstFlightDate", "lastFlightDate", "pilotFlights"),
                Set.of("firstFlightDate", "lastFlightDate"), Map.of());
        assertResponseSchema(schemas, "ModelStatisticsActivityResponse",
                List.of("monthly", "lastMaintenanceDate", "flightsSinceLastMaintenance"),
                Set.of("lastMaintenanceDate"), Map.of());
        assertResponseSchema(schemas, "ModelStatisticsFootprintResponse",
                List.of("airfields", "averageBatteryPacksPerFlight", "averageTakeoffsPerFlight",
                        "averageLandingsPerFlight"), Set.of(), Map.of());
        assertResponseSchema(schemas, "ModelStatisticsPilotFlightsResponse",
                List.of("pilotId", "name", "flights"), Set.of(), Map.of());

        assertPilotStatisticsProperties(schemas);
        assertModelStatisticsProperties(schemas);
        assertReusedSchemas(schemas);
        assertPilotResponseContract(schemas);
    }

    private void assertPilotStatisticsProperties(JsonNode schemas) {
        JsonNode summary = schemas.path("PilotStatisticsSummaryResponse").path("properties");
        assertLongProperty(summary.path("averageDurationSeconds"), "Mean durationSeconds per recorded flight for "
                + "this pilot, rounded half up to the nearest whole second; 0 when the pilot has no recorded "
                + "flights.");
        assertNullableDateProperty(summary.path("firstFlightDate"), "Date of the earliest recorded flight for "
                + "this pilot in the caller's preferred timezone, or null when the pilot has no recorded flights.");
        assertNullableDateProperty(summary.path("lastFlightDate"), "Date of the latest recorded flight for this "
                + "pilot in the caller's preferred timezone, or null when the pilot has no recorded flights.");
        assertIntProperty(summary.path("currentYear"), "int32", 1,
                "Calendar year of the server clock in the caller's preferred timezone when the statistics were "
                        + "calculated.");
        assertLongProperty(summary.path("currentYearFlightCount"), "Number of recorded flights for this pilot whose "
                + "takeoffAt date in the caller's preferred timezone is in currentYear; 0 when none.");

        JsonNode activity = schemas.path("PilotStatisticsActivityResponse").path("properties");
        assertArrayProperty(activity.path("monthly"), "#/components/schemas/FlightStatisticsMonthResponse",
                "One entry for every calendar month in the caller's preferred timezone from the earliest to the "
                        + "latest recorded flight month for this pilot inclusive, sorted by year and month "
                        + "ascending, with zero-flight months included; empty when the pilot has no recorded "
                        + "flights.");
        assertArrayProperty(activity.path("daily"), "#/components/schemas/FlightStatisticsDayResponse",
                "One entry for every calendar date in the caller's preferred timezone from the earliest to the "
                        + "latest recorded flight date for this pilot inclusive, sorted by date ascending, with "
                        + "zero-flight days included; empty when the pilot has no recorded flights.");
        assertIntProperty(activity.path("longestStreakDays"), "int32", 0,
                "Longest run of consecutive calendar dates in the caller's preferred timezone with at least one "
                        + "recorded flight for this pilot; 0 when the pilot has no recorded flights.");
        assertIntProperty(activity.path("latestStreakDays"), "int32", 0,
                "Length of the consecutive-day run in the caller's preferred timezone ending on the last recorded "
                        + "flight date for this pilot; 0 when the pilot has no recorded flights.");
        assertNullableObjectProperty(schemas, activity.path("busiestDay"), "FlightStatisticsDayResponse",
                "Date in the caller's preferred timezone with the most recorded flights for this pilot, choosing "
                        + "the earliest date on a tie; null when the pilot has no recorded flights.");

        JsonNode footprint = schemas.path("PilotStatisticsFootprintResponse").path("properties");
        assertLongProperty(footprint.path("distinctModelCount"),
                "Number of distinct aircraft models in this pilot's recorded flights; 0 when none.");
        assertLongProperty(footprint.path("distinctAirfieldCount"),
                "Number of distinct readable airfields in this pilot's recorded flights, plus one combined hidden "
                        + "entry when any recorded flight uses an airfield the caller cannot read; 0 when none.");
        assertNullableObjectProperty(schemas, footprint.path("mostUsedModel"), "FlightStatisticsRankingResponse",
                "Model with the most recorded flights for this pilot, ties broken by totalDurationSeconds "
                        + "descending and model ID ascending; null when the pilot has no recorded flights.");
        assertNullableObjectProperty(schemas, footprint.path("mostUsedAirfield"),
                "FlightStatisticsAirfieldRankingResponse",
                "Most-used airfield for this pilot, with unreadable airfields combined into one hidden entry that "
                        + "has null airfieldId and name and sorts last on ties; ties broken by totalDurationSeconds "
                        + "descending and readable airfield ID ascending; null when the pilot has no recorded "
                        + "flights.");
        assertLongProperty(footprint.path("totalTakeoffs"),
                "Sum of takeoffLandingCount over this pilot's recorded flights; 0 when none.");
        assertLongProperty(footprint.path("totalLandings"),
                "Sum of takeoffLandingCount over this pilot's recorded flights because each flight has one shared "
                        + "takeoff and landing count; 0 when none.");
    }

    private void assertModelStatisticsProperties(JsonNode schemas) {
        JsonNode summary = schemas.path("ModelStatisticsSummaryResponse").path("properties");
        assertLongProperty(summary.path("averageDurationSeconds"), "Mean durationSeconds per recorded flight for "
                + "this model, rounded half up to the nearest whole second; 0 when the model has no recorded "
                + "flights.");
        assertNullableDateProperty(summary.path("firstFlightDate"), "Date of the earliest recorded flight for "
                + "this model in the caller's preferred timezone, or null when the model has no recorded flights.");
        assertNullableDateProperty(summary.path("lastFlightDate"), "Date of the latest recorded flight for this "
                + "model in the caller's preferred timezone, or null when the model has no recorded flights.");
        assertArrayProperty(summary.path("pilotFlights"),
                "#/components/schemas/ModelStatisticsPilotFlightsResponse",
                "One entry for every pilot who is currently associated with this model or has at least one recorded "
                        + "flight on this model, sorted by flights descending and pilot ID ascending; current "
                        + "associated pilots with no recorded flights appear with flights 0.");

        JsonNode activity = schemas.path("ModelStatisticsActivityResponse").path("properties");
        assertArrayProperty(activity.path("monthly"), "#/components/schemas/FlightStatisticsMonthResponse",
                "One entry for every calendar month in the caller's preferred timezone from the earliest to the "
                        + "latest recorded flight month for this model inclusive, sorted by year and month "
                        + "ascending, with zero-flight months included; empty when the model has no recorded "
                        + "flights.");
        assertNullableDateProperty(activity.path("lastMaintenanceDate"),
                "Date of the latest maintenance entry for this model, including test entries, choosing the greatest "
                        + "date then the greatest entry ID on a tie; null when the model has no maintenance entries.");
        assertLongProperty(activity.path("flightsSinceLastMaintenance"),
                "Number of recorded flights for this model whose takeoffAt date in the caller's preferred "
                        + "timezone is strictly after lastMaintenanceDate; equal to the model's total recorded "
                        + "flight count when the model has no maintenance entries; 0 when there are no flights.");

        JsonNode footprint = schemas.path("ModelStatisticsFootprintResponse").path("properties");
        assertArrayProperty(footprint.path("airfields"),
                "#/components/schemas/FlightStatisticsAirfieldRankingResponse",
                "Readable airfields used by this model's recorded flights, plus one combined hidden entry with null "
                        + "airfieldId and name when any recorded flight uses an airfield the caller cannot read, "
                        + "sorted by flights descending, totalDurationSeconds descending, and readable airfield ID "
                        + "ascending with the hidden entry last on ties; empty when the model has no recorded "
                        + "flights.");
        assertNumberProperty(footprint.path("averageBatteryPacksPerFlight"),
                "Mean number of distinct batteries per recorded flight for this model, rounded half up to two "
                        + "decimal places; 0 when the model has no recorded flights.");
        assertNumberProperty(footprint.path("averageTakeoffsPerFlight"),
                "Mean takeoffLandingCount per recorded flight for this model, rounded half up to two decimal "
                        + "places; 0 when the model has no recorded flights.");
        assertNumberProperty(footprint.path("averageLandingsPerFlight"),
                "Mean landing count per recorded flight for this model, equal to averageTakeoffsPerFlight, rounded "
                        + "half up to two decimal places; 0 when the model has no recorded flights.");

        JsonNode pilotFlights = schemas.path("ModelStatisticsPilotFlightsResponse").path("properties");
        JsonNode pilotId = pilotFlights.path("pilotId");
        assertEquals("integer", pilotId.path("type").asText(), "pilotId type");
        assertEquals("int64", pilotId.path("format").asText(), "pilotId format");
        assertFalse(pilotId.has("minimum"), "pilotId must not set minimum");
        assertFalse(pilotId.has("maximum"), "pilotId must not set maximum");
        assertEquals("Pilot ID.", pilotId.path("description").asText(), "pilotId description");
        JsonNode name = pilotFlights.path("name");
        assertEquals("string", name.path("type").asText(), "name type");
        assertFalse(name.path("type").isArray(), "name must not be nullable");
        assertEquals("Pilot name.", name.path("description").asText(), "name description");
        assertLongProperty(pilotFlights.path("flights"),
                "Number of recorded flights for this pilot on this model; 0 when the pilot is currently associated "
                        + "and has no recorded flight.");
    }

    private void assertReusedSchemas(JsonNode schemas) {
        assertTrue(schemas.path("FlightStatisticsDayResponse").isObject());
        assertTrue(schemas.path("FlightStatisticsMonthResponse").isObject());
        assertTrue(schemas.path("FlightStatisticsRankingResponse").isObject());
        assertTrue(schemas.path("FlightStatisticsAirfieldRankingResponse").isObject());
        assertTrue(schemas.path("PilotStatisticsDayResponse").isMissingNode(),
                "must not duplicate FlightStatisticsDayResponse");
        assertTrue(schemas.path("PilotStatisticsMonthResponse").isMissingNode(),
                "must not duplicate FlightStatisticsMonthResponse");
        assertTrue(schemas.path("PilotStatisticsRankingResponse").isMissingNode(),
                "must not duplicate FlightStatisticsRankingResponse");
        assertTrue(schemas.path("PilotStatisticsAirfieldRankingResponse").isMissingNode(),
                "must not duplicate FlightStatisticsAirfieldRankingResponse");
        assertTrue(schemas.path("ModelStatisticsAirfieldRankingResponse").isMissingNode(),
                "must not duplicate FlightStatisticsAirfieldRankingResponse");
        assertTrue(schemas.path("ModelStatisticsMonthResponse").isMissingNode(),
                "must not duplicate FlightStatisticsMonthResponse");
    }

    private void assertPilotResponseContract(JsonNode schemas) {
        JsonNode pilot = schemas.path("PilotResponse");
        JsonNode properties = pilot.path("properties");
        assertEquals(List.of("id", "name", "description", "registration", "managerIds", "imageUrl",
                        "flightCount", "totalDurationSeconds", "lastFlightDate"), orderedFieldNames(properties),
                "PilotResponse property order");
        assertEquals(Set.copyOf(orderedFieldNames(properties)), textSet(pilot.path("required"), "PilotResponse"),
                "PilotResponse required");
        assertEquals(Set.of("description", "registration", "lastFlightDate"), nullableProperties(pilot),
                "PilotResponse nullable");
        JsonNode lastFlight = properties.path("lastFlightDate");
        assertEquals(List.of("string", "null"), textList(lastFlight.path("type"), "lastFlightDate type"),
                "lastFlightDate type");
        assertEquals("date", lastFlight.path("format").asText(), "lastFlightDate format");
        assertEquals(LAST_FLIGHT_DESCRIPTION, lastFlight.path("description").asText(),
                "lastFlightDate description");
        Set<String> allowedLastFlightDate = Set.of("AirfieldResponse", "PilotResponse",
                "PilotStatisticsSummaryResponse", "ModelStatisticsSummaryResponse");
        schemas.fields().forEachRemaining(entry -> {
            if (!allowedLastFlightDate.contains(entry.getKey())
                    && entry.getValue().path("properties").isObject()) {
                assertFalse(entry.getValue().path("properties").has("lastFlightDate"),
                        entry.getKey() + " must not expose lastFlightDate");
            }
        });
        assertAirfieldResponseContract(schemas);
        for (String schemaName : List.of("ModelResponse", "PilotRequest", "ModelRequest", "ModelUpdateRequest",
                "ModelRecord", "PilotRecord", "FlightResponse", "BackupDocument")) {
            assertFalse(schemas.path(schemaName).path("properties").has("lastFlightDate"),
                    schemaName + " must not expose lastFlightDate");
        }
        JsonNode modelResponse = schemas.path("ModelResponse");
        assertEquals(Set.of("id", "pilots", "name", "buildDate", "status", "type", "imageUrl",
                "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl",
                "notes", "flightCount", "totalDurationSeconds"),
                fieldNames(modelResponse.path("properties")), "ModelResponse unchanged");
    }

    private void assertAirfieldResponseContract(JsonNode schemas) {
        JsonNode airfield = schemas.path("AirfieldResponse");
        JsonNode properties = airfield.path("properties");
        assertEquals(List.of("id", "name", "latitude", "longitude", "elevationMeters", "types", "websiteUrl",
                        "madbId", "ownerPilotId", "visibility", "canEdit", "aeroclub", "flightCount",
                        "lastFlightDate"), orderedFieldNames(properties), "AirfieldResponse property order");
        assertEquals(Set.copyOf(orderedFieldNames(properties)), textSet(airfield.path("required"),
                "AirfieldResponse"), "AirfieldResponse required");
        assertEquals(Set.of("elevationMeters", "websiteUrl", "madbId", "ownerPilotId", "lastFlightDate",
                "aeroclub"), nullableProperties(airfield), "AirfieldResponse nullable");
        assertLongProperty(properties.path("flightCount"), AIRFIELD_FLIGHT_COUNT_DESCRIPTION);
        assertNullableDateProperty(properties.path("lastFlightDate"), AIRFIELD_LAST_FLIGHT_DESCRIPTION);
        assertFalse(schemas.path("AirfieldRequest").path("properties").has("flightCount"),
                "AirfieldRequest must not expose flightCount");
        assertFalse(schemas.path("AirfieldRequest").path("properties").has("lastFlightDate"),
                "AirfieldRequest must not expose lastFlightDate");
    }

    private void assertStatisticsOperation(JsonNode document, String path, String operationId, String summary,
            String description, String responseSchema) {
        JsonNode operation = document.path("paths").path(path).path("get");
        assertEquals(List.of("Statistics"), textList(operation.path("tags"), "tag"), path + " tag");
        assertEquals(summary, operation.path("summary").asText(), path + " summary");
        assertEquals(description, operation.path("description").asText(), path + " description");
        assertEquals(operationId, operation.path("operationId").asText(), path + " operationId");
        assertTrue(operation.path("security").isArray() && operation.path("security").toString()
                .contains("bearerAuth"), path + " bearer security");
        JsonNode parameters = operation.path("parameters");
        assertEquals(1, parameters.size(), path + " parameter count");
        JsonNode id = parameters.path(0);
        assertEquals("id", id.path("name").asText(), path + " parameter name");
        assertEquals("path", id.path("in").asText(), path + " parameter location");
        assertTrue(id.path("required").asBoolean(), path + " id required");
        assertEquals("integer", id.path("schema").path("type").asText(), path + " id type");
        assertEquals("int64", id.path("schema").path("format").asText(), path + " id format");
        assertEquals(Set.of("200", "400", "401", "404"), fieldNames(operation.path("responses")),
                path + " response keys");
        assertEquals("#/components/schemas/" + responseSchema,
                operation.path("responses").path("200").path("content").path("application/json").path("schema")
                        .path("$ref").asText(), path + " response schema");
        for (String status : List.of("400", "401", "404")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    operation.path("responses").path(status).path("content").path("application/json").path("schema")
                            .path("$ref").asText(), path + " " + status + " schema");
        }
        assertFalse(operation.path("responses").has("403"), path + " must not document 403");
        assertFalse(operation.path("responses").has("409"), path + " must not document 409");
    }

    private void assertResponseSchema(JsonNode schemas, String name, List<String> properties,
            Set<String> nullable, Map<String, String> refs) {
        JsonNode schema = schemas.path(name);
        assertTrue(schema.isObject(), name + " schema must exist");
        assertEquals(properties, orderedFieldNames(schema.path("properties")), name + " property order");
        assertEquals(Set.copyOf(properties), textSet(schema.path("required"), name + " required"),
                name + " required");
        assertEquals(nullable, nullableProperties(schema), name + " nullable");
        schema.path("properties").fields().forEachRemaining(entry -> {
            JsonNode property = entry.getValue();
            assertTrue(property.path("description").isTextual()
                            && !property.path("description").asText().isBlank(),
                    name + "." + entry.getKey() + " must have a nonblank description");
        });
        refs.forEach((property, reference) -> {
            JsonNode target = schema.path("properties").path(property);
            assertEquals(reference, target.path("$ref").asText(), name + "." + property + " ref");
            assertFalse(target.has("properties"), name + "." + property + " must not duplicate the referenced schema");
        });
    }

    private void assertArrayProperty(JsonNode property, String itemRef, String description) {
        assertTrue(property.isObject(), "array property must be an object schema");
        assertEquals("array", property.path("type").asText(), "array type");
        assertEquals(itemRef, property.path("items").path("$ref").asText(), "array item ref");
        assertEquals(description, property.path("description").asText(), "array description");
    }

    private void assertLongProperty(JsonNode property, String description) {
        assertIntProperty(property, "int64", 0, description);
    }

    private void assertIntProperty(JsonNode property, String format, int minimum, String description) {
        assertTrue(property.isObject(), "integer property must be an object schema");
        assertEquals("integer", property.path("type").asText(), "integer type");
        assertEquals(format, property.path("format").asText(), "integer format");
        assertEquals(minimum, property.path("minimum").intValue(), "integer minimum");
        assertFalse(property.has("maximum"), "integer property must not set maximum");
        assertFalse(property.has("nullable"), "integer property must not set nullable");
        assertFalse(property.has("anyOf"), "integer property must not use anyOf");
        assertFalse(property.has("oneOf"), "integer property must not use oneOf");
        assertEquals(description, property.path("description").asText(), "integer description");
    }

    private void assertNumberProperty(JsonNode property, String description) {
        assertTrue(property.isObject(), "number property must be an object schema");
        assertEquals("number", property.path("type").asText(), "number type");
        assertFalse(property.has("format"), "number property must not set format");
        assertEquals(0, property.path("minimum").intValue(), "number minimum");
        assertFalse(property.has("maximum"), "number property must not set maximum");
        assertFalse(property.has("nullable"), "number property must not set nullable");
        assertEquals(description, property.path("description").asText(), "number description");
    }

    private void assertNullableDateProperty(JsonNode property, String description) {
        assertTrue(property.isObject(), "nullable date property must be an object schema");
        assertEquals(List.of("string", "null"), textList(property.path("type"), "date type"), "date type");
        assertEquals("date", property.path("format").asText(), "date format");
        assertEquals(description, property.path("description").asText(), "date description");
        assertFalse(property.has("nullable"), "nullable date must not set nullable flag");
        assertFalse(property.has("anyOf"), "nullable date must not use anyOf");
    }

    private void assertNullableObjectProperty(JsonNode schemas, JsonNode property, String referencedSchema,
            String description) {
        assertTrue(property.isObject(), "nullable object property must be an object schema");
        assertEquals(Set.of("description", "oneOf"), fieldNames(property), "nullable object property keys");
        assertFalse(property.has("$ref"), "nullable object property must not keep a sibling ref");
        assertFalse(property.has("type"), "nullable object property must not set a type sibling");
        assertFalse(property.has("properties"), "nullable object property must not inline properties");
        assertFalse(property.has("required"), "nullable object property must not inline required properties");
        assertFalse(property.has("anyOf"), "nullable object property must not use anyOf");
        assertEquals(description, property.path("description").asText(), "nullable object description");
        JsonNode branches = property.path("oneOf");
        assertTrue(branches.isArray() && branches.size() == 2, "nullable object property oneOf");
        assertTrue(branches.path(0).isObject(), "nullable object ref branch must be an object schema");
        assertEquals(Set.of("$ref"), fieldNames(branches.path(0)), "nullable object ref branch keys");
        assertEquals("#/components/schemas/" + referencedSchema,
                branches.path(0).path("$ref").asText(), "nullable object ref");
        assertTrue(branches.path(1).isObject(), "nullable object null branch must be an object schema");
        assertEquals(Set.of("type"), fieldNames(branches.path(1)), "nullable object null branch keys");
        assertEquals("null", branches.path(1).path("type").asText(), "nullable object null branch type");
        assertTrue(schemas.path(referencedSchema).isObject(), referencedSchema + " schema must exist");
    }

    private void assertPilotFlights(JsonNode entry, long pilotId, String name, long flights, String label) {
        assertEquals(Set.of("pilotId", "name", "flights"), fieldNames(entry), label + " properties");
        assertIntegral(entry.path("pilotId"), pilotId, label + " pilotId");
        assertEquals(name, entry.path("name").asText(), label + " name");
        assertIntegral(entry.path("flights"), flights, label + " flights");
    }

    private void assertMonth(JsonNode entry, int year, int month, long flights, long duration, String label) {
        assertEquals(Set.of("year", "month", "flights", "totalDurationSeconds"), fieldNames(entry),
                label + " properties");
        assertIntegral(entry.path("year"), year, label + " year");
        assertIntegral(entry.path("month"), month, label + " month");
        assertIntegral(entry.path("flights"), flights, label + " flights");
        assertIntegral(entry.path("totalDurationSeconds"), duration, label + " duration");
    }

    private void assertDay(JsonNode entry, String date, long flights, String label) {
        assertEquals(Set.of("date", "flights"), fieldNames(entry), label + " properties");
        assertEquals(date, entry.path("date").asText(), label + " date");
        assertIntegral(entry.path("flights"), flights, label + " flights");
    }

    private JsonNode ok(String token, String path) throws Exception {
        return tree(mockMvc.perform(get(path).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private String listBody(String token, String path) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private void assertErrorMessage(JsonNode body, String message) {
        assertEquals(Set.of("timestamp", "status", "error", "message", "fieldErrors"), fieldNames(body),
                "error body properties");
        assertEquals(404, body.path("status").intValue(), "error status");
        assertEquals(message, body.path("message").asText(), "error message");
        assertTrue(body.path("fieldErrors").isObject(), "error fieldErrors object");
    }

    private void assertIntegral(JsonNode node, long expected, String label) {
        assertTrue(node.isIntegralNumber(), label + " must be an integral number but was " + node);
        assertEquals(expected, node.longValue(), label);
    }

    private void assertDecimal(JsonNode node, String expected, String label) {
        assertTrue(node.isNumber(), label + " must be a number but was " + node);
        assertEquals(0, new BigDecimal(expected).compareTo(node.decimalValue()), label + " was " + node);
    }

    private void assertAirfieldEntry(JsonNode entry, Long id, String name, long flights, long duration,
            String label) {
        assertEquals(Set.of("airfieldId", "name", "flights", "totalDurationSeconds"), fieldNames(entry),
                label + " properties");
        if (id == null) {
            assertTrue(entry.path("airfieldId").isNull(), label + " hidden id null");
            assertTrue(entry.path("name").isNull(), label + " hidden name null");
        } else {
            assertIntegral(entry.path("airfieldId"), id, label + " id");
            assertEquals(name, entry.path("name").asText(), label + " name");
        }
        assertIntegral(entry.path("flights"), flights, label + " flights");
        assertIntegral(entry.path("totalDurationSeconds"), duration, label + " duration");
    }

    private Set<String> fieldNames(JsonNode node) {
        assertTrue(node.isObject(), "Expected a JSON object");
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private List<String> orderedFieldNames(JsonNode node) {
        assertTrue(node.isObject(), "Expected a JSON object");
        List<String> names = new ArrayList<>();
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

    private List<String> textList(JsonNode node, String label) {
        assertTrue(node.isArray(), label + " must be an array");
        List<String> values = new ArrayList<>();
        node.forEach(value -> {
            assertTrue(value.isTextual(), label + " entries must be strings");
            values.add(value.textValue());
        });
        return values;
    }

    private Set<String> nullableProperties(JsonNode schema) {
        Set<String> nullable = new HashSet<>();
        schema.path("properties").fields().forEachRemaining(entry -> {
            JsonNode property = entry.getValue();
            boolean nullableType = property.path("type").isArray()
                    && textSet(property.path("type"), entry.getKey() + " types").contains("null");
            boolean nullableRef = (property.path("anyOf").isArray()
                    && property.path("anyOf").findValuesAsText("type").contains("null"))
                    || (property.path("oneOf").isArray()
                    && property.path("oneOf").findValuesAsText("type").contains("null"));
            if (nullableType || nullableRef || property.path("nullable").asBoolean(false)) {
                nullable.add(entry.getKey());
            }
        });
        return nullable;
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

    private void createMaintenance(long modelId, String date, boolean testEntry) throws Exception {
        mockMvc.perform(json(post("/api/models/{modelId}/maintenance", modelId), adminToken)
                        .content(MAPPER.writeValueAsString(Map.of("date", date, "testEntry", testEntry))))
                .andExpect(status().isCreated());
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

    private record Account(String username, long userId) {
    }
}
