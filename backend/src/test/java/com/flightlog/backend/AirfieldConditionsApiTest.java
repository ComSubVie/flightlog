package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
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
        "spring.datasource.url=jdbc:h2:mem:flightlog-airfield-conditions;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AirfieldConditionsApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "PilotPassword123!";
    private static final String ADMIN_PASSWORD = "StrongTestPassword123!";
    private static final String PATH = "/api/weather/airfield-conditions";
    private static final String SUGGESTION_PATH = "/api/weather/suggestion";
    private static final String OPERATION_DESCRIPTION = "Returns current airfield conditions and a 12-hour "
            + "hourly forecast for a read-only airfield. The backend selects the nearest active GeoSphere Austria "
            + "klima-v2-10min station within 50 km of the airfield coordinates and reads the latest available "
            + "10-minute observation at or before the current time for the numeric measurements, selects the "
            + "nearest active GeoSphere Austria SYNOP station within 50 km of the airfield coordinates and reads "
            + "the latest available hourly observation at or before the current time to derive a weather "
            + "category, and reads the hourly point forecast for the nearest `nwp-v2-1h-1km` grid point for the "
            + "next 12 hours. `ADMIN`, `PILOT`, and `VIEWER` callers may read it when they can read the airfield. "
            + "Provider failures, missing stations, missing usable parameters, or malformed provider responses "
            + "leave the affected values null or the forecast array empty and never change the status. The "
            + "endpoint reads no request body and writes no row, audit entry, or token.";
    private static final String AIRFIELD_ID_DESCRIPTION = "Readable airfield identifier as a positive 64-bit "
            + "integer. Missing, non-numeric, or non-positive text returns 400; an unknown airfield or an airfield "
            + "the caller cannot read returns 404.";
    private static final List<String> CONDITIONS_PROPERTIES = List.of("available", "timezone", "stationName",
            "observedAt", "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees",
            "airPressureHpa", "humidityPercent", "sunDurationSeconds", "weatherCategory",
            "weatherCategoryStationName", "weatherCategoryObservedAt", "forecast");
    private static final List<String> FORECAST_PROPERTIES = List.of("forecastAt", "temperatureCelsius",
            "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "weatherCategory", "precipitationMm");
    private static final Map<String, String> CONDITIONS_DESCRIPTIONS = Map.ofEntries(
            Map.entry("available", "True when at least one current-condition measurement or the current weather "
                    + "category is available; false when every other current-condition property is null, while "
                    + "timezone and forecast stay unchanged."),
            Map.entry("timezone", "Preferred IANA timezone identifier of the caller used to display observation "
                    + "and forecast times, or UTC when no preference is stored."),
            Map.entry("stationName", "Name of the selected active klima-v2-10min station for the current numeric "
                    + "measurements, or null when no current numeric measurement is available."),
            Map.entry("observedAt", "Observation timestamp of the selected klima-v2-10min measurement, or null "
                    + "when no current numeric measurement is available."),
            Map.entry("temperatureCelsius", "Current temperature in degrees Celsius rounded half up to one "
                    + "decimal place, or null when the latest observation has no usable value."),
            Map.entry("windSpeedKmh", "Current wind speed in km/h converted from m/s and rounded half up to one "
                    + "decimal place, or null when the latest observation has no usable value."),
            Map.entry("windGustKmh", "Current wind gust in km/h converted from m/s and rounded half up to one "
                    + "decimal place, or null when the latest observation has no usable value."),
            Map.entry("windDirectionDegrees", "Current wind direction in whole degrees from 0 through 359 rounded "
                    + "half up, or null when the latest observation has no usable value."),
            Map.entry("airPressureHpa", "Current air pressure in hPa rounded half up to one decimal place, or "
                    + "null when the latest observation has no usable value."),
            Map.entry("humidityPercent", "Current relative humidity in percent rounded half up to one decimal "
                    + "place, or null when the latest observation has no usable value."),
            Map.entry("sunDurationSeconds", "Current sunshine duration in whole seconds rounded half up, or null "
                    + "when the latest observation has no usable value."),
            Map.entry("weatherCategory", "Current weather category from the nearest active SYNOP station: FOG "
                    + "when ww is 40 through 49, or when ww is missing and decoded VV visibility is below 1000 "
                    + "metres; otherwise SUNNY for 0 through 2 cloud eighths, CLOUDY for 3 through 6, and "
                    + "VERY_CLOUDY for 7 through 8; null when no category is available."),
            Map.entry("weatherCategoryStationName", "Name of the selected active SYNOP station that supplied "
                    + "weatherCategory, or null when weatherCategory is null."),
            Map.entry("weatherCategoryObservedAt", "SYNOP observation timestamp that supplied weatherCategory, or "
                    + "null when weatherCategory is null."),
            Map.entry("forecast", "Hourly point forecast for the nearest nwp-v2-1h-1km grid point for the next 12 "
                    + "hours in ascending time order; at most 12 entries, and an empty array when no usable "
                    + "forecast entry is available."));
    private static final Map<String, String> FORECAST_DESCRIPTIONS = Map.ofEntries(
            Map.entry("forecastAt", "Forecast hour timestamp returned by the provider in ISO-8601 date-time "
                    + "text."),
            Map.entry("temperatureCelsius", "Forecast temperature in degrees Celsius rounded half up to one "
                    + "decimal place, or null when the provider has no usable value."),
            Map.entry("windSpeedKmh", "Forecast wind speed in km/h derived from the 10u and 10v components and "
                    + "rounded half up to one decimal place, or null when either component has no usable value."),
            Map.entry("windGustKmh", "Forecast wind gust in km/h converted from m/s and rounded half up to one "
                    + "decimal place, or null when the provider has no usable value."),
            Map.entry("windDirectionDegrees", "Forecast wind direction in whole degrees from 0 through 359 rounded "
                    + "half up, derived from the 10u and 10v components, or null when either component has no "
                    + "usable value or both are zero."),
            Map.entry("weatherCategory", "Forecast weather category derived from the provider total cloud cover "
                    + "tcc in percent mapped to cloud eighths: SUNNY for 0 through 2, CLOUDY for 3 through 6, and "
                    + "VERY_CLOUDY for 7 through 8; null when tcc is missing or outside 0 through 100. FOG is not "
                    + "derived because the forecast dataset has no visibility or present-weather signal."),
            Map.entry("precipitationMm", "Forecast precipitation in millimetres for the hour rounded half up to "
                    + "one decimal place, or null when the provider has no usable value."));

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
    private String preferenceToken;
    private long fullAirfieldId;
    private long categoryOnlyAirfieldId;
    private long forecastOnlyAirfieldId;
    private long outageAirfieldId;
    private long privateAirfieldId;

    @BeforeAll
    void createFixture() throws Exception {
        adminToken = loginAdmin();
        Account pilotAccount = createAccount("conditions-pilot");
        Account viewerAccount = createAccount("conditions-viewer");
        Account preferenceAccount = createAccount("conditions-preference");
        role(adminToken, pilotAccount.userId(), "PILOT");
        role(adminToken, viewerAccount.userId(), "VIEWER");
        role(adminToken, preferenceAccount.userId(), "VIEWER");
        pilotToken = login(pilotAccount.username(), PASSWORD);
        viewerToken = login(viewerAccount.username(), PASSWORD);
        preferenceToken = login(preferenceAccount.username(), PASSWORD);
        long otherPilotId = createPilot(adminToken, "Conditions Other Pilot");
        fullAirfieldId = createAirfield(adminToken, "Conditions Full Field", 46.0, 15.0, null, "PUBLIC");
        categoryOnlyAirfieldId = createAirfield(adminToken, "Conditions Category Field", 46.1, 15.0, null,
                "PUBLIC");
        forecastOnlyAirfieldId = createAirfield(adminToken, "Conditions Forecast Field", 46.2, 15.0, null,
                "PUBLIC");
        outageAirfieldId = createAirfield(adminToken, "Conditions Outage Field", 46.3, 15.0, null, "PUBLIC");
        privateAirfieldId = createAirfield(adminToken, "Conditions Private Field", 46.4, 15.0, otherPilotId,
                "PRIVATE");
    }

    @AfterAll
    void stopStub() {
        STUB.stop();
    }

    @Test
    void returnsExactConditionsShapeForEveryReadableRoleAndWritesNothing() throws Exception {
        Map<String, Long> countsBefore = tableCounts();
        int forecastRequestsBefore = STUB.pathCount("/v1/timeseries/forecast/nwp-v2-1h-1km");
        for (String token : List.of(adminToken, pilotToken, viewerToken)) {
            String body = mockMvc.perform(authenticated(get(PATH)
                            .param("airfieldId", String.valueOf(fullAirfieldId)), token))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            JsonNode response = MAPPER.readTree(body);
            assertEquals(new HashSet<>(CONDITIONS_PROPERTIES), fieldNames(response), "response properties");
            assertTrue(response.path("available").isBoolean());
            assertTrue(response.path("available").booleanValue());
            assertEquals("UTC", response.path("timezone").asText());
            assertEquals("Full Klima", response.path("stationName").asText());
            assertTrue(response.path("observedAt").isTextual());
            assertDecimal(response, "temperatureCelsius", "12.3");
            assertDecimal(response, "windSpeedKmh", "4.1");
            assertDecimal(response, "windGustKmh", "9.0");
            assertTrue(response.path("windDirectionDegrees").isIntegralNumber());
            assertEquals(0, response.path("windDirectionDegrees").intValue());
            assertDecimal(response, "airPressureHpa", "1013.3");
            assertTrue(response.has("humidityPercent"), "humidityPercent must be present");
            assertTrue(response.path("humidityPercent").isNull(), "humidityPercent must be explicit null");
            assertTrue(response.path("sunDurationSeconds").isIntegralNumber());
            assertEquals(124, response.path("sunDurationSeconds").intValue());
            assertEquals("CLOUDY", response.path("weatherCategory").asText());
            assertEquals("Full Synop", response.path("weatherCategoryStationName").asText());
            assertTrue(response.path("weatherCategoryObservedAt").isTextual());
            JsonNode forecast = response.path("forecast");
            assertTrue(forecast.isArray());
            assertEquals(12, forecast.size());
            assertTrue(forecast.get(0).path("forecastAt").isTextual());
            assertEquals(new HashSet<>(FORECAST_PROPERTIES), fieldNames(forecast.get(0)), "forecast properties");
            assertFalse(body.contains("full-klima"), "response must not expose a station ID");
            assertFalse(body.contains("\"parameters\""), "response must not expose raw provider data");
        }
        String withBody = mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(fullAirfieldId)), adminToken)
                        .content("{\"ignored\":true}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(MAPPER.readTree(withBody).path("available").booleanValue(), "GET request body is ignored");
        assertEquals(forecastRequestsBefore + 4, STUB.pathCount("/v1/timeseries/forecast/nwp-v2-1h-1km"),
                "one forecast request per conditions call");
        assertEquals(countsBefore, tableCounts(), "reading conditions writes no rows or audits");
    }

    @Test
    void categoryOnlyResponseSetsAvailableTrueWithNullNumericSourceFields() throws Exception {
        String body = mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(categoryOnlyAirfieldId)), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertEquals(new HashSet<>(CONDITIONS_PROPERTIES), fieldNames(response));
        assertTrue(response.path("available").booleanValue());
        assertTrue(response.path("stationName").isNull(), "stationName must be null");
        assertTrue(response.path("observedAt").isNull(), "observedAt must be null");
        for (String field : List.of("temperatureCelsius", "windSpeedKmh", "windGustKmh",
                "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds")) {
            assertTrue(response.has(field), field + " must be present");
            assertTrue(response.path(field).isNull(), field + " must be null");
        }
        assertEquals("CLOUDY", response.path("weatherCategory").asText());
        assertEquals("Cloudy Synop", response.path("weatherCategoryStationName").asText());
        assertTrue(response.path("weatherCategoryObservedAt").isTextual());
        assertEquals(12, response.path("forecast").size());
    }

    @Test
    void forecastOnlyProviderFailureKeepsStatusWithAvailableFalseAndReturnedForecast() throws Exception {
        String body = mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(forecastOnlyAirfieldId)), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertEquals(new HashSet<>(CONDITIONS_PROPERTIES), fieldNames(response));
        assertFalse(response.path("available").booleanValue());
        assertTrue(response.path("stationName").isNull());
        assertTrue(response.path("observedAt").isNull());
        assertTrue(response.path("weatherCategory").isNull());
        assertTrue(response.path("weatherCategoryStationName").isNull());
        assertTrue(response.path("weatherCategoryObservedAt").isNull());
        assertEquals(12, response.path("forecast").size(), "forecast stays as returned");
    }

    @Test
    void fullProviderOutageReturnsAvailableFalseAndEmptyForecast() throws Exception {
        String body = mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(outageAirfieldId)), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertEquals(new HashSet<>(CONDITIONS_PROPERTIES), fieldNames(response));
        assertFalse(response.path("available").booleanValue());
        assertTrue(response.path("forecast").isArray(), "forecast is always an array");
        assertEquals(0, response.path("forecast").size());
        assertEquals("UTC", response.path("timezone").asText());
        for (String field : List.of("stationName", "observedAt", "temperatureCelsius", "windSpeedKmh",
                "windGustKmh", "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds",
                "weatherCategory", "weatherCategoryStationName", "weatherCategoryObservedAt")) {
            assertTrue(response.path(field).isNull(), field + " must be null");
        }
    }

    @Test
    void timezoneReturnsStoredPreferenceAndUtcWhenNoPreferenceIsStored() throws Exception {
        mockMvc.perform(authenticated(put("/api/me/preferences"), preferenceToken)
                        .content(json(Map.of("theme", "SYSTEM", "timezone", "Europe/Vienna"))))
                .andExpect(status().isOk());
        String preferred = mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(fullAirfieldId)), preferenceToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals("Europe/Vienna", MAPPER.readTree(preferred).path("timezone").asText());
        for (String token : List.of(adminToken, viewerToken)) {
            String body = mockMvc.perform(authenticated(get(PATH)
                            .param("airfieldId", String.valueOf(fullAirfieldId)), token))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertEquals("UTC", MAPPER.readTree(body).path("timezone").asText());
        }
    }

    @Test
    void rejectsMissingNonNumericNonPositiveAndBlankParametersWithBadRequest() throws Exception {
        List<String> invalidQueries = List.of("", "?airfieldId=", "?airfieldId=abc", "?airfieldId=1.5",
                "?airfieldId=0", "?airfieldId=-5", "?airfieldId=99999999999999999999999",
                "?airfieldId=%20%20");
        for (String query : invalidQueries) {
            String body = mockMvc.perform(authenticated(get(PATH + query), adminToken))
                    .andExpect(status().isBadRequest())
                    .andReturn().getResponse().getContentAsString();
            JsonNode error = MAPPER.readTree(body);
            assertEquals(400, error.path("status").intValue(), query);
            assertTrue(error.path("fieldErrors").isObject(), query);
        }
    }

    @Test
    void rejectsUnauthenticatedCallersWithUnauthorized() throws Exception {
        mockMvc.perform(get(PATH).param("airfieldId", String.valueOf(fullAirfieldId)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(PATH).param("airfieldId", String.valueOf(fullAirfieldId))
                        .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsNotFoundForUnknownAndUnreadableAirfields() throws Exception {
        mockMvc.perform(authenticated(get(PATH).param("airfieldId", "999999"), adminToken))
                .andExpect(status().isNotFound());
        for (String token : List.of(pilotToken, viewerToken)) {
            mockMvc.perform(authenticated(get(PATH)
                            .param("airfieldId", String.valueOf(privateAirfieldId)), token))
                    .andExpect(status().isNotFound());
        }
        mockMvc.perform(authenticated(get(PATH)
                        .param("airfieldId", String.valueOf(privateAirfieldId)), adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void existingWeatherSuggestionResponsesRemainUnchanged() throws Exception {
        String body = mockMvc.perform(authenticated(get(SUGGESTION_PATH)
                        .param("airfieldId", String.valueOf(fullAirfieldId))
                        .param("takeoffAt", "2035-06-16T12:15:00Z"), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = MAPPER.readTree(body);
        assertEquals(Set.of("available", "stationName", "observedAt", "temperatureCelsius", "windSpeedKmh",
                "windGustKmh", "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds",
                "weatherCategory", "weatherCategoryStationName", "weatherCategoryObservedAt"),
                fieldNames(response), "suggestion properties stay unchanged");
        assertTrue(response.path("available").booleanValue());
        assertEquals("Full Klima", response.path("stationName").asText());
        assertEquals("2035-06-16T12:10:00Z", response.path("observedAt").asText());
        assertDecimal(response, "temperatureCelsius", "12.3");
        assertDecimal(response, "windSpeedKmh", "4.1");
        assertDecimal(response, "windGustKmh", "9.0");
        assertEquals(0, response.path("windDirectionDegrees").intValue());
        assertDecimal(response, "airPressureHpa", "1013.3");
        assertTrue(response.path("humidityPercent").isNull());
        assertEquals(124, response.path("sunDurationSeconds").intValue());
        assertEquals("CLOUDY", response.path("weatherCategory").asText());
        assertEquals("Full Synop", response.path("weatherCategoryStationName").asText());
        assertEquals("2035-06-16T12:00:00Z", response.path("weatherCategoryObservedAt").asText());
    }

    @Test
    void openApiContractDescribesAirfieldConditionsEndpointAndSchemasExactly() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode operation = MAPPER.readTree(document).path("paths").path(PATH).path("get");
        assertTrue(operation.isObject(), "GET /api/weather/airfield-conditions must exist");
        assertEquals("getAirfieldConditions", operation.path("operationId").asText());
        assertEquals(List.of("Weather"), textList(operation.path("tags")));
        assertEquals("Show current airfield conditions and a 12-hour forecast", operation.path("summary").asText());
        assertEquals(OPERATION_DESCRIPTION, operation.path("description").asText());
        assertTrue(operation.path("security").isArray());
        assertTrue(operation.path("security").path(0).has("bearerAuth"));
        assertFalse(operation.has("requestBody"), "conditions must document no request body");

        assertEquals(1, operation.path("parameters").size());
        JsonNode parameter = operation.path("parameters").get(0);
        assertEquals("airfieldId", parameter.path("name").asText());
        assertEquals("query", parameter.path("in").asText());
        assertTrue(parameter.path("required").booleanValue());
        assertEquals(AIRFIELD_ID_DESCRIPTION, parameter.path("description").asText());
        JsonNode parameterSchema = parameter.path("schema");
        assertEquals("integer", parameterSchema.path("type").asText());
        assertEquals("int64", parameterSchema.path("format").asText());
        assertEquals(1, parameterSchema.path("minimum").intValue());
        assertFalse(parameterSchema.has("maximum"));

        JsonNode responses = operation.path("responses");
        assertEquals(Set.of("200", "400", "401", "404"), fieldNames(responses));
        assertEquals("#/components/schemas/AirfieldConditionsResponse",
                responses.path("200").path("content").path("application/json").path("schema").path("$ref")
                        .asText());
        assertEquals("Successful response", responses.path("200").path("description").asText());
        for (String status : List.of("400", "401", "404")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    responses.path(status).path("content").path("application/json").path("schema").path("$ref")
                            .asText(), status + " schema");
        }
        for (String status : listFieldNames(responses)) {
            assertFalse(Set.of("403", "409").contains(status), status + " must not be documented");
            assertFalse(status.startsWith("5"), "no 5xx status may be documented");
        }

        JsonNode schemas = MAPPER.readTree(document).path("components").path("schemas");
        assertConditionSchema(schemas.path("AirfieldConditionsResponse"));
        assertForecastSchema(schemas.path("AirfieldForecastEntryResponse"));
    }

    private static void assertConditionSchema(JsonNode schema) {
        assertTrue(schema.isObject(), "AirfieldConditionsResponse schema");
        assertEquals(CONDITIONS_PROPERTIES, listFieldNames(schema.path("properties")), "property order");
        assertEquals(new HashSet<>(CONDITIONS_PROPERTIES), new HashSet<>(textList(schema.path("required"))),
                "required set");
        for (String field : CONDITIONS_PROPERTIES) {
            assertEquals(CONDITIONS_DESCRIPTIONS.get(field),
                    schema.path("properties").path(field).path("description").asText(), field + " description");
        }
        JsonNode properties = schema.path("properties");
        assertNonNullType(properties.path("available"), "boolean", null, "available");
        assertNonNullType(properties.path("timezone"), "string", null, "timezone");
        assertNullableType(properties.path("stationName"), "string", null, "stationName");
        assertNullableType(properties.path("observedAt"), "string", "date-time", "observedAt");
        assertNullableType(properties.path("temperatureCelsius"), "number", null, "temperatureCelsius");
        assertNullableType(properties.path("windSpeedKmh"), "number", null, "windSpeedKmh");
        assertNullableType(properties.path("windGustKmh"), "number", null, "windGustKmh");
        assertNullableType(properties.path("windDirectionDegrees"), "integer", "int32", "windDirectionDegrees");
        assertNullableType(properties.path("airPressureHpa"), "number", null, "airPressureHpa");
        assertNullableType(properties.path("humidityPercent"), "number", null, "humidityPercent");
        assertNullableType(properties.path("sunDurationSeconds"), "integer", "int32", "sunDurationSeconds");
        assertNullableType(properties.path("weatherCategory"), "string", null, "weatherCategory");
        assertEnum(properties.path("weatherCategory"), "weatherCategory");
        assertNullableType(properties.path("weatherCategoryStationName"), "string", null,
                "weatherCategoryStationName");
        assertNullableType(properties.path("weatherCategoryObservedAt"), "string", "date-time",
                "weatherCategoryObservedAt");
        JsonNode forecast = properties.path("forecast");
        assertNonNullType(forecast, "array", null, "forecast");
        assertEquals("#/components/schemas/AirfieldForecastEntryResponse",
                forecast.path("items").path("$ref").asText(), "forecast items");
    }

    private static void assertForecastSchema(JsonNode schema) {
        assertTrue(schema.isObject(), "AirfieldForecastEntryResponse schema");
        assertEquals(FORECAST_PROPERTIES, listFieldNames(schema.path("properties")), "property order");
        assertEquals(new HashSet<>(FORECAST_PROPERTIES), new HashSet<>(textList(schema.path("required"))),
                "required set");
        for (String field : FORECAST_PROPERTIES) {
            assertEquals(FORECAST_DESCRIPTIONS.get(field),
                    schema.path("properties").path(field).path("description").asText(), field + " description");
        }
        JsonNode properties = schema.path("properties");
        assertNonNullType(properties.path("forecastAt"), "string", "date-time", "forecastAt");
        assertNullableType(properties.path("temperatureCelsius"), "number", null, "temperatureCelsius");
        assertNullableType(properties.path("windSpeedKmh"), "number", null, "windSpeedKmh");
        assertNullableType(properties.path("windGustKmh"), "number", null, "windGustKmh");
        assertNullableType(properties.path("windDirectionDegrees"), "integer", "int32", "windDirectionDegrees");
        assertNullableType(properties.path("weatherCategory"), "string", null, "weatherCategory");
        assertEnum(properties.path("weatherCategory"), "weatherCategory");
        assertNullableType(properties.path("precipitationMm"), "number", null, "precipitationMm");
    }

    private static void assertNonNullType(JsonNode property, String type, String format, String label) {
        assertTrue(property.path("type").isTextual(), label + " non-null type");
        assertEquals(type, property.path("type").asText(), label + " type");
        if (format == null) {
            assertFalse(property.has("format"), label + " format");
        } else {
            assertEquals(format, property.path("format").asText(), label + " format");
        }
        assertFalse(property.path("nullable").asBoolean(false), label + " nullable");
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

    private static void assertEnum(JsonNode property, String label) {
        List<Object> values = new ArrayList<>();
        for (JsonNode value : property.path("enum")) {
            values.add(value.isNull() ? null : value.asText());
        }
        assertEquals(java.util.Arrays.asList("SUNNY", "CLOUDY", "VERY_CLOUDY", "FOG", null), values,
                label + " enum values including null");
    }

    private static void assertDecimal(JsonNode response, String field, String expected) {
        assertTrue(response.path(field).isNumber(), field + " number");
        assertEquals(0, new BigDecimal(expected).compareTo(response.path(field).decimalValue()), field);
    }

    private static Set<String> fieldNames(JsonNode object) {
        assertTrue(object.isObject());
        return new HashSet<>(listFieldNames(object));
    }

    private static List<String> listFieldNames(JsonNode object) {
        assertTrue(object.isObject());
        List<String> names = new ArrayList<>();
        object.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private static List<String> textList(JsonNode array) {
        assertTrue(array.isArray());
        List<String> values = new ArrayList<>();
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
        private static final String KLIMA_PATH = "/v1/station/historical/klima-v2-10min";
        private static final String KLIMA_FILTER_PATH = "/v1/station/historical/klima-v2-10min/filter";
        private static final String SYNOP_PATH = "/v1/station/historical/synop-v1-1h";
        private static final String SYNOP_FILTER_PATH = "/v1/station/historical/synop-v1-1h/filter";
        private static final String FORECAST_PATH = "/v1/timeseries/forecast/nwp-v2-1h-1km";
        private final HttpServer server;
        private final ExecutorService executor = Executors.newCachedThreadPool();
        private final List<String> paths = new CopyOnWriteArrayList<>();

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

        int pathCount(String path) {
            return (int) paths.stream().filter(path::equals).count();
        }

        private void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getRawQuery();
            paths.add(path);
            Response response = respond(path, query);
            byte[] body = response.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(response.status(), body.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        }

        private static Response respond(String path, String query) {
            if (path.equals(KLIMA_FILTER_PATH)) {
                return new Response(200, klimaStations(), 0);
            }
            if (path.equals(SYNOP_FILTER_PATH)) {
                return new Response(200, synopStations(), 0);
            }
            if (path.equals(KLIMA_PATH)) {
                return klimaObservation(stationId(query), endText(query));
            }
            if (path.equals(SYNOP_PATH)) {
                return synopObservation(stationId(query), endText(query));
            }
            if (path.equals(FORECAST_PATH)) {
                return forecast(latLon(query), startText(query));
            }
            return new Response(404, "{}", 0);
        }

        private static Response klimaObservation(String stationId, String end) {
            if (stationId.equals("klima-error")) {
                return new Response(500, "{\"error\":\"provider unavailable\"}", 0);
            }
            if (stationId.equals("klima-nulls")) {
                return new Response(200, "{\"timestamps\":[\"" + end + ":00Z\"],"
                        + "\"features\":[{\"properties\":{\"parameters\":"
                        + "{\"tl\":{\"data\":[null]},\"ff\":{\"data\":[null]},\"dd\":{\"data\":[null]},"
                        + "\"ffx\":{\"data\":[null]},\"p\":{\"data\":[null]},\"rf\":{\"data\":[null]},"
                        + "\"so\":{\"data\":[null]}}}}]}", 0);
            }
            return new Response(200, "{\"timestamps\":[\"" + end + ":00Z\"],"
                    + "\"features\":[{\"properties\":{\"parameters\":"
                    + "{\"tl\":{\"data\":[12.25]},\"ff\":{\"data\":[1.125]},"
                    + "\"dd\":{\"data\":[359.6]},\"ffx\":{\"data\":[2.5]},"
                    + "\"p\":{\"data\":[1013.25]},\"rf\":{\"data\":[null]},"
                    + "\"so\":{\"data\":[123.5]},\"tl_flag\":{\"data\":[1]},"
                    + "\"p_flag\":{\"data\":[0]}}}}]}", 0);
        }

        private static Response synopObservation(String stationId, String end) {
            if (stationId.equals("synop-error")) {
                return new Response(500, "{\"error\":\"provider unavailable\"}", 0);
            }
            return new Response(200, "{\"timestamps\":[\"" + end + ":00Z\"],"
                    + "\"features\":[{\"properties\":{\"parameters\":"
                    + "{\"N\":{\"data\":[4]},\"ww\":{\"data\":[null]},\"VV\":{\"data\":[null]}}}}]}", 0);
        }

        private static Response forecast(String latLon, String start) {
            if (latLon.startsWith("46.3")) {
                return new Response(500, "{\"error\":\"provider unavailable\"}", 0);
            }
            Instant first = Instant.parse(start + ":00Z");
            StringBuilder timestamps = new StringBuilder();
            List<String> twoT = new ArrayList<>();
            List<String> u = new ArrayList<>();
            List<String> v = new ArrayList<>();
            List<String> gust = new ArrayList<>();
            List<String> tcc = new ArrayList<>();
            List<String> tp = new ArrayList<>();
            for (int hour = 0; hour < 12; hour++) {
                if (hour > 0) {
                    timestamps.append(',');
                }
                timestamps.append('"').append(first.plus(hour, ChronoUnit.HOURS).toString()).append('"');
                twoT.add(String.valueOf(10.0 + hour));
                u.add("1.0");
                v.add("1.0");
                gust.add("2.0");
                tcc.add("50");
                tp.add("0.5");
            }
            return new Response(200, "{\"timestamps\":[" + timestamps + "],\"features\":[{\"properties\":"
                    + "{\"parameters\":{\"2t\":{\"data\":[" + String.join(",", twoT) + "]},"
                    + "\"10u\":{\"data\":[" + String.join(",", u) + "]},"
                    + "\"10v\":{\"data\":[" + String.join(",", v) + "]},"
                    + "\"10fg\":{\"data\":[" + String.join(",", gust) + "]},"
                    + "\"tcc\":{\"data\":[" + String.join(",", tcc) + "]},"
                    + "\"tp\":{\"data\":[" + String.join(",", tp) + "]}}}}]}", 0);
        }

        private static String stationId(String query) {
            return query == null ? "" : query.replaceAll(".*station_ids=([^&]+).*", "$1");
        }

        private static String endText(String query) {
            return query == null ? "" : query.replaceAll(".*[?&]end=([^&]+).*", "$1");
        }

        private static String startText(String query) {
            return query == null ? "" : query.replaceAll(".*[?&]start=([^&]+).*", "$1");
        }

        private static String latLon(String query) {
            return query == null ? "" : query.replaceAll(".*[?&]lat_lon=([^&]+).*", "$1");
        }

        private static String klimaStations() {
            return "{\"matching_stations\":["
                    + "{\"id\":\"klima-full\",\"name\":\"Full Klima\",\"lat\":46.0,\"lon\":15.0},"
                    + "{\"id\":\"klima-nulls\",\"name\":\"Null Klima\",\"lat\":46.1,\"lon\":15.0},"
                    + "{\"id\":\"klima-error\",\"name\":\"Error Klima\",\"lat\":46.2,\"lon\":15.0},"
                    + "{\"id\":\"klima-error\",\"name\":\"Outage Klima\",\"lat\":46.3,\"lon\":15.0},"
                    + "{\"id\":\"klima-full\",\"name\":\"Private Klima\",\"lat\":46.4,\"lon\":15.0}"
                    + "]}";
        }

        private static String synopStations() {
            return "{\"matching_stations\":["
                    + "{\"id\":\"synop-full\",\"name\":\"Full Synop\",\"lat\":46.0,\"lon\":15.0},"
                    + "{\"id\":\"synop-cloudy\",\"name\":\"Cloudy Synop\",\"lat\":46.1,\"lon\":15.0},"
                    + "{\"id\":\"synop-error\",\"name\":\"Error Synop\",\"lat\":46.2,\"lon\":15.0},"
                    + "{\"id\":\"synop-error\",\"name\":\"Outage Synop\",\"lat\":46.3,\"lon\":15.0},"
                    + "{\"id\":\"synop-full\",\"name\":\"Private Synop\",\"lat\":46.4,\"lon\":15.0}"
                    + "]}";
        }

        void stop() {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    private record Response(int status, String body, long delayMillis) {
    }
}
