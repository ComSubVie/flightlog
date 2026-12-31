package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-flight-context;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class FlightContextApiTest {
    private static final ObjectMapper MAPPER = exactMapper();

    private static ObjectMapper exactMapper() {
        ObjectMapper mapper = JsonMapper.builder()
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .build();
        mapper.setNodeFactory(JsonNodeFactory.withExactBigDecimals(true));
        return mapper;
    }
    private static final String PASSWORD = "PilotPassword123!";
    private static final AtomicLong TAKEOFF_SEQUENCE = new AtomicLong();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void createsReadsCorrectsAndClearsEveryContextFieldWithExplicitNulls() throws Exception {
        String admin = loginAdmin();
        Resources resources = createResources(admin, "context-always");
        Map<String, Object> populated = validBody(resources);
        populated.put("purpose", "TRAINING");
        populated.put("weather", "  Light wind and sun  ");
        populated.put("temperatureCelsius", new BigDecimal("12.50"));
        populated.put("windSpeedKmh", new BigDecimal("15.25"));
        populated.put("windGustKmh", new BigDecimal("22.75"));
        populated.put("windDirectionDegrees", 180);
        populated.put("airPressureHpa", new BigDecimal("1013.20"));
        populated.put("humidityPercent", new BigDecimal("55.50"));
        populated.put("sunDurationSeconds", 124);
        populated.put("weatherCategory", "SUNNY");
        populated.put("energyUsedWh", new BigDecimal("123.4500"));
        populated.put("fuelUsedMl", new BigDecimal("12.50"));
        populated.put("motorRunTimeSeconds", 45);
        populated.put("durationSeconds", 480);

        MvcResult created = mockMvc.perform(authenticated(post("/api/flights"), admin)
                        .content(json(populated)))
                .andExpect(status().isCreated())
                .andReturn();
        long flightId = id(created.getResponse().getContentAsString());
        ExpectedContext values = new ExpectedContext("TRAINING", "Light wind and sun", "12.50", "15.25", "22.75",
                180, "1013.20", "55.50", 124, "SUNNY", "123.4500", "12.50", 45);
        assertEquals("SUNNY", storedText(flightId, "weather_category"));
        assertEquals("12.50", storedDecimal(flightId, "temperature_celsius"));
        assertEquals("1013.20", storedDecimal(flightId, "air_pressure_hpa"));
        assertEquals("55.50", storedDecimal(flightId, "humidity_percent"));
        assertEquals(124, storedInteger(flightId, "sun_duration_seconds"));
        assertEquals("123.4500", storedDecimal(flightId, "energy_used_wh"));
        assertContextTree(tree(created.getResponse().getContentAsString()), values);
        assertContextTree(tree(readFlight(admin, flightId)), values);
        assertContextTree(findListedFlight(admin, flightId), values);
        assertAuditActions(admin, flightId, List.of("FLIGHT_RECORDED"));

        Map<String, Object> corrected = validBody(resources);
        corrected.put("takeoffAt", populated.get("takeoffAt"));
        corrected.put("purpose", "COMPETITION");
        corrected.put("weather", "  Rain  ");
        corrected.put("temperatureCelsius", new BigDecimal("-100"));
        corrected.put("windSpeedKmh", new BigDecimal("0"));
        corrected.put("windGustKmh", new BigDecimal("0"));
        corrected.put("windDirectionDegrees", 359);
        corrected.put("airPressureHpa", new BigDecimal("0"));
        corrected.put("humidityPercent", new BigDecimal("100"));
        corrected.put("sunDurationSeconds", 600);
        corrected.put("weatherCategory", "VERY_CLOUDY");
        corrected.put("energyUsedWh", new BigDecimal("0.0000001"));
        corrected.put("fuelUsedMl", new BigDecimal("1.25"));
        corrected.put("motorRunTimeSeconds", 480);
        corrected.put("durationSeconds", 480);
        MvcResult correctedResult = mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), admin)
                        .content(json(corrected)))
                .andExpect(status().isOk())
                .andReturn();
        ExpectedContext correctedValues = new ExpectedContext("COMPETITION", "Rain", "-100", "0", "0", 359,
                "0", "100", 600, "VERY_CLOUDY", "0.0000001", "1.25", 480);
        assertEquals("VERY_CLOUDY", storedText(flightId, "weather_category"));
        assertContextTree(tree(correctedResult.getResponse().getContentAsString()), correctedValues);
        assertContextTree(tree(readFlight(admin, flightId)), correctedValues);
        assertAuditActions(admin, flightId, List.of("FLIGHT_RECORDED", "FLIGHT_CORRECTED"));

        Map<String, Object> omitted = validBody(resources);
        omitted.put("takeoffAt", populated.get("takeoffAt"));
        omitted.put("durationSeconds", 480);
        MvcResult omittedResult = mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), admin)
                        .content(json(omitted)))
                .andExpect(status().isOk())
                .andReturn();
        assertContextTree(tree(omittedResult.getResponse().getContentAsString()), ExpectedContext.empty());
        assertContextTree(tree(readFlight(admin, flightId)), ExpectedContext.empty());
        assertAuditActions(admin, flightId,
                List.of("FLIGHT_RECORDED", "FLIGHT_CORRECTED", "FLIGHT_CORRECTED"));

        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), admin)
                        .content(json(populated)))
                .andExpect(status().isOk());
        assertContextTree(tree(readFlight(admin, flightId)), values);
        Map<String, Object> nullBody = new LinkedHashMap<>(validBody(resources));
        nullBody.put("takeoffAt", populated.get("takeoffAt"));
        nullBody.put("durationSeconds", 480);
        for (String field : contextFields()) {
            nullBody.put(field, null);
        }
        MvcResult nullResult = mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), admin)
                        .content(json(nullBody)))
                .andExpect(status().isOk())
                .andReturn();
        assertContextTree(tree(nullResult.getResponse().getContentAsString()), ExpectedContext.empty());
        assertContextTree(tree(readFlight(admin, flightId)), ExpectedContext.empty());
        assertAuditActions(admin, flightId, List.of("FLIGHT_RECORDED", "FLIGHT_CORRECTED", "FLIGHT_CORRECTED",
                "FLIGHT_CORRECTED", "FLIGHT_CORRECTED"));
    }

    @Test
    void rejectsInvalidContextValuesWithFieldErrorsAndNoSideEffects() throws Exception {
        String admin = loginAdmin();
        Resources resources = createResources(admin, "context-invalid");
        Map<String, Object> baselineBody = validBody(resources);
        baselineBody.put("purpose", "OTHER");
        baselineBody.put("weather", "Baseline weather");
        baselineBody.put("temperatureCelsius", new BigDecimal("10.5"));
        baselineBody.put("windSpeedKmh", new BigDecimal("5.5"));
        baselineBody.put("windGustKmh", new BigDecimal("8.5"));
        baselineBody.put("windDirectionDegrees", 90);
        baselineBody.put("airPressureHpa", new BigDecimal("1000.5"));
        baselineBody.put("humidityPercent", new BigDecimal("50.5"));
        baselineBody.put("sunDurationSeconds", 90);
        baselineBody.put("weatherCategory", "CLOUDY");
        baselineBody.put("energyUsedWh", new BigDecimal("100.25"));
        baselineBody.put("fuelUsedMl", new BigDecimal("20.5"));
        baselineBody.put("motorRunTimeSeconds", 60);
        baselineBody.put("durationSeconds", 60);
        long flightId = id(mockMvc.perform(authenticated(post("/api/flights"), admin)
                        .content(json(baselineBody)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String baselineFlight = readFlight(admin, flightId);
        List<String> baselineAudit = readAuditActions(admin, flightId);
        long flightCountBefore = tableCount("flights");
        long auditCountBefore = tableCount("audit_entries");

        Map<String, List<Object>> invalidValues = new LinkedHashMap<>();
        invalidValues.put("temperatureCelsius", List.of(new BigDecimal("-100.01"), new BigDecimal("100.01"),
                "12.5", true));
        invalidValues.put("windSpeedKmh", List.of(new BigDecimal("-0.01"), "5.5"));
        invalidValues.put("windGustKmh", List.of(new BigDecimal("-0.01"), "8.5"));
        invalidValues.put("windDirectionDegrees", List.of(-1, 360, 1.5, "180", true));
        invalidValues.put("airPressureHpa", List.of(new BigDecimal("-0.01"), new BigDecimal("1500.01"),
                "1000.5", true));
        invalidValues.put("humidityPercent", List.of(new BigDecimal("-0.01"), new BigDecimal("100.01"),
                "50.5", true));
        invalidValues.put("sunDurationSeconds", List.of(-1, 601, 1.5, "90", true));
        invalidValues.put("energyUsedWh", List.of(BigDecimal.ZERO, new BigDecimal("-1.5"), "100.25"));
        invalidValues.put("fuelUsedMl", List.of(BigDecimal.ZERO, new BigDecimal("-0.01"), "20.5"));
        invalidValues.put("motorRunTimeSeconds", List.of(0, -1, 1.5, "60", true, 2147483648L));
        invalidValues.put("purpose", List.of("FLIGHT", "training", 5, true));
        invalidValues.put("weatherCategory", List.of("RAIN", "sunny", "5", 5, true));
        invalidValues.put("weather", List.of("x".repeat(201), 123));

        for (Map.Entry<String, List<Object>> entry : invalidValues.entrySet()) {
            String field = entry.getKey();
            for (Object invalid : entry.getValue()) {
                Map<String, Object> createBody = new LinkedHashMap<>(baselineBody);
                createBody.put("takeoffAt", nextTakeoff());
                createBody.put("durationSeconds", 60);
                createBody.put(field, invalid);
                assertRejectedCreate(admin, createBody, field);

                Map<String, Object> correctionBody = new LinkedHashMap<>(baselineBody);
                correctionBody.put("durationSeconds", 60);
                correctionBody.put(field, invalid);
                assertRejectedCorrection(admin, flightId, correctionBody, field);
            }
        }
        Map<String, Object> motorTooLong = new LinkedHashMap<>(baselineBody);
        motorTooLong.put("durationSeconds", 60);
        motorTooLong.put("motorRunTimeSeconds", 61);
        assertRejectedCreate(admin, motorTooLong, "motorRunTimeSeconds");
        Map<String, Object> motorTooLongCorrection = new LinkedHashMap<>(baselineBody);
        motorTooLongCorrection.put("durationSeconds", 60);
        motorTooLongCorrection.put("motorRunTimeSeconds", 61);
        assertRejectedCorrection(admin, flightId, motorTooLongCorrection, "motorRunTimeSeconds");

        assertEquals(flightCountBefore, tableCount("flights"));
        assertEquals(auditCountBefore, tableCount("audit_entries"));
        assertEquals(baselineFlight, readFlight(admin, flightId));
        assertEquals(baselineAudit, readAuditActions(admin, flightId));
    }

    @Test
    void rejectsOutOfRangeWeatherMeasurementValuesWithExactFieldMessages() throws Exception {
        String admin = loginAdmin();
        Resources resources = createResources(admin, "context-messages");
        Map<String, Object> baselineBody = validBody(resources);
        baselineBody.put("weather", "Control weather");
        baselineBody.put("airPressureHpa", new BigDecimal("1013.25"));
        baselineBody.put("humidityPercent", new BigDecimal("55.5"));
        baselineBody.put("sunDurationSeconds", 120);
        baselineBody.put("weatherCategory", "FOG");
        baselineBody.put("durationSeconds", 480);
        String created = mockMvc.perform(authenticated(post("/api/flights"), admin)
                        .content(json(baselineBody)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long flightId = id(created);
        String controlFlight = readFlight(admin, flightId);
        List<String> controlAudit = readAuditActions(admin, flightId);
        long flightCountBefore = tableCount("flights");
        long auditCountBefore = tableCount("audit_entries");

        Map<String, Object> invalidFieldValues = new LinkedHashMap<>();
        invalidFieldValues.put("airPressureHpa", new BigDecimal("1500.01"));
        invalidFieldValues.put("humidityPercent", new BigDecimal("100.01"));
        invalidFieldValues.put("sunDurationSeconds", 601);
        invalidFieldValues.put("weatherCategory", "RAIN");
        Map<String, String> expectedMessages = Map.of(
                "airPressureHpa", "Air pressure must be from 0 through 1500 hPa",
                "humidityPercent", "Humidity must be from 0 through 100 percent",
                "sunDurationSeconds", "Sun duration must be from 0 through 600 seconds",
                "weatherCategory", "Weather category must be SUNNY, CLOUDY, VERY_CLOUDY, or FOG");
        for (Map.Entry<String, Object> entry : invalidFieldValues.entrySet()) {
            String field = entry.getKey();
            Map<String, Object> createBody = new LinkedHashMap<>(baselineBody);
            createBody.put("takeoffAt", nextTakeoff());
            createBody.put(field, entry.getValue());
            assertExactFieldError(admin, post("/api/flights"), createBody, field, expectedMessages.get(field));
            Map<String, Object> correctionBody = new LinkedHashMap<>(baselineBody);
            correctionBody.put(field, entry.getValue());
            assertExactFieldError(admin, put("/api/flights/{id}", flightId), correctionBody, field,
                    expectedMessages.get(field));
        }
        assertEquals(flightCountBefore, tableCount("flights"));
        assertEquals(auditCountBefore, tableCount("audit_entries"));
        assertEquals(controlFlight, readFlight(admin, flightId));
        assertEquals(controlAudit, readAuditActions(admin, flightId));
    }

    private void assertExactFieldError(String token, MockHttpServletRequestBuilder request,
            Map<String, Object> body, String field, String message) throws Exception {
        MvcResult result = mockMvc.perform(authenticated(request, token).content(json(body)))
                .andExpect(status().isBadRequest()).andReturn();
        JsonNode error = tree(result.getResponse().getContentAsString());
        assertEquals(message, error.path("fieldErrors").path(field).asText(), field + " message");
    }

    @Test
    void createsReadsAndCorrectsEachWeatherCategory() throws Exception {
        String admin = loginAdmin();
        Resources resources = createResources(admin, "context-categories");
        List<String> categories = List.of("SUNNY", "CLOUDY", "VERY_CLOUDY", "FOG");
        for (int index = 0; index < categories.size(); index++) {
            String category = categories.get(index);
            String nextCategory = categories.get((index + 1) % categories.size());
            Map<String, Object> body = validBody(resources);
            body.put("weatherCategory", category);
            MvcResult created = mockMvc.perform(authenticated(post("/api/flights"), admin)
                            .content(json(body)))
                    .andExpect(status().isCreated()).andReturn();
            long flightId = id(created.getResponse().getContentAsString());
            assertEquals(category, storedText(flightId, "weather_category"));
            assertEquals(category, tree(readFlight(admin, flightId)).path("weatherCategory").asText());
            assertTrue(tree(created.getResponse().getContentAsString()).path("weatherCategory").isTextual(),
                    "created response weatherCategory must be a string");

            Map<String, Object> correction = validBody(resources);
            correction.put("takeoffAt", body.get("takeoffAt"));
            correction.put("weatherCategory", nextCategory);
            MvcResult corrected = mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), admin)
                            .content(json(correction)))
                    .andExpect(status().isOk()).andReturn();
            assertEquals(nextCategory, storedText(flightId, "weather_category"));
            assertEquals(nextCategory, tree(readFlight(admin, flightId)).path("weatherCategory").asText());
            assertTrue(tree(corrected.getResponse().getContentAsString()).path("weatherCategory").isTextual(),
                    "corrected response weatherCategory must be a string");
        }
    }

    @Test
    void enforcesManagerBoundariesAndAuditsEachSuccessfulMutation() throws Exception {
        String admin = loginAdmin();
        Account manager = registerAccount("context-manager");
        Account unmanaged = registerAccount("context-unmanaged");
        Account viewerRegistration = registerAccount("context-viewer");
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", viewerRegistration.userId()), admin)
                        .content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isOk());
        Account viewer = loginAccount(viewerRegistration.username());
        long pilotId = createBoundaryResource("/api/pilots", admin, Map.of("name", "Context Managed Pilot"));
        long modelId = createBoundaryResource("/api/models", admin,
                Map.of("pilotId", pilotId, "name", "Context Managed Model", "status", "READY", "type", "PLANE"));
        long airfieldId = createBoundaryResource("/api/airfields", admin,
                Map.of("name", "Context Managed Field", "latitude", 0, "longitude", 0));
        mockMvc.perform(authenticated(post("/api/pilots/{id}/managers", pilotId), admin)
                        .content("{\"userId\":" + manager.userId() + "}"))
                .andExpect(status().isOk());
        Resources resources = new Resources(pilotId, modelId, airfieldId);

        Map<String, Object> managerBody = validBody(resources);
        managerBody.put("purpose", "TEST");
        managerBody.put("weather", "Manager weather");
        managerBody.put("temperatureCelsius", new BigDecimal("20.5"));
        managerBody.put("windSpeedKmh", new BigDecimal("10"));
        managerBody.put("windGustKmh", new BigDecimal("12"));
        managerBody.put("windDirectionDegrees", 45);
        managerBody.put("airPressureHpa", new BigDecimal("1013.2"));
        managerBody.put("humidityPercent", new BigDecimal("60.5"));
        managerBody.put("sunDurationSeconds", 60);
        managerBody.put("weatherCategory", "CLOUDY");
        managerBody.put("energyUsedWh", new BigDecimal("50.5"));
        managerBody.put("fuelUsedMl", new BigDecimal("5.5"));
        managerBody.put("motorRunTimeSeconds", 30);
        managerBody.put("durationSeconds", 480);
        long flightId = id(mockMvc.perform(authenticated(post("/api/flights"), manager.token())
                        .content(json(managerBody)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        assertAuditActionsAndActors(admin, flightId, List.of(new AuditExpectation("FLIGHT_RECORDED",
                manager.username())));

        Map<String, Object> adminBody = validBody(resources);
        adminBody.put("takeoffAt", nextTakeoff());
        adminBody.put("purpose", "OTHER");
        long adminFlightId = id(mockMvc.perform(authenticated(post("/api/flights"), admin)
                        .content(json(adminBody)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        assertAuditActionsAndActors(admin, adminFlightId, List.of(new AuditExpectation("FLIGHT_RECORDED",
                "test-admin")));

        Map<String, Object> managerCorrection = new LinkedHashMap<>(managerBody);
        managerCorrection.put("event", "Manager correction");
        managerCorrection.put("purpose", "COMPETITION");
        managerCorrection.put("weatherCategory", "FOG");
        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), manager.token())
                        .content(json(managerCorrection)))
                .andExpect(status().isOk());
        Map<String, Object> adminCorrection = new LinkedHashMap<>(managerCorrection);
        adminCorrection.put("event", "Admin correction");
        adminCorrection.put("purpose", "OTHER");
        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), admin)
                        .content(json(adminCorrection)))
                .andExpect(status().isOk());
        assertAuditActionsAndActors(admin, flightId, List.of(
                new AuditExpectation("FLIGHT_RECORDED", manager.username()),
                new AuditExpectation("FLIGHT_CORRECTED", manager.username()),
                new AuditExpectation("FLIGHT_CORRECTED", "test-admin")));

        String flightBeforeDenied = readFlight(admin, flightId);
        List<String> auditBeforeDenied = readAuditActions(admin, flightId);
        long flightCountBefore = tableCount("flights");
        long auditCountBefore = tableCount("audit_entries");
        Map<String, Object> unmanagedCreate = validBody(resources);
        unmanagedCreate.put("takeoffAt", nextTakeoff());
        mockMvc.perform(authenticated(post("/api/flights"), unmanaged.token())
                        .content(json(unmanagedCreate)))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticated(post("/api/flights"), viewer.token())
                        .content(json(unmanagedCreate)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/flights").contentType(MediaType.APPLICATION_JSON)
                        .content(json(unmanagedCreate)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), unmanaged.token())
                        .content(json(managerBody)))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), viewer.token())
                        .content(json(managerBody)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/flights/{id}", flightId).contentType(MediaType.APPLICATION_JSON)
                        .content(json(managerBody)))
                .andExpect(status().isUnauthorized());
        assertEquals(flightCountBefore, tableCount("flights"));
        assertEquals(auditCountBefore, tableCount("audit_entries"));
        assertEquals(flightBeforeDenied, readFlight(admin, flightId));
        assertEquals(auditBeforeDenied, readAuditActions(admin, flightId));
    }

    private void assertRejectedCreate(String token, Map<String, Object> body, String field) throws Exception {
        long flightsBefore = tableCount("flights");
        long auditsBefore = tableCount("audit_entries");
        MvcResult result = mockMvc.perform(authenticated(post("/api/flights"), token).content(json(body)))
                .andExpect(status().isBadRequest()).andReturn();
        assertBadRequest(result.getResponse().getContentAsString(), field);
        assertEquals(flightsBefore, tableCount("flights"));
        assertEquals(auditsBefore, tableCount("audit_entries"));
    }

    private void assertRejectedCorrection(String token, long flightId, Map<String, Object> body, String field)
            throws Exception {
        String before = readFlight(token, flightId);
        List<String> auditBefore = readAuditActions(token, flightId);
        long auditsBefore = tableCount("audit_entries");
        MvcResult result = mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), token)
                        .content(json(body)))
                .andExpect(status().isBadRequest()).andReturn();
        assertBadRequest(result.getResponse().getContentAsString(), field);
        assertEquals(before, readFlight(token, flightId));
        assertEquals(auditBefore, readAuditActions(token, flightId));
        assertEquals(auditsBefore, tableCount("audit_entries"));
    }

    private void assertBadRequest(String response, String field) throws Exception {
        JsonNode error = tree(response);
        assertTrue(error.path("timestamp").isTextual());
        assertNotNull(Instant.parse(error.path("timestamp").asText()));
        assertEquals(400, error.path("status").intValue(), response);
        assertTrue(error.path("error").isTextual());
        assertTrue(error.path("message").isTextual() && !error.path("message").asText().isBlank());
        assertTrue(error.path("fieldErrors").isObject(), response);
        assertTrue(error.path("fieldErrors").has(field), "fieldErrors must contain " + field + ": " + response);
        assertTrue(error.path("fieldErrors").get(field).isTextual()
                && !error.path("fieldErrors").get(field).asText().isBlank(), response);
    }

    private Resources createResources(String admin, String label) throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        long pilotId = createBoundaryResource("/api/pilots", admin,
                Map.of("name", label + " pilot " + suffix));
        long modelId = createBoundaryResource("/api/models", admin,
                Map.of("pilotId", pilotId, "name", label + " model " + suffix, "status", "READY", "type", "PLANE"));
        long airfieldId = createBoundaryResource("/api/airfields", admin,
                Map.of("name", label + " field " + suffix, "latitude", 0, "longitude", 0));
        return new Resources(pilotId, modelId, airfieldId);
    }

    private Map<String, Object> validBody(Resources resources) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", resources.pilotId());
        body.put("modelId", resources.modelId());
        body.put("airfieldId", resources.airfieldId());
        body.put("batteryIds", List.of());
        body.put("takeoffAt", nextTakeoff());
        body.put("durationSeconds", 480);
        return body;
    }

    private String nextTakeoff() {
        return Instant.parse("2043-01-01T00:00:00Z").plusSeconds(TAKEOFF_SEQUENCE.incrementAndGet() * 1000L)
                .toString();
    }

    private JsonNode findListedFlight(String token, long flightId) throws Exception {
        String response = mockMvc.perform(authenticated(get("/api/flights?size=100"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode content = tree(response).path("content");
        for (JsonNode flight : content) {
            if (flight.path("id").longValue() == flightId) {
                return flight;
            }
        }
        throw new AssertionError("Flight was missing from the list response: " + flightId);
    }

    private String readFlight(String token, long flightId) throws Exception {
        return mockMvc.perform(authenticated(get("/api/flights/{id}", flightId), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private List<String> readAuditActions(String token, long flightId) throws Exception {
        String response = mockMvc.perform(authenticated(
                        get("/api/flights/{id}/audit", flightId).param("size", "100"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> actions = new ArrayList<>();
        for (JsonNode entry : tree(response).path("content")) {
            actions.add(entry.path("action").asText());
        }
        return actions;
    }

    private void assertAuditActions(String token, long flightId, List<String> expected) throws Exception {
        assertEquals(expected, readAuditActions(token, flightId));
    }

    private void assertAuditActionsAndActors(String token, long flightId, List<AuditExpectation> expected)
            throws Exception {
        String response = mockMvc.perform(authenticated(
                        get("/api/flights/{id}/audit", flightId).param("size", "100"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode content = tree(response).path("content");
        assertEquals(expected.size(), content.size(), response);
        for (int index = 0; index < expected.size(); index++) {
            assertEquals(expected.get(index).action(), content.get(index).path("action").asText());
            assertEquals(expected.get(index).actor(), content.get(index).path("actorUsername").asText());
        }
    }

    private void assertContextTree(JsonNode record, ExpectedContext expected) {
        assertTrue(record.has("purpose"));
        assertTrue(record.has("weather"));
        assertTrue(record.has("temperatureCelsius"));
        assertTrue(record.has("windSpeedKmh"));
        assertTrue(record.has("windGustKmh"));
        assertTrue(record.has("windDirectionDegrees"));
        assertTrue(record.has("airPressureHpa"));
        assertTrue(record.has("humidityPercent"));
        assertTrue(record.has("sunDurationSeconds"));
        assertTrue(record.has("weatherCategory"));
        assertTrue(record.has("energyUsedWh"));
        assertTrue(record.has("fuelUsedMl"));
        assertTrue(record.has("motorRunTimeSeconds"));
        assertText(record, "purpose", expected.purpose());
        assertText(record, "weather", expected.weather());
        assertDecimal(record, "temperatureCelsius", expected.temperatureCelsius());
        assertDecimal(record, "windSpeedKmh", expected.windSpeedKmh());
        assertDecimal(record, "windGustKmh", expected.windGustKmh());
        assertInteger(record, "windDirectionDegrees", expected.windDirectionDegrees());
        assertDecimal(record, "airPressureHpa", expected.airPressureHpa());
        assertDecimal(record, "humidityPercent", expected.humidityPercent());
        assertInteger(record, "sunDurationSeconds", expected.sunDurationSeconds());
        assertText(record, "weatherCategory", expected.weatherCategory());
        assertDecimal(record, "energyUsedWh", expected.energyUsedWh());
        assertDecimal(record, "fuelUsedMl", expected.fuelUsedMl());
        assertInteger(record, "motorRunTimeSeconds", expected.motorRunTimeSeconds());
    }

    private void assertText(JsonNode record, String field, String expected) {
        if (expected == null) {
            assertTrue(record.path(field).isNull(), field + " must be explicit null");
        } else {
            assertTrue(record.path(field).isTextual(), field + " must be a string");
            assertEquals(expected, record.path(field).asText(), field);
        }
    }

    private void assertDecimal(JsonNode record, String field, String expected) {
        if (expected == null) {
            assertTrue(record.path(field).isNull(), field + " must be explicit null");
        } else {
            assertTrue(record.path(field).isNumber(), field + " must be a number");
            assertEquals(expected, record.path(field).decimalValue().toPlainString(), field);
        }
    }

    private void assertInteger(JsonNode record, String field, Integer expected) {
        if (expected == null) {
            assertTrue(record.path(field).isNull(), field + " must be explicit null");
        } else {
            assertTrue(record.path(field).isIntegralNumber(), field + " must be an integer");
            assertEquals(expected.intValue(), record.path(field).intValue(), field);
        }
    }

    private String storedDecimal(long flightId, String column) {
        return jdbcTemplate.queryForObject("select " + column + " from flights where id = ?", String.class,
                flightId);
    }

    private String storedText(long flightId, String column) {
        return jdbcTemplate.queryForObject("select " + column + " from flights where id = ?", String.class,
                flightId);
    }

    private Integer storedInteger(long flightId, String column) {
        return jdbcTemplate.queryForObject("select " + column + " from flights where id = ?", Integer.class,
                flightId);
    }

    private long tableCount(String table) {
        Long count = jdbcTemplate.queryForObject("select count(*) from " + table, Long.class);
        assertNotNull(count);
        return count;
    }

    private List<String> contextFields() {
        return List.of("purpose", "weather", "temperatureCelsius", "windSpeedKmh", "windGustKmh",
                "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds",
                "weatherCategory", "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds");
    }

    private Account registerAccount(String prefix) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "");
        String body = MAPPER.writeValueAsString(Map.of("name", username, "username", username, "email",
                "synthetic-" + username + "@example.org", "password", PASSWORD));
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long userId = ((Number) JsonPath.read(response, "$.userId")).longValue();
        return new Account(username, JsonPath.read(response, "$.token"), userId);
    }

    private Account loginAccount(String username) throws Exception {
        String body = MAPPER.writeValueAsString(Map.of("username", username, "password", PASSWORD));
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new Account(username, JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue());
    }

    private String loginAdmin() throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test-admin\",\"password\":\"StrongTestPassword123!\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private long createBoundaryResource(String route, String token, Map<String, Object> body) throws Exception {
        String response = mockMvc.perform(authenticated(post(route), token).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private String json(Map<String, Object> body) throws Exception {
        return MAPPER.writeValueAsString(body);
    }

    private JsonNode tree(String json) throws Exception {
        return MAPPER.readTree(json);
    }

    private long id(String json) throws Exception {
        return tree(json).path("id").longValue();
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private record Resources(long pilotId, long modelId, long airfieldId) {
    }

    private record Account(String username, String token, long userId) {
    }

    private record AuditExpectation(String action, String actor) {
    }

    private record ExpectedContext(String purpose, String weather, String temperatureCelsius,
            String windSpeedKmh, String windGustKmh, Integer windDirectionDegrees, String airPressureHpa,
            String humidityPercent, Integer sunDurationSeconds, String weatherCategory, String energyUsedWh,
            String fuelUsedMl, Integer motorRunTimeSeconds) {
        static ExpectedContext empty() {
            return new ExpectedContext(null, null, null, null, null, null, null, null, null, null, null, null,
                    null);
        }
    }
}
