package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class FlightWeatherBackfillApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "PilotPassword123!";
    private static final String ADMIN_PASSWORD = "StrongTestPassword123!";
    private static final String STATION_PATH = "/v1/station/historical/klima-v2-10min/filter";
    private static final String OBSERVATION_PATH = "/v1/station/historical/klima-v2-10min";
    private static final String STATION_LIST = "{\"matching_stations\":["
            + station("good-station-a", "Good Station A", 47.0, 15.0) + ","
            + station("good-station-b", "Good Station B", 47.0, 15.1) + ","
            + station("nulls-station", "Nulls Station", 47.0, 15.2) + ","
            + station("error-station", "Error Station", 47.0, 15.3) + ","
            + station("malformed-station", "Malformed Station", 47.0, 15.4) + ","
            + station("timeout-station", "Timeout Station", 47.0, 15.5) + ","
            + station("rate-limit-station", "Rate Limit Station", 47.0, 15.6) + ","
            + station("recheck-station", "Recheck Station", 47.0, 15.8) + ","
            + station("skip-recheck-station", "Skip Recheck Station", 47.0, 15.9) + ","
            + station("hot-station", "Hot Station", 48.0, 16.0) + ","
            + station("negative-wind-station", "Negative Wind Station", 48.0, 16.1) + ","
            + station("boundary-station", "Boundary Station", 48.0, 16.2) + ","
            + station("valid-station", "Valid Station", 48.0, 16.3)
            + "]}";
    private static final AtomicLong TAKEOFF_SEQUENCE = new AtomicLong();
    private static final StubServer STUB = new StubServer();

    @DynamicPropertySource
    static void backfillProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:flightlog-weather-backfill-"
                + UUID.randomUUID().toString().replace("-", "")
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
        registry.add("flightlog.weather.geosphere.base-url", STUB::baseUrl);
        registry.add("flightlog.weather.geosphere.timeout-millis", () -> "800");
        registry.add("flightlog.weather.geosphere.backfill-request-interval-millis", () -> "0");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        STUB.reset();
        adminToken = login("test-admin", ADMIN_PASSWORD);
    }

    @AfterAll
    static void stopStub() {
        STUB.stop();
    }

    @Test
    void previewCountsEveryEligibleFlightWithoutProviderRequestOrWrite() throws Exception {
        Resources resources = createResources("preview", 15.0);
        long allSetId = createFlight(resources, Map.of(
                "temperatureCelsius", new BigDecimal("12.5"),
                "windSpeedKmh", new BigDecimal("4.1"),
                "windGustKmh", new BigDecimal("9.0"),
                "windDirectionDegrees", 0,
                "airPressureHpa", new BigDecimal("1013.3"),
                "humidityPercent", new BigDecimal("55.6"),
                "sunDurationSeconds", 124));
        createFlight(resources, Map.of("temperatureCelsius", new BigDecimal("15.50")));
        createFlight(resources, Map.of());
        long privateAirfieldId = createAirfield("Preview private field", 47.0, 15.0, resources.pilotId(),
                "PRIVATE");
        Map<String, Object> privateFlight = flightBody(resources, Map.of());
        privateFlight.put("airfieldId", privateAirfieldId);
        createFlightBody(privateFlight);
        assertTrue(allSetId > 0);
        STUB.reset();

        long flightsBefore = tableCount("flights");
        long auditsBefore = tableCount("audit_entries");
        String body = mockMvc.perform(authenticated(get("/api/flights/weather-backfill/preview"), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertEquals(1, response.size(), "preview response has one property");
        assertTrue(response.path("eligibleFlightCount").isIntegralNumber(), "eligibleFlightCount integer");
        assertEquals(3, response.path("eligibleFlightCount").longValue());
        assertTrue(STUB.requests().isEmpty(), "preview must send no provider request");
        assertEquals(flightsBefore, tableCount("flights"), "preview writes no flight");
        assertEquals(auditsBefore, tableCount("audit_entries"), "preview writes no audit");
    }

    @Test
    void applyFillsOnlyNullMeasurementFieldsAndReportsExactCounts() throws Exception {
        Resources resources = createResources("apply", 15.0);
        long batteryId = createBattery(resources.pilotId());
        long secondAirfieldId = createAirfield("Apply second field", 47.0, 15.1, null, "PUBLIC");
        long allSetId = createFlight(resources, Map.of(
                "temperatureCelsius", new BigDecimal("12.5"),
                "windSpeedKmh", new BigDecimal("4.1"),
                "windGustKmh", new BigDecimal("9.0"),
                "windDirectionDegrees", 0,
                "airPressureHpa", new BigDecimal("1013.3"),
                "humidityPercent", new BigDecimal("55.6"),
                "sunDurationSeconds", 124,
                "weatherCategory", "SUNNY"));
        String allSetBefore = readFlight(allSetId);

        Map<String, Object> partialFields = new LinkedHashMap<>();
        partialFields.put("batteryIds", List.of(batteryId));
        partialFields.put("event", "Preserved event");
        partialFields.put("batteryConnectionMode", "SERIES");
        partialFields.put("purpose", "TRAINING");
        partialFields.put("weather", "  Preserved weather  ");
        partialFields.put("weatherCategory", "FOG");
        partialFields.put("temperatureCelsius", new BigDecimal("15.50"));
        partialFields.put("energyUsedWh", new BigDecimal("123.4500"));
        partialFields.put("fuelUsedMl", new BigDecimal("12.5000"));
        partialFields.put("motorRunTimeSeconds", 45);
        long partialId = createFlight(resources, partialFields);
        Map<String, Object> secondFlightFields = flightBody(resources, Map.of());
        secondFlightFields.put("airfieldId", secondAirfieldId);
        long secondId = createFlightBody(secondFlightFields);
        assertTrue(allSetId < partialId && partialId < secondId);
        STUB.reset();

        String body = mockMvc.perform(authenticated(post("/api/flights/weather-backfill"), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertEquals(Set.of("candidateCount", "attemptedCount", "updatedCount", "skippedCount", "rateLimited"),
                fieldNames(response));
        assertCounts(response, 2, 2, 2, 0);
        assertFalse(response.path("rateLimited").booleanValue());
        assertEquals(response.path("updatedCount").longValue() + response.path("skippedCount").longValue(),
                response.path("attemptedCount").longValue());
        assertEquals(response.path("candidateCount").longValue(), response.path("attemptedCount").longValue());

        List<RecordedRequest> requests = STUB.requests();
        assertEquals(3, requests.size(), "one station list request and one observation per attempted flight");
        assertEquals(STATION_PATH, requests.get(0).path());
        assertEquals(OBSERVATION_PATH, requests.get(1).path());
        assertEquals(OBSERVATION_PATH, requests.get(2).path());
        assertEquals("good-station-a", stationId(requests.get(1).query()));
        assertEquals("good-station-b", stationId(requests.get(2).query()));
        assertNoTawesRequests(requests);

        JsonNode partial = MAPPER.readTree(readFlight(partialId));
        assertEquals(resources.pilotId(), partial.path("pilotId").longValue());
        assertEquals(resources.modelId(), partial.path("modelId").longValue());
        assertEquals(resources.airfieldId(), partial.path("airfieldId").longValue());
        assertEquals(List.of(batteryId), longList(partial.path("batteryIds")));
        assertEquals("Preserved event", partial.path("event").asText());
        assertEquals("SERIES", partial.path("batteryConnectionMode").asText());
        assertEquals("TRAINING", partial.path("purpose").asText());
        assertEquals("Preserved weather", partial.path("weather").asText());
        assertEquals("FOG", partial.path("weatherCategory").asText());
        assertEquals(480, partial.path("durationSeconds").intValue());
        assertEquals(45, partial.path("motorRunTimeSeconds").intValue());
        assertDecimal(partial, "temperatureCelsius", "15.50");
        assertDecimal(partial, "windSpeedKmh", "4.1");
        assertDecimal(partial, "windGustKmh", "9.0");
        assertEquals(0, partial.path("windDirectionDegrees").intValue());
        assertDecimal(partial, "airPressureHpa", "1013.3");
        assertDecimal(partial, "humidityPercent", "55.6");
        assertEquals(124, partial.path("sunDurationSeconds").intValue());
        assertDecimal(partial, "energyUsedWh", "123.4500");
        assertDecimal(partial, "fuelUsedMl", "12.5000");
        assertEquals("15.50", storedDecimal(partialId, "temperature_celsius"));
        assertEquals("4.1", storedDecimal(partialId, "wind_speed_kmh"));
        assertEquals("9.0", storedDecimal(partialId, "wind_gust_kmh"));
        assertEquals("1013.3", storedDecimal(partialId, "air_pressure_hpa"));
        assertEquals("55.6", storedDecimal(partialId, "humidity_percent"));
        assertEquals("123.4500", storedDecimal(partialId, "energy_used_wh"));
        assertEquals("12.5000", storedDecimal(partialId, "fuel_used_ml"));
        assertEquals("Preserved weather", storedString(partialId, "weather"));
        assertEquals("FOG", storedString(partialId, "weather_category"));
        assertEquals("SUNNY", storedString(allSetId, "weather_category"));
        assertTrue(storedString(secondId, "weather_category") == null,
                "Backfill never writes a weather category");
        assertSameFlight(allSetBefore, readFlight(allSetId), "all-set flight stays unchanged");
        assertEquals(1, auditCount(partialId, "Weather suggestion applied"));
        assertEquals(0, auditCount(allSetId, "Weather suggestion applied"));
        assertEquals(1, auditCount(secondId, "Weather suggestion applied"));
        JsonNode second = MAPPER.readTree(readFlight(secondId));
        assertDecimal(second, "temperatureCelsius", "20.0");
        assertDecimal(second, "windSpeedKmh", "7.2");
        assertDecimal(second, "windGustKmh", "10.8");
        assertEquals(90, second.path("windDirectionDegrees").intValue());
        assertDecimal(second, "airPressureHpa", "1000.0");
        assertDecimal(second, "humidityPercent", "50.0");
        assertEquals(60, second.path("sunDurationSeconds").intValue());
        assertTrue(second.path("weatherCategory").isNull(),
                "Backfill leaves a null weather category as null");

        int requestsBeforeSecondRun = STUB.requests().size();
        String secondBody = mockMvc.perform(authenticated(post("/api/flights/weather-backfill"), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode secondResponse = MAPPER.readTree(secondBody);
        assertCounts(secondResponse, 0, 0, 0, 0);
        assertFalse(secondResponse.path("rateLimited").booleanValue());
        assertEquals(requestsBeforeSecondRun, STUB.requests().size(),
                "a second run with no eligible flights sends no provider request");
        assertEquals(1, auditCount(partialId, "Weather suggestion applied"));
    }

    @Test
    void applySkipsFailedSuggestionsAndContinues() throws Exception {
        Resources resources = createResources("skip", 15.0);
        List<Long> skippedFlights = new ArrayList<>();
        skippedFlights.add(createFlightAt(resources, 15.2));
        skippedFlights.add(createFlightAt(resources, 15.3));
        skippedFlights.add(createFlightAt(resources, 15.4));
        skippedFlights.add(createFlightAt(resources, 15.5));
        Map<Long, String> before = new LinkedHashMap<>();
        for (Long id : skippedFlights) {
            before.put(id, readFlight(id));
        }
        long goodFlightId = createFlightAt(resources, 15.0);
        STUB.reset();

        String body = mockMvc.perform(authenticated(post("/api/flights/weather-backfill"), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertCounts(response, 5, 5, 1, 4);
        assertFalse(response.path("rateLimited").booleanValue());
        assertEquals(response.path("updatedCount").longValue() + response.path("skippedCount").longValue(),
                response.path("attemptedCount").longValue());

        for (Long id : skippedFlights) {
            assertSameFlight(before.get(id), readFlight(id), "failed flight " + id + " stays unchanged");
            assertEquals(0, auditCount(id, "Weather suggestion applied"));
        }
        JsonNode good = MAPPER.readTree(readFlight(goodFlightId));
        assertDecimal(good, "temperatureCelsius", "12.3");
        assertEquals(1, auditCount(goodFlightId, "Weather suggestion applied"));
        List<RecordedRequest> requests = STUB.requests();
        assertEquals(1, stationListRequests(requests).size());
        assertEquals(5, observationRequests(requests).size());
        assertNoTawesRequests(requests);
    }

    @Test
    void applySkipsSuggestedValuesThatViolateFlightContextRules() throws Exception {
        Resources resources = createResources("invalid-values", 16.0);
        long hotAirfieldId = createAirfield("Hot field " + UUID.randomUUID(), 48.0, 16.0, null, "PUBLIC");
        long negativeWindAirfieldId = createAirfield("Negative wind field " + UUID.randomUUID(), 48.0, 16.1,
                null, "PUBLIC");
        long boundaryAirfieldId = createAirfield("Boundary field " + UUID.randomUUID(), 48.0, 16.2, null,
                "PUBLIC");
        long validAirfieldId = createAirfield("Valid field " + UUID.randomUUID(), 48.0, 16.3, null, "PUBLIC");
        Map<String, Object> otherMeasurements = new LinkedHashMap<>();
        otherMeasurements.put("windSpeedKmh", new BigDecimal("4.1"));
        otherMeasurements.put("windGustKmh", new BigDecimal("9.0"));
        otherMeasurements.put("windDirectionDegrees", 180);
        otherMeasurements.put("airPressureHpa", new BigDecimal("1013.3"));
        otherMeasurements.put("humidityPercent", new BigDecimal("55.6"));
        otherMeasurements.put("sunDurationSeconds", 124);

        long hotFlightId = createFlightBody(flightBody(resources, otherMeasurements, hotAirfieldId));
        Map<String, Object> validTemperatureInvalidWindFields = new LinkedHashMap<>(otherMeasurements);
        validTemperatureInvalidWindFields.remove("windSpeedKmh");
        long negativeWindFlightId = createFlightBody(
                flightBody(resources, validTemperatureInvalidWindFields, negativeWindAirfieldId));
        long boundaryFlightId = createFlightBody(flightBody(resources, otherMeasurements, boundaryAirfieldId));
        long validFlightId = createFlightBody(flightBody(resources, Map.of(), validAirfieldId));
        String hotBefore = readFlight(hotFlightId);
        String negativeWindBefore = readFlight(negativeWindFlightId);
        STUB.reset();

        String body = mockMvc.perform(authenticated(post("/api/flights/weather-backfill"), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertCounts(response, 4, 4, 2, 2);
        assertTrue(response.path("rateLimited").isBoolean(), "rateLimited must be a boolean");
        assertFalse(response.path("rateLimited").booleanValue());
        assertEquals(response.path("updatedCount").longValue() + response.path("skippedCount").longValue(),
                response.path("attemptedCount").longValue());

        assertSameFlight(hotBefore, readFlight(hotFlightId),
                "out-of-range temperature flight stays unchanged");
        assertTrue(storedDecimal(hotFlightId, "temperature_celsius") == null,
                "out-of-range temperature is not stored");
        assertEquals(0, auditCount(hotFlightId, "Weather suggestion applied"));
        assertSameFlight(negativeWindBefore, readFlight(negativeWindFlightId),
                "negative wind flight stays unchanged without partial fill");
        assertTrue(storedDecimal(negativeWindFlightId, "temperature_celsius") == null,
                "valid temperature is not partially stored");
        assertTrue(storedDecimal(negativeWindFlightId, "wind_speed_kmh") == null,
                "negative wind speed is not stored");
        assertEquals(0, auditCount(negativeWindFlightId, "Weather suggestion applied"));

        JsonNode boundary = MAPPER.readTree(readFlight(boundaryFlightId));
        assertDecimal(boundary, "temperatureCelsius", "100.0");
        assertEquals("100.0", storedDecimal(boundaryFlightId, "temperature_celsius"));
        assertEquals(1, auditCount(boundaryFlightId, "Weather suggestion applied"));
        JsonNode valid = MAPPER.readTree(readFlight(validFlightId));
        assertDecimal(valid, "temperatureCelsius", "12.3");
        assertDecimal(valid, "windSpeedKmh", "7.2");
        assertDecimal(valid, "windGustKmh", "10.8");
        assertEquals(90, valid.path("windDirectionDegrees").intValue());
        assertDecimal(valid, "airPressureHpa", "1000.0");
        assertDecimal(valid, "humidityPercent", "50.0");
        assertEquals(60, valid.path("sunDurationSeconds").intValue());
        assertEquals(1, auditCount(validFlightId, "Weather suggestion applied"));

        List<RecordedRequest> requests = STUB.requests();
        assertEquals(1, stationListRequests(requests).size(), "one station list request");
        List<RecordedRequest> observations = observationRequests(requests);
        assertEquals(4, observations.size(), "one observation request per attempted flight");
        assertEquals(5, requests.size(), "no other provider request");
        assertEquals("hot-station", stationId(observations.get(0).query()));
        assertEquals("negative-wind-station", stationId(observations.get(1).query()));
        assertEquals("boundary-station", stationId(observations.get(2).query()));
        assertEquals("valid-station", stationId(observations.get(3).query()));
        assertNoTawesRequests(requests);
    }

    @Test
    void rateLimitStopsTheRunAndReportsPartialCounts() throws Exception {
        Resources resources = createResources("limit", 15.0);
        long firstId = createFlightAt(resources, 15.0);
        long limitedId = createFlightAt(resources, 15.6);
        long remainingId = createFlightAt(resources, 15.1);
        String limitedBefore = readFlight(limitedId);
        String remainingBefore = readFlight(remainingId);
        STUB.reset();

        String body = mockMvc.perform(authenticated(post("/api/flights/weather-backfill"), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertCounts(response, 3, 2, 1, 1);
        assertTrue(response.path("rateLimited").booleanValue());
        assertSameFlight(limitedBefore, readFlight(limitedId), "rate-limited flight stays unchanged");
        assertSameFlight(remainingBefore, readFlight(remainingId), "remaining flight stays unchanged");
        assertEquals(1, auditCount(firstId, "Weather suggestion applied"));
        assertEquals(0, auditCount(limitedId, "Weather suggestion applied"));
        assertEquals(0, auditCount(remainingId, "Weather suggestion applied"));
        List<RecordedRequest> observations = observationRequests(STUB.requests());
        assertEquals(2, observations.size(), "no provider request starts after the rate limit");
        assertEquals("good-station-a", stationId(observations.get(0).query()));
        assertEquals("rate-limit-station", stationId(observations.get(1).query()));
        assertEquals(1, stationListRequests(STUB.requests()).size());
    }

    @Test
    void applyRechecksCurrentValuesBeforeUpdateAndSkipsFlightsWithNoRemainingMissingField() throws Exception {
        Resources resources = createResources("recheck", 15.8);
        long recheckAirfield = resources.airfieldId();
        long skipAirfield = createAirfield("Skip recheck field", 47.0, 15.9, null, "PUBLIC");
        Map<String, Object> recheckFields = new LinkedHashMap<>();
        recheckFields.put("temperatureCelsius", new BigDecimal("5.5"));
        recheckFields.put("windGustKmh", new BigDecimal("6.6"));
        recheckFields.put("airPressureHpa", new BigDecimal("1000.1"));
        recheckFields.put("humidityPercent", new BigDecimal("50.5"));
        recheckFields.put("sunDurationSeconds", 60);
        long recheckId = createFlightBody(flightBody(resources, recheckFields, recheckAirfield));
        Map<String, Object> skipFields = new LinkedHashMap<>();
        skipFields.put("windSpeedKmh", new BigDecimal("4.4"));
        skipFields.put("windGustKmh", new BigDecimal("5.5"));
        skipFields.put("windDirectionDegrees", 90);
        skipFields.put("airPressureHpa", new BigDecimal("1000.2"));
        skipFields.put("humidityPercent", new BigDecimal("51.5"));
        skipFields.put("sunDurationSeconds", 61);
        long skipId = createFlightBody(flightBody(resources, skipFields, skipAirfield));
        STUB.reset();
        STUB.setObservationHook(stationId -> {
            if (stationId.equals("recheck-station")) {
                jdbcTemplate.update("update flights set wind_speed_kmh = '22.22' where id = ?", recheckId);
            } else if (stationId.equals("skip-recheck-station")) {
                jdbcTemplate.update("update flights set temperature_celsius = '33.33' where id = ?", skipId);
            }
        });

        String body = mockMvc.perform(authenticated(post("/api/flights/weather-backfill"), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertCounts(response, 2, 2, 1, 1);
        assertFalse(response.path("rateLimited").booleanValue());

        assertEquals("22.22", storedDecimal(recheckId, "wind_speed_kmh"));
        assertEquals(90, jdbcTemplate.queryForObject(
                "select wind_direction_degrees from flights where id = ?", Integer.class, recheckId));
        assertEquals(1, auditCount(recheckId, "Weather suggestion applied"));
        assertEquals("33.33", storedDecimal(skipId, "temperature_celsius"));
        assertEquals(0, auditCount(skipId, "Weather suggestion applied"));
    }

    @Test
    void authorizationRejectsNonAdminCallersWithoutWritesAndAllowsAdmin() throws Exception {
        Resources resources = createResources("auth", 15.0);
        long flightId = createFlightAt(resources, 15.0);
        String flightBefore = readFlight(flightId);
        String pilotToken = accountToken("backfill-pilot", "PILOT");
        String viewerToken = accountToken("backfill-viewer", "VIEWER");
        STUB.reset();

        long flightsBefore = tableCount("flights");
        long auditsBefore = tableCount("audit_entries");
        mockMvc.perform(get("/api/flights/weather-backfill/preview")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/flights/weather-backfill")).andExpect(status().isUnauthorized());
        for (String token : List.of(pilotToken, viewerToken)) {
            mockMvc.perform(authenticated(get("/api/flights/weather-backfill/preview"), token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(authenticated(post("/api/flights/weather-backfill"), token))
                    .andExpect(status().isForbidden());
        }
        assertTrue(STUB.requests().isEmpty(), "denied callers send no provider request");
        assertEquals(flightBefore, readFlight(flightId), "denied callers change no flight");
        assertEquals(flightsBefore, tableCount("flights"));
        assertEquals(auditsBefore, tableCount("audit_entries"));

        mockMvc.perform(authenticated(get("/api/flights/weather-backfill/preview"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibleFlightCount").value(1));
        mockMvc.perform(authenticated(post("/api/flights/weather-backfill"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(1))
                .andExpect(jsonPath("$.rateLimited").value(false));
    }

    private void assertCounts(JsonNode response, long candidates, long attempted, long updated, long skipped) {
        assertEquals(candidates, response.path("candidateCount").longValue(), "candidateCount");
        assertEquals(attempted, response.path("attemptedCount").longValue(), "attemptedCount");
        assertEquals(updated, response.path("updatedCount").longValue(), "updatedCount");
        assertEquals(skipped, response.path("skippedCount").longValue(), "skippedCount");
    }

    private Resources createResources(String label, double longitude) throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        long pilotId = createBoundaryResource("/api/pilots", Map.of("name", label + " pilot " + suffix));
        long modelId = createBoundaryResource("/api/models", Map.of("pilotId", pilotId,
                "name", label + " model " + suffix, "status", "READY", "type", "PLANE"));
        long airfieldId = createAirfield(label + " field " + suffix, 47.0, longitude, null, "PUBLIC");
        return new Resources(pilotId, modelId, airfieldId);
    }

    private long createFlightAt(Resources resources, double longitude) throws Exception {
        long airfieldId = createAirfield("Field " + longitude + " " + UUID.randomUUID(), 47.0, longitude,
                null, "PUBLIC");
        return createFlightBody(flightBody(resources, Map.of(), airfieldId));
    }

    private long createFlight(Resources resources, Map<String, Object> fields) throws Exception {
        return createFlightBody(flightBody(resources, fields, resources.airfieldId()));
    }

    private Map<String, Object> flightBody(Resources resources, Map<String, Object> fields) {
        return flightBody(resources, fields, resources.airfieldId());
    }

    private Map<String, Object> flightBody(Resources resources, Map<String, Object> fields, long airfieldId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", resources.pilotId());
        body.put("modelId", resources.modelId());
        body.put("airfieldId", airfieldId);
        body.put("batteryIds", List.of());
        body.put("takeoffAt", nextTakeoff());
        body.put("durationSeconds", 480);
        body.putAll(fields);
        return body;
    }

    private long createFlightBody(Map<String, Object> body) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/flights"), adminToken)
                        .content(json(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("id").longValue();
    }

    private long createBattery(long pilotId) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("name", "Backfill battery " + UUID.randomUUID());
        body.put("cellCount", 3);
        body.put("capacity", 2200);
        String response = mockMvc.perform(authenticated(post("/api/batteries"), adminToken)
                        .content(json(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("id").longValue();
    }

    private long createAirfield(String name, double latitude, double longitude, Long ownerPilotId,
            String visibility) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("latitude", latitude);
        body.put("longitude", longitude);
        if (ownerPilotId != null) {
            body.put("ownerPilotId", ownerPilotId);
        }
        body.put("visibility", visibility);
        String response = mockMvc.perform(authenticated(post("/api/airfields"), adminToken)
                        .content(json(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("id").longValue();
    }

    private long createBoundaryResource(String route, Map<String, Object> body) throws Exception {
        String response = mockMvc.perform(authenticated(post(route), adminToken).content(json(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("id").longValue();
    }

    private String accountToken(String prefix, String role) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", username, "username", username,
                                "email", "synthetic-" + username + "@example.org", "password", PASSWORD))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long userId = MAPPER.readTree(response).path("userId").longValue();
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", userId), adminToken)
                        .content(json(Map.of("role", role))))
                .andExpect(status().isOk());
        return login(username, PASSWORD);
    }

    private String login(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("token").asText();
    }

    private String readFlight(long flightId) throws Exception {
        return mockMvc.perform(authenticated(get("/api/flights/{id}", flightId), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private long auditCount(long flightId, String summary) {
        Long count = jdbcTemplate.queryForObject("select count(*) from audit_entries where entity_type = 'FLIGHT' "
                + "and entity_id = ? and action = 'FLIGHT_CORRECTED' and summary = ?", Long.class, flightId, summary);
        assertNotNull(count);
        return count;
    }

    private String storedDecimal(long flightId, String column) {
        return storedString(flightId, column);
    }

    private String storedString(long flightId, String column) {
        return jdbcTemplate.queryForObject("select " + column + " from flights where id = ?", String.class,
                flightId);
    }

    private long tableCount(String table) {
        Long count = jdbcTemplate.queryForObject("select count(*) from " + table, Long.class);
        assertNotNull(count);
        return count;
    }

    private String nextTakeoff() {
        return Instant.parse("2044-01-01T00:00:00Z")
                .plusSeconds(TAKEOFF_SEQUENCE.incrementAndGet() * 86_400L).toString();
    }

    private String json(Object body) throws Exception {
        return MAPPER.writeValueAsString(body);
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private static void assertSameFlight(String expected, String actual, String message) {
        try {
            assertEquals(MAPPER.readTree(expected), MAPPER.readTree(actual), message);
        } catch (Exception exception) {
            throw new AssertionError(message, exception);
        }
    }

    private static void assertDecimal(JsonNode record, String field, String expected) {
        assertTrue(record.path(field).isNumber(), field + " must be a JSON number");
        assertEquals(0, new BigDecimal(expected).compareTo(record.path(field).decimalValue()), field);
    }

    private static java.util.Set<String> fieldNames(JsonNode object) {
        assertTrue(object.isObject());
        java.util.Set<String> names = new java.util.HashSet<>();
        object.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private static List<Long> longList(JsonNode array) {
        assertTrue(array.isArray());
        List<Long> values = new ArrayList<>();
        array.forEach(node -> values.add(node.longValue()));
        return values;
    }

    private static String station(String id, String name, double latitude, double longitude) {
        return "{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"lat\":" + latitude
                + ",\"lon\":" + longitude + "}";
    }

    private static String stationId(String query) {
        return query == null ? "" : query.replaceAll(".*station_ids=([^&]+).*", "$1");
    }

    private static List<RecordedRequest> stationListRequests(List<RecordedRequest> requests) {
        return requests.stream().filter(request -> request.path().equals(STATION_PATH)).toList();
    }

    private static List<RecordedRequest> observationRequests(List<RecordedRequest> requests) {
        return requests.stream().filter(request -> request.path().equals(OBSERVATION_PATH)).toList();
    }

    private static void assertNoTawesRequests(List<RecordedRequest> requests) {
        for (RecordedRequest request : requests) {
            String target = (request.path() + "?" + request.query()).toLowerCase(java.util.Locale.ROOT);
            assertFalse(target.contains("tawes"), "The provider client must not request a TAWES URL: " + target);
        }
    }

    private static String observationFor(String stationId, String timestamp) {
        if (stationId.equals("nulls-station")) {
            return "{\"timestamps\":[\"" + timestamp + "\"],\"features\":[{\"properties\":"
                    + "{\"parameters\":{\"tl\":{\"data\":[null]},\"ff\":{\"data\":[]},"
                    + "\"p\":{\"data\":[null]},\"rf\":{\"data\":[]},\"so\":{\"data\":[null]}}}]}";
        }
        if (stationId.equals("hot-station")) {
            return observationResponse(timestamp, "100.1", "2.0", "90.0", "3.0", "1000.0", "50.0", "60.0");
        }
        if (stationId.equals("negative-wind-station")) {
            return observationResponse(timestamp, "20.0", "-2.0", "90.0", "3.0", "1000.0", "50.0", "60.0");
        }
        if (stationId.equals("boundary-station")) {
            return observationResponse(timestamp, "100.0", "2.0", "90.0", "3.0", "1000.0", "50.0", "60.0");
        }
        if (stationId.equals("valid-station")) {
            return observationResponse(timestamp, "12.3", "2.0", "90.0", "3.0", "1000.0", "50.0", "60.0");
        }
        if (stationId.equals("good-station-b") || stationId.equals("recheck-station")
                || stationId.equals("skip-recheck-station")) {
            return observationResponse(timestamp, "20.04", "2.0", "90.0", "3.0", "1000.0", "50.0", "60.0");
        }
        return observationResponse(timestamp, "12.25", "1.125", "359.6", "2.5", "1013.25", "55.55", "123.5");
    }

    private static String observationResponse(String timestamp, String temperature, String windSpeed,
            String windDirection, String windGust, String pressure, String humidity, String sunDuration) {
        return "{\"timestamps\":[\"" + timestamp + "\"],\"features\":[{\"properties\":{\"parameters\":{"
                + "\"tl\":{\"data\":[" + temperature + "]},\"ff\":{\"data\":[" + windSpeed + "]},"
                + "\"dd\":{\"data\":[" + windDirection + "]},\"ffx\":{\"data\":[" + windGust + "]},"
                + "\"p\":{\"data\":[" + pressure + "]},\"rf\":{\"data\":[" + humidity + "]},"
                + "\"so\":{\"data\":[" + sunDuration + "]},\"tl_flag\":{\"data\":[1]},"
                + "\"p_flag\":{\"data\":[0]}}}}]}";
    }

    private static String queryParameter(String query, String name) {
        if (query == null) {
            return "";
        }
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts.length == 2 && parts[0].equals(name)) {
                return parts[1];
            }
        }
        return "";
    }

    private record Resources(long pilotId, long modelId, long airfieldId) {
    }

    private record RecordedRequest(String method, String path, String query) {
    }

    private record StubResponse(int status, String body, long delayMillis) {
        static StubResponse json(int status, String body) {
            return new StubResponse(status, body, 0);
        }
    }

    private static final class StubServer {
        private final HttpServer server;
        private final ExecutorService executor = Executors.newCachedThreadPool();
        private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        private volatile Consumer<String> observationHook = stationId -> { };

        private StubServer() {
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            } catch (IOException exception) {
                throw new IllegalStateException(exception);
            }
            server.createContext("/", this::handle);
            server.setExecutor(executor);
            server.start();
        }

        String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        }

        List<RecordedRequest> requests() {
            return List.copyOf(requests);
        }

        void reset() {
            requests.clear();
            observationHook = stationId -> { };
        }

        void setObservationHook(Consumer<String> hook) {
            observationHook = hook;
        }

        private void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getRawQuery();
            requests.add(new RecordedRequest(exchange.getRequestMethod(), path, query));
            StubResponse response = respond(path, query);
            if (response.delayMillis() > 0) {
                try {
                    Thread.sleep(response.delayMillis());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    exchange.close();
                    return;
                }
            }
            byte[] body = response.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(response.status(), body.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        }

        private StubResponse respond(String path, String query) {
            if (path.equals(STATION_PATH)) {
                return StubResponse.json(200, STATION_LIST);
            }
            if (!path.equals(OBSERVATION_PATH)) {
                return StubResponse.json(404, "{}");
            }
            String stationId = stationId(query);
            observationHook.accept(stationId);
            if (stationId.equals("error-station")) {
                return StubResponse.json(500, "{\"error\":\"provider unavailable\"}");
            }
            if (stationId.equals("malformed-station")) {
                return StubResponse.json(200, "not-json");
            }
            if (stationId.equals("timeout-station")) {
                return new StubResponse(200, "{}", 1500);
            }
            if (stationId.equals("rate-limit-station")) {
                return StubResponse.json(429, "{\"error\":\"rate limited\"}");
            }
            String start = queryParameter(query, "start");
            return StubResponse.json(200, observationFor(stationId, start + ":00+00:00"));
        }

        void stop() {
            server.stop(0);
            executor.shutdownNow();
        }
    }
}
