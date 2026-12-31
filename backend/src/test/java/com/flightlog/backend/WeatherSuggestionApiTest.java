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
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-weather-suggestion;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WeatherSuggestionApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "PilotPassword123!";
    private static final String ADMIN_PASSWORD = "StrongTestPassword123!";
    private static final String PATH = "/api/weather/suggestion";
    private static final String TAKEOFF_AT = "2026-01-02T10:15:00Z";
    private static final String OPERATION_DESCRIPTION = "Returns a weather, wind, air pressure, humidity, sun "
            + "duration, and weather category suggestion for a read-only airfield. The backend selects the "
            + "nearest active GeoSphere Austria klima-v2-10min station within 50 km of the airfield coordinates "
            + "and reads the closest 10-minute observation at the takeoff time, and selects the nearest active "
            + "GeoSphere Austria SYNOP station within 50 km of the airfield coordinates and reads the closest "
            + "hourly observation at the takeoff time to derive a weather category. `ADMIN`, `PILOT`, and "
            + "`VIEWER` callers may read it when they can read the airfield. Provider failures, missing "
            + "stations, missing usable parameters, or malformed provider responses leave the affected values "
            + "null; when no numeric value or category is available, `available` is false and every other "
            + "property null. The user may overwrite every suggested value before saving.";
    private static final String AIRFIELD_ID_DESCRIPTION = "Readable airfield identifier as a positive 64-bit "
            + "integer. Missing, non-numeric, or non-positive text returns 400; an unknown airfield or an airfield "
            + "the caller cannot read returns 404.";
    private static final String TAKEOFF_AT_DESCRIPTION = "Takeoff instant as an ISO-8601 date-time with offset. "
            + "Missing or invalid text returns 400. The observation uses the 10-minute UTC boundary at or before "
            + "this instant.";
    private static final String WEATHER_CATEGORY_DESCRIPTION = "Derived weather category from the nearest active "
            + "SYNOP station: FOG when ww is 40 through 49, or when ww is missing and decoded VV visibility is "
            + "below 1000 metres; otherwise SUNNY for 0 through 2 cloud eighths, CLOUDY for 3 through 6, and "
            + "VERY_CLOUDY for 7 through 8; null when no category is available.";
    private static final String WEATHER_CATEGORY_STATION_DESCRIPTION = "Name of the selected active SYNOP station "
            + "that supplied weatherCategory, or null when weatherCategory is null.";
    private static final String WEATHER_CATEGORY_OBSERVED_AT_DESCRIPTION = "SYNOP observation timestamp that "
            + "supplied weatherCategory, or null when weatherCategory is null.";
    private static final Set<String> RESPONSE_PROPERTIES = Set.of("available", "stationName", "observedAt",
            "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "airPressureHpa",
            "humidityPercent", "sunDurationSeconds", "weatherCategory", "weatherCategoryStationName",
            "weatherCategoryObservedAt");
    private static final List<String> NULLABLE_PROPERTIES = List.of("stationName", "observedAt",
            "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "airPressureHpa",
            "humidityPercent", "sunDurationSeconds", "weatherCategory", "weatherCategoryStationName",
            "weatherCategoryObservedAt");
    private static final Map<String, String> PROPERTY_DESCRIPTIONS = Map.ofEntries(
            Map.entry("available", "True when at least one nearby active station provided a usable weather "
                    + "measurement or weather category; false when no suggestion is available, in which case "
                    + "every other property is null."),
            Map.entry("stationName", "Name of the selected active klima-v2-10min station, or null when no numeric "
                    + "weather measurement is available."),
            Map.entry("observedAt", "Observation timestamp of the klima-v2-10min measurement returned by the "
                    + "provider, or null when no numeric weather measurement is available."),
            Map.entry("temperatureCelsius", "Temperature in degrees Celsius rounded half up to one decimal place, "
                    + "or null when the provider has no value or no suggestion is available."),
            Map.entry("windSpeedKmh", "Wind speed in km/h converted from m/s and rounded half up to one decimal "
                    + "place, or null when the provider has no value or no suggestion is available."),
            Map.entry("windGustKmh", "Wind gust in km/h converted from m/s and rounded half up to one decimal "
                    + "place, or null when the provider has no value or no suggestion is available."),
            Map.entry("windDirectionDegrees", "Wind direction in whole degrees from 0 through 359 rounded half up, "
                    + "or null when the provider has no value or no suggestion is available."),
            Map.entry("airPressureHpa", "Air pressure in hPa rounded half up to one decimal place, or null when "
                    + "the provider has no value or no suggestion is available."),
            Map.entry("humidityPercent", "Relative humidity in percent rounded half up to one decimal place, or "
                    + "null when the provider has no value or no suggestion is available."),
            Map.entry("sunDurationSeconds", "Sunshine duration in whole seconds rounded half up, or null when the "
                    + "provider has no value or no suggestion is available."),
            Map.entry("weatherCategory", WEATHER_CATEGORY_DESCRIPTION),
            Map.entry("weatherCategoryStationName", WEATHER_CATEGORY_STATION_DESCRIPTION),
            Map.entry("weatherCategoryObservedAt", WEATHER_CATEGORY_OBSERVED_AT_DESCRIPTION));

    private static final StubServer STUB = new StubServer();

    @DynamicPropertySource
    static void weatherProperties(DynamicPropertyRegistry registry) {
        registry.add("flightlog.weather.geosphere.base-url", STUB::baseUrl);
        registry.add("flightlog.weather.geosphere.timeout-millis", () -> "5000");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String adminToken;
    private String pilotToken;
    private String viewerToken;
    private long publicAirfieldId;
    private long errorAirfieldId;
    private long malformedAirfieldId;
    private long nullsAirfieldId;
    private long timeoutAirfieldId;
    private long noStationAirfieldId;
    private long rateLimitedAirfieldId;
    private long privateAirfieldId;
    private long managedPrivateAirfieldId;
    private long numericOnlyAirfieldId;
    private long categoryOnlyAirfieldId;
    private long synopUnavailableAirfieldId;

    @BeforeAll
    void createFixture() throws Exception {
        adminToken = loginAdmin();
        Account pilotAccount = createAccount("weather-pilot");
        Account viewerAccount = createAccount("weather-viewer");
        role(adminToken, pilotAccount.userId(), "PILOT");
        role(adminToken, viewerAccount.userId(), "VIEWER");
        pilotToken = login(pilotAccount.username(), PASSWORD);
        viewerToken = login(viewerAccount.username(), PASSWORD);
        long managedPilotId = createPilot(adminToken, "Weather Managed Pilot");
        addManager(adminToken, managedPilotId, pilotAccount.userId());
        long otherPilotId = createPilot(adminToken, "Weather Other Pilot");
        publicAirfieldId = createAirfield(adminToken, "Weather Normal Field", 47.0, 15.0, null, "PUBLIC");
        errorAirfieldId = createAirfield(adminToken, "Weather Error Field", 47.0, 15.2, null, "PUBLIC");
        malformedAirfieldId = createAirfield(adminToken, "Weather Malformed Field", 47.0, 15.4, null, "PUBLIC");
        nullsAirfieldId = createAirfield(adminToken, "Weather Nulls Field", 47.0, 15.6, null, "PUBLIC");
        timeoutAirfieldId = createAirfield(adminToken, "Weather Timeout Field", 47.0, 15.8, null, "PUBLIC");
        noStationAirfieldId = createAirfield(adminToken, "Weather No Station Field", 47.0, 16.6, null, "PUBLIC");
        rateLimitedAirfieldId = createAirfield(adminToken, "Weather Rate Limited Field", 47.0, 16.0, null,
                "PUBLIC");
        privateAirfieldId = createAirfield(adminToken, "Weather Private Field", 47.0, 16.8, otherPilotId,
                "PRIVATE");
        managedPrivateAirfieldId = createAirfield(adminToken, "Weather Managed Private Field", 47.0, 17.0,
                managedPilotId, "PRIVATE");
        numericOnlyAirfieldId = createAirfield(adminToken, "Weather Numeric Only Field", 48.0, 15.0, null,
                "PUBLIC");
        categoryOnlyAirfieldId = createAirfield(adminToken, "Weather Category Only Field", 48.0, 15.2, null,
                "PUBLIC");
        synopUnavailableAirfieldId = createAirfield(adminToken, "Weather Synop Unavailable Field", 48.0, 15.4,
                null, "PUBLIC");
    }

    @AfterAll
    void stopStub() {
        STUB.stop();
    }

    @Test
    void returnsExactSuggestionShapeForEveryRoleAndWritesNothing() throws Exception {
        Map<String, Long> countsBefore = tableCounts();
        for (String token : List.of(adminToken, pilotToken, viewerToken)) {
            String body = mockMvc.perform(authenticated(get(PATH)
                            .param("airfieldId", String.valueOf(publicAirfieldId))
                            .param("takeoffAt", TAKEOFF_AT), token))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            JsonNode response = MAPPER.readTree(body);
            assertEquals(RESPONSE_PROPERTIES, fieldNames(response), "response properties");
            assertTrue(response.path("available").isBoolean());
            assertTrue(response.path("available").booleanValue());
            assertEquals("Normal Station", response.path("stationName").asText());
            assertTrue(response.path("stationName").isTextual());
            assertEquals("2026-01-02T10:10:00+00:00", response.path("observedAt").asText());
            assertDecimal(response, "temperatureCelsius", "12.3");
            assertDecimal(response, "windSpeedKmh", "4.1");
            assertDecimal(response, "windGustKmh", "9.0");
            assertTrue(response.path("windDirectionDegrees").isIntegralNumber());
            assertEquals(0, response.path("windDirectionDegrees").intValue());
            assertDecimal(response, "airPressureHpa", "1013.3");
            assertDecimal(response, "humidityPercent", "55.6");
            assertTrue(response.path("sunDurationSeconds").isIntegralNumber());
            assertEquals(124, response.path("sunDurationSeconds").intValue());
            assertEquals("CLOUDY", response.path("weatherCategory").asText());
            assertEquals("Synop Cloudy Station", response.path("weatherCategoryStationName").asText());
            assertEquals("2026-01-02T10:00:00+00:00", response.path("weatherCategoryObservedAt").asText());
            assertFalse(body.contains("normal-station"), "response must not expose a station ID");
            assertFalse(body.contains("station_id"), "response must not expose raw provider fields");
            assertFalse(body.contains("\"features\""), "response must not expose raw provider data");
            assertFalse(body.contains("\"parameters\""), "response must not expose raw provider data");
        }
        assertEquals(countsBefore, tableCounts(), "reading a suggestion writes no rows or audits");
    }

    @Test
    void providerFailuresAndUnusableParametersReturnExactUnavailableShape() throws Exception {
        Map<String, Long> countsBefore = tableCounts();
        for (long airfieldId : List.of(errorAirfieldId, malformedAirfieldId, nullsAirfieldId, timeoutAirfieldId,
                noStationAirfieldId)) {
            String body = mockMvc.perform(authenticated(get(PATH)
                            .param("airfieldId", String.valueOf(airfieldId))
                            .param("takeoffAt", TAKEOFF_AT), adminToken))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            JsonNode response = MAPPER.readTree(body);
            assertEquals(RESPONSE_PROPERTIES, fieldNames(response), "unavailable response properties");
            assertTrue(response.path("available").isBoolean());
            assertFalse(response.path("available").booleanValue(), "airfield " + airfieldId + ": " + body);
            for (String field : NULLABLE_PROPERTIES) {
                assertTrue(response.has(field), field + " must be present");
                assertTrue(response.path(field).isNull(), field + " must be explicit null");
            }
        }
        assertEquals(countsBefore, tableCounts(), "unavailable suggestions write no rows or audits");
    }

    @Test
    void numericSuggestionWithoutSynopCategoryKeepsNumericValuesAndNullCategoryFields() throws Exception {
        String body = mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(numericOnlyAirfieldId))
                        .param("takeoffAt", TAKEOFF_AT), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertEquals(RESPONSE_PROPERTIES, fieldNames(response));
        assertTrue(response.path("available").booleanValue());
        assertEquals("Normal Station", response.path("stationName").asText());
        assertEquals("2026-01-02T10:10:00+00:00", response.path("observedAt").asText());
        assertDecimal(response, "temperatureCelsius", "12.3");
        assertTrue(response.path("weatherCategory").isNull(), "weatherCategory must be null");
        assertTrue(response.path("weatherCategoryStationName").isNull(), "weatherCategoryStationName must be null");
        assertTrue(response.path("weatherCategoryObservedAt").isNull(), "weatherCategoryObservedAt must be null");
    }

    @Test
    void categoryOnlySuggestionKeepsNumericSourceFieldsNull() throws Exception {
        String body = mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(categoryOnlyAirfieldId))
                        .param("takeoffAt", TAKEOFF_AT), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertEquals(RESPONSE_PROPERTIES, fieldNames(response));
        assertTrue(response.path("available").booleanValue());
        assertTrue(response.path("stationName").isNull(), "stationName must be null");
        assertTrue(response.path("observedAt").isNull(), "observedAt must be null");
        for (String field : List.of("temperatureCelsius", "windSpeedKmh", "windGustKmh",
                "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds")) {
            assertTrue(response.path(field).isNull(), field + " must be null");
        }
        assertEquals("FOG", response.path("weatherCategory").asText());
        assertEquals("Synop Fog Station", response.path("weatherCategoryStationName").asText());
        assertEquals("2026-01-02T10:00:00+00:00", response.path("weatherCategoryObservedAt").asText());
    }

    @Test
    void unavailableSynopLookupLeavesNumericSuggestionAvailable() throws Exception {
        String body = mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(synopUnavailableAirfieldId))
                        .param("takeoffAt", TAKEOFF_AT), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertTrue(response.path("available").booleanValue());
        assertEquals("Normal Station", response.path("stationName").asText());
        assertDecimal(response, "temperatureCelsius", "12.3");
        assertTrue(response.path("weatherCategory").isNull(), "weatherCategory must be null");
        assertTrue(response.path("weatherCategoryStationName").isNull(), "weatherCategoryStationName must be null");
        assertTrue(response.path("weatherCategoryObservedAt").isNull(), "weatherCategoryObservedAt must be null");
    }

    @Test
    void rateLimitedProviderResponseStillReturnsUnavailableSuggestion() throws Exception {
        Map<String, Long> countsBefore = tableCounts();
        String body = mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(rateLimitedAirfieldId))
                        .param("takeoffAt", TAKEOFF_AT), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertEquals(RESPONSE_PROPERTIES, fieldNames(response));
        assertFalse(response.path("available").booleanValue());
        for (String field : NULLABLE_PROPERTIES) {
            assertTrue(response.path(field).isNull(), field + " must be null for HTTP 429");
        }
        assertEquals(countsBefore, tableCounts(), "a rate-limited suggestion writes no rows or audits");
    }

    @Test
    void rejectsMissingNonNumericNonPositiveAndInvalidParametersWithBadRequest() throws Exception {
        List<String> invalidQueries = List.of(
                "?takeoffAt=" + TAKEOFF_AT,
                "?airfieldId=&takeoffAt=" + TAKEOFF_AT,
                "?airfieldId=abc&takeoffAt=" + TAKEOFF_AT,
                "?airfieldId=1.5&takeoffAt=" + TAKEOFF_AT,
                "?airfieldId=0&takeoffAt=" + TAKEOFF_AT,
                "?airfieldId=-5&takeoffAt=" + TAKEOFF_AT,
                "?airfieldId=99999999999999999999999&takeoffAt=" + TAKEOFF_AT,
                "?airfieldId=" + publicAirfieldId,
                "?airfieldId=" + publicAirfieldId + "&takeoffAt=",
                "?airfieldId=" + publicAirfieldId + "&takeoffAt=not-a-date",
                "?airfieldId=" + publicAirfieldId + "&takeoffAt=2026-01-02T10:15:00");
        for (String query : invalidQueries) {
            String body = mockMvc.perform(authenticated(get(PATH + query), adminToken))
                    .andExpect(status().isBadRequest())
                    .andReturn().getResponse().getContentAsString();
            JsonNode error = MAPPER.readTree(body);
            assertEquals(400, error.path("status").intValue(), query);
            assertEquals("bad request", error.path("error").asText().toLowerCase(java.util.Locale.ROOT), query);
            assertTrue(error.path("fieldErrors").isObject(), query);
        }
    }

    @Test
    void rejectsUnauthenticatedCallersWithUnauthorized() throws Exception {
        mockMvc.perform(get(PATH)
                        .param("airfieldId", String.valueOf(publicAirfieldId))
                        .param("takeoffAt", TAKEOFF_AT))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(PATH)
                        .param("airfieldId", String.valueOf(publicAirfieldId))
                        .param("takeoffAt", TAKEOFF_AT)
                        .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsNotFoundForUnknownAndUnreadableAirfields() throws Exception {
        mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", "999999")
                        .param("takeoffAt", TAKEOFF_AT), adminToken))
                .andExpect(status().isNotFound());
        for (String token : List.of(pilotToken, viewerToken)) {
            mockMvc.perform(authenticated(get(PATH)
                            .param("airfieldId", String.valueOf(privateAirfieldId))
                            .param("takeoffAt", TAKEOFF_AT), token))
                    .andExpect(status().isNotFound());
        }
        mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(privateAirfieldId))
                        .param("takeoffAt", TAKEOFF_AT), adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(managedPrivateAirfieldId))
                        .param("takeoffAt", TAKEOFF_AT), pilotToken))
                .andExpect(status().isOk());
        mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(managedPrivateAirfieldId))
                        .param("takeoffAt", TAKEOFF_AT), viewerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void openApiContractDescribesWeatherSuggestionEndpointAndSchemaExactly() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode operation = MAPPER.readTree(document).path("paths").path(PATH).path("get");
        assertTrue(operation.isObject(), "GET /api/weather/suggestion must exist");
        assertEquals("getWeatherSuggestion", operation.path("operationId").asText());
        assertEquals(List.of("Weather"), textList(operation.path("tags")));
        assertEquals("Suggest flight weather from a nearby station", operation.path("summary").asText());
        assertEquals(OPERATION_DESCRIPTION, operation.path("description").asText());
        assertTrue(operation.path("security").isArray());
        assertTrue(operation.path("security").path(0).has("bearerAuth"));
        assertFalse(operation.has("requestBody"), "suggestion must document no request body");

        Map<String, JsonNode> parameters = new LinkedHashMap<>();
        for (JsonNode parameter : operation.path("parameters")) {
            parameters.put(parameter.path("name").asText(), parameter);
        }
        assertEquals(Set.of("airfieldId", "takeoffAt"), parameters.keySet());
        JsonNode airfieldIdParameter = parameters.get("airfieldId");
        assertEquals("query", airfieldIdParameter.path("in").asText());
        assertTrue(airfieldIdParameter.path("required").booleanValue());
        assertEquals(AIRFIELD_ID_DESCRIPTION, airfieldIdParameter.path("description").asText());
        JsonNode airfieldIdSchema = airfieldIdParameter.path("schema");
        assertEquals("integer", airfieldIdSchema.path("type").asText());
        assertEquals("int64", airfieldIdSchema.path("format").asText());
        assertEquals(1, airfieldIdSchema.path("minimum").intValue());
        assertFalse(airfieldIdSchema.has("maximum"));
        JsonNode takeoffAtParameter = parameters.get("takeoffAt");
        assertEquals("query", takeoffAtParameter.path("in").asText());
        assertTrue(takeoffAtParameter.path("required").booleanValue());
        assertEquals(TAKEOFF_AT_DESCRIPTION, takeoffAtParameter.path("description").asText());
        JsonNode takeoffAtSchema = takeoffAtParameter.path("schema");
        assertEquals("string", takeoffAtSchema.path("type").asText());
        assertEquals("date-time", takeoffAtSchema.path("format").asText());

        JsonNode responses = operation.path("responses");
        assertEquals(Set.of("200", "400", "401", "404"), fieldNames(responses));
        assertEquals("#/components/schemas/WeatherSuggestionResponse",
                responses.path("200").path("content").path("application/json").path("schema").path("$ref")
                        .asText());
        assertEquals("Successful response", responses.path("200").path("description").asText());
        for (String status : List.of("400", "401", "404")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    responses.path(status).path("content").path("application/json").path("schema").path("$ref")
                            .asText(), status + " schema");
        }
        assertFalse(responses.has("403"), "no 403 documented");
        assertFalse(responses.has("409"), "no 409 documented");

        JsonNode schemas = MAPPER.readTree(document).path("components").path("schemas");
        JsonNode schema = schemas.path("WeatherSuggestionResponse");
        assertTrue(schema.isObject());
        Set<String> properties = fieldNames(schema.path("properties"));
        assertEquals(RESPONSE_PROPERTIES, properties);
        assertEquals(RESPONSE_PROPERTIES, new HashSet<>(textList(schema.path("required"))));
        for (String field : RESPONSE_PROPERTIES) {
            assertEquals(PROPERTY_DESCRIPTIONS.get(field),
                    schema.path("properties").path(field).path("description").asText(), field + " description");
        }
        JsonNode available = schema.path("properties").path("available");
        assertTrue(available.path("type").isTextual(), "available type is not nullable");
        assertEquals("boolean", available.path("type").asText());
        assertNullableType(schema.path("properties").path("stationName"), "string", null, "stationName");
        assertNullableType(schema.path("properties").path("observedAt"), "string", "date-time", "observedAt");
        assertNullableType(schema.path("properties").path("temperatureCelsius"), "number", null,
                "temperatureCelsius");
        assertNullableType(schema.path("properties").path("windSpeedKmh"), "number", null, "windSpeedKmh");
        assertNullableType(schema.path("properties").path("windGustKmh"), "number", null, "windGustKmh");
        assertNullableType(schema.path("properties").path("windDirectionDegrees"), "integer", "int32",
                "windDirectionDegrees");
        assertNullableType(schema.path("properties").path("airPressureHpa"), "number", null, "airPressureHpa");
        assertNullableType(schema.path("properties").path("humidityPercent"), "number", null, "humidityPercent");
        assertNullableType(schema.path("properties").path("sunDurationSeconds"), "integer", "int32",
                "sunDurationSeconds");
        assertNullableType(schema.path("properties").path("weatherCategory"), "string", null, "weatherCategory");
        List<Object> categoryEnum = new java.util.ArrayList<>();
        for (JsonNode value : schema.path("properties").path("weatherCategory").path("enum")) {
            categoryEnum.add(value.isNull() ? null : value.asText());
        }
        assertEquals(java.util.Arrays.asList("SUNNY", "CLOUDY", "VERY_CLOUDY", "FOG", null), categoryEnum,
                "weatherCategory enum values including null");
        assertNullableType(schema.path("properties").path("weatherCategoryStationName"), "string", null,
                "weatherCategoryStationName");
        assertNullableType(schema.path("properties").path("weatherCategoryObservedAt"), "string", "date-time",
                "weatherCategoryObservedAt");
    }

    private static void assertNullableType(JsonNode property, String type, String format, String label) {
        JsonNode typeNode = property.path("type");
        assertTrue(typeNode.isArray(), label + " nullable type array");
        Set<String> types = new HashSet<>();
        for (JsonNode entry : typeNode) {
            assertTrue(entry.isTextual(), label + " type entry");
            types.add(entry.asText());
        }
        assertEquals(Set.of(type, "null"), types, label + " types");
        if (format == null) {
            assertFalse(property.has("format"), label + " format");
        } else {
            assertEquals(format, property.path("format").asText(), label + " format");
        }
    }

    private static void assertDecimal(JsonNode response, String field, String expected) {
        assertTrue(response.path(field).isNumber(), field + " number");
        assertEquals(0, new BigDecimal(expected).compareTo(response.path(field).decimalValue()), field);
    }

    private static Set<String> fieldNames(JsonNode object) {
        assertTrue(object.isObject());
        Set<String> names = new HashSet<>();
        object.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private static List<String> textList(JsonNode array) {
        assertTrue(array.isArray());
        List<String> values = new java.util.ArrayList<>();
        array.forEach(node -> {
            assertTrue(node.isTextual());
            values.add(node.asText());
        });
        return values;
    }

    private Map<String, Long> tableCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String table : List.of("users", "pilots", "airfields", "flights", "audit_entries")) {
            Long count = jdbcTemplate.queryForObject("select count(*) from " + table, Long.class);
            assertNotNull(count);
            counts.put(table, count);
        }
        return counts;
    }

    private long createPilot(String token, String name) throws Exception {
        String response = mockMvc.perform(authenticated(post("/api/pilots"), token)
                        .content(json(Map.of("name", name))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("id").longValue();
    }

    private void addManager(String token, long pilotId, long userId) throws Exception {
        mockMvc.perform(authenticated(post("/api/pilots/{id}/managers", pilotId), token)
                        .content(json(Map.of("userId", userId))))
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
        String response = mockMvc.perform(authenticated(post("/api/airfields"), token).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("id").longValue();
    }

    private Account createAccount(String prefix) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", username, "username", username,
                                "email", "synthetic-" + username + "@example.org", "password", PASSWORD))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Account(username, MAPPER.readTree(response).path("userId").longValue());
    }

    private String login(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("token").asText();
    }

    private String loginAdmin() throws Exception {
        return login("test-admin", ADMIN_PASSWORD);
    }

    private void role(String adminToken, long userId, String role) throws Exception {
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", userId), adminToken)
                        .content(json(Map.of("role", role))))
                .andExpect(status().isOk());
    }

    private String json(Map<String, Object> body) throws Exception {
        return MAPPER.writeValueAsString(body);
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private record Account(String username, long userId) {
    }

    private static final class StubServer {
        private final HttpServer server;
        private final ExecutorService executor = Executors.newCachedThreadPool();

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

        private void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getRawQuery();
            Response response = response(path, query);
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

        private static Response response(String path, String query) {
            if (path.equals("/v1/station/historical/klima-v2-10min/filter")) {
                return new Response(200, stations(), 0);
            }
            if (path.equals("/v1/station/historical/synop-v1-1h/filter")) {
                return new Response(200, synopStations(), 0);
            }
            if (path.equals("/v1/station/historical/klima-v2-10min")) {
                return observationFor(stationId(query));
            }
            if (path.equals("/v1/station/historical/synop-v1-1h")) {
                return synopObservationFor(stationId(query));
            }
            return new Response(404, "{}", 0);
        }

        private static String stationId(String query) {
            return query == null ? "" : query.replaceAll(".*station_ids=([^&]+).*", "$1");
        }

        private static Response observationFor(String stationId) {
            if (stationId.equals("error-station") || stationId.equals("unavailable-station")) {
                return new Response(500, "{\"error\":\"provider unavailable\"}", 0);
            }
            if (stationId.equals("malformed-station")) {
                return new Response(200, "not-json", 0);
            }
            if (stationId.equals("timeout-station")) {
                return new Response(200, "{}", 6000);
            }
            if (stationId.equals("rate-limit-station")) {
                return new Response(429, "{\"error\":\"rate limited\"}", 0);
            }
            if (stationId.equals("nulls-station")) {
                return new Response(200, "{\"timestamps\":[\"2026-01-02T10:10:00+00:00\"],"
                        + "\"features\":[{\"properties\":{\"parameters\":"
                        + "{\"tl\":{\"data\":[null]},\"ff\":{\"data\":[]},\"p\":{\"data\":[null]},"
                        + "\"rf\":{\"data\":[]},\"so\":{\"data\":[null]},\"tl_flag\":{\"data\":[1]},"
                        + "\"p_flag\":{\"data\":[0]}}}}]}", 0);
            }
            return new Response(200, "{\"timestamps\":[\"2026-01-02T10:10:00+00:00\"],"
                    + "\"features\":[{\"properties\":{\"parameters\":"
                    + "{\"tl\":{\"data\":[12.25]},\"ff\":{\"data\":[1.125]},"
                    + "\"dd\":{\"data\":[359.6]},\"ffx\":{\"data\":[2.5]},"
                    + "\"p\":{\"data\":[1013.25]},\"rf\":{\"data\":[55.55]},"
                    + "\"so\":{\"data\":[123.5]},\"tl_flag\":{\"data\":[1]},"
                    + "\"p_flag\":{\"data\":[0]},\"rf_flag\":{\"data\":[0]}}}}]}", 0);
        }

        private static Response synopObservationFor(String stationId) {
            if (stationId.equals("synop-cloudy")) {
                return synopObservation("{\"data\":[4]}", null, null);
            }
            if (stationId.equals("synop-fog")) {
                return synopObservation("{\"data\":[8]}", "{\"data\":[45]}", null);
            }
            if (stationId.equals("synop-malformed")) {
                return new Response(200, "not-json", 0);
            }
            if (stationId.equals("synop-nulls")) {
                return synopObservation("{\"data\":[null]}", "{\"data\":[]}", "{\"data\":[null]}");
            }
            if (stationId.equals("synop-unavailable")) {
                return new Response(500, "{\"error\":\"provider unavailable\"}", 0);
            }
            return synopObservation("{\"data\":[9]}", null, null);
        }

        private static Response synopObservation(String cloudCover, String presentWeather, String visibility) {
            StringBuilder parameters = new StringBuilder();
            appendSynopParameter(parameters, "N", cloudCover);
            appendSynopParameter(parameters, "ww", presentWeather);
            appendSynopParameter(parameters, "VV", visibility);
            return new Response(200, "{\"timestamps\":[\"2026-01-02T10:00:00+00:00\"],"
                    + "\"features\":[{\"properties\":{\"parameters\":{" + parameters + "}}}]}", 0);
        }

        private static void appendSynopParameter(StringBuilder parameters, String name, String value) {
            if (value == null) {
                return;
            }
            if (parameters.length() > 0) {
                parameters.append(',');
            }
            parameters.append('"').append(name).append("\":").append(value);
        }

        private static String stations() {
            return "{\"matching_stations\":["
                    + "{\"id\":\"normal-station\",\"name\":\"Normal Station\",\"lat\":47.0,\"lon\":15.0},"
                    + "{\"id\":\"error-station\",\"name\":\"Error Station\",\"lat\":47.0,\"lon\":15.2},"
                    + "{\"id\":\"malformed-station\",\"name\":\"Malformed Station\",\"lat\":47.0,\"lon\":15.4},"
                    + "{\"id\":\"nulls-station\",\"name\":\"Nulls Station\",\"lat\":47.0,\"lon\":15.6},"
                    + "{\"id\":\"timeout-station\",\"name\":\"Timeout Station\",\"lat\":47.0,\"lon\":15.8},"
                    + "{\"id\":\"rate-limit-station\",\"name\":\"Rate Limit Station\",\"lat\":47.0,"
                    + "\"lon\":16.0},"
                    + "{\"id\":\"numeric-only-station\",\"name\":\"Normal Station\",\"lat\":48.0,"
                    + "\"lon\":15.0},"
                    + "{\"id\":\"unavailable-station\",\"name\":\"Unavailable Station\",\"lat\":48.0,"
                    + "\"lon\":15.2},"
                    + "{\"id\":\"synop-unavailable-station\",\"name\":\"Normal Station\",\"lat\":48.0,"
                    + "\"lon\":15.4}"
                    + "]}";
        }

        private static String synopStations() {
            return "{\"matching_stations\":["
                    + "{\"id\":\"synop-cloudy\",\"name\":\"Synop Cloudy Station\",\"lat\":47.0,\"lon\":15.0},"
                    + "{\"id\":\"synop-none-error\",\"name\":\"Synop Error Station\",\"lat\":47.0,"
                    + "\"lon\":15.2},"
                    + "{\"id\":\"synop-malformed\",\"name\":\"Synop Malformed Station\",\"lat\":47.0,"
                    + "\"lon\":15.4},"
                    + "{\"id\":\"synop-nulls\",\"name\":\"Synop Nulls Station\",\"lat\":47.0,\"lon\":15.6},"
                    + "{\"id\":\"synop-none-timeout\",\"name\":\"Synop Timeout Station\",\"lat\":47.0,"
                    + "\"lon\":15.8},"
                    + "{\"id\":\"synop-none-rate\",\"name\":\"Synop Rate Station\",\"lat\":47.0,\"lon\":16.0},"
                    + "{\"id\":\"synop-none-nostation\",\"name\":\"Synop No Station\",\"lat\":47.0,"
                    + "\"lon\":16.6},"
                    + "{\"id\":\"synop-none-private\",\"name\":\"Synop Private Station\",\"lat\":47.0,"
                    + "\"lon\":16.8},"
                    + "{\"id\":\"synop-none-managed\",\"name\":\"Synop Managed Station\",\"lat\":47.0,"
                    + "\"lon\":17.0},"
                    + "{\"id\":\"synop-none-numeric\",\"name\":\"Synop None Numeric\",\"lat\":48.0,"
                    + "\"lon\":15.0},"
                    + "{\"id\":\"synop-fog\",\"name\":\"Synop Fog Station\",\"lat\":48.0,\"lon\":15.2},"
                    + "{\"id\":\"synop-unavailable\",\"name\":\"Synop Unavailable Station\",\"lat\":48.0,"
                    + "\"lon\":15.4}"
                    + "]}";
        }

        void stop() {
            server.stop(0);
            executor.shutdownNow();
        }

        private record Response(int status, String body, long delayMillis) {
        }
    }
}
