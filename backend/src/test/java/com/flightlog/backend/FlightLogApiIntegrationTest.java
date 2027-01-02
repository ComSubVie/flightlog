package com.flightlog.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jayway.jsonpath.JsonPath;
import com.flightlog.backend.audit.AuditEntry;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.battery.ChargeRepository;
import com.flightlog.backend.common.engagement.EntityType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.LinkedHashMap;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterAll;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-tests;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class FlightLogApiIntegrationTest {
    private static final Map<String, Integer> CORRECTION_RESPONSE_TRIGGERS = Map.ofEntries(
            Map.entry("200.pilot.manager-a.manager-a-created", 200),
            Map.entry("200.pilot.manager-a.manager-b-created", 200),
            Map.entry("200.pilot.manager-a.admin-created", 200),
            Map.entry("200.pilot.manager-b.manager-a-created", 200),
            Map.entry("200.pilot.manager-b.manager-b-created", 200),
            Map.entry("200.pilot.manager-b.admin-created", 200),
            Map.entry("200.admin.unmanaged-flight", 200),
            Map.entry("200.pilot.reassign-both-managed", 200),
            Map.entry("200.pilot.revocation-before", 200),
            Map.entry("200.pilot.empty-battery", 200),
            Map.entry("200.admin.single-battery", 200),
            Map.entry("200.pilot.multiple-batteries", 200),
            Map.entry("400.binding-missing-fields", 400),
            Map.entry("400.binding-malformed-duration", 400),
            Map.entry("400.validation-invalid-duration", 400),
            Map.entry("400.binding-missing-takeoff", 400),
            Map.entry("400.validation-event-limit", 400),
            Map.entry("400.resource-model-pilot-mismatch", 400),
            Map.entry("400.resource-wrong-pilot-battery", 400),
            Map.entry("401.missing-authentication", 401),
            Map.entry("401.invalid-token", 401),
            Map.entry("403.shared-model-only", 403),
            Map.entry("403.non-manager-pilot", 403),
            Map.entry("403.viewer", 403),
            Map.entry("403.destination-only", 403),
            Map.entry("403.source-only", 403),
            Map.entry("403.revoked-manager", 403),
            Map.entry("404.missing-flight", 404),
            Map.entry("404.missing-pilot", 404),
            Map.entry("404.missing-model", 404),
            Map.entry("404.missing-airfield", 404),
            Map.entry("404.missing-battery", 404),
            Map.entry("409.retired-battery", 409),
            Map.entry("409.same-model-overlap", 409));
    private static final Set<String> OBSERVED_CORRECTION_RESPONSE_TRIGGERS = ConcurrentHashMap.newKeySet();
    private static final AtomicLong FLIGHT_START_SEQUENCE = new AtomicLong();
    private static final List<String> MODEL_METADATA_FIELDS = List.of(
            "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes");
    private static final byte[] MODEL_METADATA_PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/fXcAAAAASUVORK5CYII=");

    @AfterAll
    static void correctionResponseTriggerCoverageIsComplete() {
        assertEquals(CORRECTION_RESPONSE_TRIGGERS.keySet(), OBSERVED_CORRECTION_RESPONSE_TRIGGERS,
                "Every required PUT /api/flights/{id} response status trigger must execute exactly once");
    }

    private static void recordCorrectionResponseTrigger(String trigger, int status) {
        Integer expectedStatus = CORRECTION_RESPONSE_TRIGGERS.get(trigger);
        assertNotNull(expectedStatus, "Unexpected correction response trigger: " + trigger);
        assertEquals(expectedStatus.intValue(), status, trigger + " route-specific status");
        assertTrue(OBSERVED_CORRECTION_RESPONSE_TRIGGERS.add(trigger),
                "Correction response trigger must be recorded once: " + trigger);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuditEntryRepository auditEntryRepository;

    @Autowired
    private ChargeRepository chargeRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void registrationPersistsAnInternalTransferIdentityWithoutChangingItsResponse() throws Exception {
        String username = "identity-" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(registrationBody(username, "SyntheticPassword123!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferKey").doesNotExist())
                .andExpect(jsonPath("$.role").value("PILOT"))
                .andReturn().getResponse().getContentAsString();
        long userId = ((Number) JsonPath.read(response, "$.userId")).longValue();
        assertStoredTransferKey("users", userId);
        assertEquals(username, jdbcTemplate.queryForObject("select username from users where id = ?",
                String.class, userId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from audit_entries where entity_type = 'USER' and entity_id = ?",
                Integer.class, userId));
    }

    @Test
    void duplicateUsernameRegistrationReturnsConflictApiError() throws Exception {
        String username = "duplicate-" + UUID.randomUUID().toString().replace("-", "");
        String body = json(registrationBody(username, "StrongSyntheticPassword123!"));
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.timestamp").isString())
                .andExpect(jsonPath("$.status").isNumber())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").isString())
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.message").value("Username is already in use"))
                .andExpect(jsonPath("$.fieldErrors").isMap())
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    @Test
    void wrongPasswordLoginReturnsUnauthorizedApiError() throws Exception {
        String username = "wrong-password-" + UUID.randomUUID().toString().replace("-", "");
        String registrationBody = json(registrationBody(username, "StrongSyntheticPassword123!"));
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(registrationBody))
                .andExpect(status().isCreated());

        String validLoginBody = json(Map.of("username", username, "password", "StrongSyntheticPassword123!"));
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(validLoginBody))
                .andExpect(status().isOk());

        String loginBody = json(Map.of("username", username, "password", "DifferentSyntheticPassword123!"));
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(loginBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.timestamp").isString())
                .andExpect(jsonPath("$.status").isNumber())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").isString())
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.message").value("Invalid username or password"))
                .andExpect(jsonPath("$.fieldErrors").isMap())
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    @Test
    void generatedOpenApiDocumentsOnlyApplicableProtectedOperationErrors() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertFalse(document.contains("transferKey"));
        Object parsedPaths = JsonPath.read(document, "$.paths");
        Map<?, ?> paths = (Map<?, ?>) parsedPaths;
        assertEquals(Set.of("/api/battery-transfers/export", "/api/battery-transfers/preview",
                        "/api/battery-transfers/import", "/api/data-transfers/backup",
                        "/api/data-transfers/backup/preview", "/api/data-transfers/backup/import",
                        "/api/flight-transfers/export", "/api/flight-transfers/references",
                        "/api/flight-transfers/preview", "/api/flight-transfers/import"),
                paths.keySet().stream().map(Object::toString)
                        .filter(path -> path.toLowerCase(java.util.Locale.ROOT).contains("transfer"))
                        .collect(java.util.stream.Collectors.toSet()));

        assertOperationResponses(document, "$.paths['/api/auth/register'].post",
                Set.of("201", "400", "409"));
        assertEquals("#/components/schemas/AuthResponse",
                JsonPath.read(document, "$.paths['/api/auth/register'].post.responses"
                        + "['201'].content['application/json'].schema.$ref"));
        assertEquals("Created",
                JsonPath.read(document, "$.paths['/api/auth/register'].post.responses['201'].description"));
        assertEquals("Invalid input",
                JsonPath.read(document, "$.paths['/api/auth/register'].post.responses['400'].description"));
        assertEquals("Username conflict",
                JsonPath.read(document, "$.paths['/api/auth/register'].post.responses['409'].description"));
        assertOperationResponses(document, "$.paths['/api/auth/login'].post",
                Set.of("200", "400", "401"));
        assertEquals("#/components/schemas/AuthResponse",
                JsonPath.read(document, "$.paths['/api/auth/login'].post.responses"
                        + "['200'].content['application/json'].schema.$ref"));
        assertEquals("Successful response",
                JsonPath.read(document, "$.paths['/api/auth/login'].post.responses['200'].description"));
        assertEquals("Invalid input",
                JsonPath.read(document, "$.paths['/api/auth/login'].post.responses['400'].description"));
        assertEquals("Invalid credentials",
                JsonPath.read(document, "$.paths['/api/auth/login'].post.responses['401'].description"));

        assertOperationResponses(document, "$.paths['/api/flight-days'].get",
                Set.of("200", "400", "401"));
        assertOperationResponses(document, "$.paths['/api/models/{id}'].get",
                Set.of("200", "400", "401", "404"));
        assertOperationResponses(document, "$.paths['/api/models'].post",
                Set.of("201", "400", "401", "403", "404"));
        assertOperationResponses(document, "$.paths['/api/models/{id}/image'].get",
                Set.of("200", "400", "401", "404"));
        assertOperationResponses(document, "$.paths['/api/models/{id}/image'].put",
                Set.of("200", "400", "401", "403", "404", "409"));
        assertOperationResponses(document, "$.paths['/api/pilots/{id}/image'].get",
                Set.of("200", "400", "401", "404"));
        assertOperationResponses(document, "$.paths['/api/pilots/{id}/image'].put",
                Set.of("200", "400", "401", "403", "404"));
        assertOperationResponses(document, "$.paths['/api/pilots/{id}/image'].delete",
                Set.of("200", "400", "401", "403", "404"));
        assertOperationResponses(document, "$.paths['/api/pilots/{id}/managers'].post",
                Set.of("200", "400", "401", "403", "404", "409"));
        assertOperationResponses(document, "$.paths['/api/batteries/{id}/charges'].post",
                Set.of("201", "400", "401", "403", "404", "409"));
        assertOperationResponses(document, "$.paths['/api/models'].get",
                Set.of("200", "400", "401"));
        assertOperationResponses(document, "$.paths['/api/data-transfers/backup'].get",
                Set.of("200", "401", "403", "406", "413", "500"));
        assertOperationResponses(document, "$.paths['/api/data-transfers/backup/preview'].post",
                Set.of("200", "400", "401", "403", "409"));
        assertBackupModeParameter(document, "$.paths['/api/data-transfers/backup/preview'].post");
        assertOperationResponses(document, "$.paths['/api/data-transfers/backup/import'].post",
                Set.of("200", "400", "401", "403", "409"));
        assertBackupModeParameter(document, "$.paths['/api/data-transfers/backup/import'].post");
        assertOperationResponses(document, "$.paths['/api/flight-transfers/preview'].post",
                Set.of("200", "400", "401", "403", "409"));
        assertEquals("#/components/schemas/FlightImportPreviewResponse",
                JsonPath.read(document, "$.paths['/api/flight-transfers/preview'].post.responses"
                        + "['200'].content['application/json'].schema.$ref"));
        Map<String, Object> previewResponse = JsonPath.read(document,
                "$.components.schemas.FlightImportPreviewResponse");
        Map<String, Object> previewProperties = JsonPath.read(document,
                "$.components.schemas.FlightImportPreviewResponse.properties");
        assertEquals(Set.of("previewToken", "mode", "scope", "flights"), previewProperties.keySet());
        Object previewRequiredValue = previewResponse.get("required");
        assertTrue(previewRequiredValue instanceof List<?>, "preview required must be an array");
        List<?> previewRequired = (List<?>) previewRequiredValue;
        assertTrue(previewRequired.stream().allMatch(String.class::isInstance),
                "preview required members must be strings");
        assertEquals(Set.of("previewToken", "mode", "scope", "flights"),
                previewRequired.stream().map(String.class::cast).collect(Collectors.toSet()));
        Map<String, Object> previewMode = JsonPath.read(document,
                "$.components.schemas.FlightImportPreviewResponse.properties.mode");
        assertEquals("string", previewMode.get("type"));
        Object previewModeValue = previewMode.get("enum");
        assertTrue(previewModeValue instanceof List<?>, "preview mode enum must be an array");
        List<?> previewModeValues = (List<?>) previewModeValue;
        assertTrue(previewModeValues.stream().allMatch(String.class::isInstance),
                "preview mode enum members must be strings");
        assertEquals(Set.of("merge", "replace"),
                previewModeValues.stream().map(String.class::cast).collect(Collectors.toSet()));
        assertFalse(previewModeValues.contains(null));
        assertFalse(previewMode.containsKey("default"));
        assertFalse(previewMode.containsKey("format"));
        assertOperationResponses(document, "$.paths['/api/flight-transfers/import'].post",
                Set.of("200", "400", "401", "403", "409"));
    }

    @Test
    void generatedOpenApiDocumentsRequiredNullableBackupFlightMode() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals("#/components/schemas/BackupDocument", JsonPath.read(document,
                "$.paths['/api/data-transfers/backup'].get.responses['200'].content['application/json'].schema.$ref"));
        Map<String, Object> flights = JsonPath.read(document, "$.components.schemas.BackupDocument.properties.flights");
        assertEquals("array", flights.get("type"));
        assertEquals("#/components/schemas/FlightRecord", ((Map<?, ?>) flights.get("items")).get("$ref"));
        List<?> required = JsonPath.read(document, "$.components.schemas.FlightRecord.required");
        assertTrue(required.contains("batteryConnectionMode"));
        Map<String, Object> mode = JsonPath.read(document,
                "$.components.schemas.FlightRecord.properties.batteryConnectionMode");
        assertEquals(List.of("string", "null"), mode.get("type"));
        List<Object> expectedModes = new ArrayList<>(List.of("SERIES", "PARALLEL"));
        expectedModes.add(null);
        assertEquals(expectedModes, mode.get("enum"));
    }

    @Test
    void flightCorrectionContractDocumentsManagerBoundaryAndStableSchemas() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertOperationResponses(document, "$.paths['/api/flights/{id}'].put",
                Set.of("200", "400", "401", "403", "404", "409"));
        assertEquals("Correct a flight",
                JsonPath.read(document, "$.paths['/api/flights/{id}'].put.summary"));
        String description = JsonPath.read(document, "$.paths['/api/flights/{id}'].put.description");
        assertTrue(description.contains("ADMIN may correct any flight"));
        assertTrue(description.contains("PILOT must currently manage both"));
        assertTrue(description.contains("existing flight's actual pilot"));
        assertTrue(description.contains("requested destination pilot"));
        assertTrue(description.contains("returns 409"));
        assertTrue(JsonPath.read(document, "$.paths['/api/flights'].post.description").toString()
                .contains("same aircraft model"));
        assertEquals("Conflict", JsonPath.read(document,
                "$.paths['/api/flights'].post.responses['409'].description"));
        assertEquals("#/components/schemas/ApiErrorResponse", JsonPath.read(document,
                "$.paths['/api/flights'].post.responses['409'].content['application/json'].schema.$ref"));
        assertTrue(description.contains("requested interval"));
        assertEquals("Conflict", JsonPath.read(document,
                "$.paths['/api/flights/{id}'].put.responses['409'].description"));
        assertEquals("#/components/schemas/ApiErrorResponse", JsonPath.read(document,
                "$.paths['/api/flights/{id}'].put.responses['409'].content['application/json'].schema.$ref"));
        assertEquals("#/components/schemas/FlightRequest",
                JsonPath.read(document, "$.paths['/api/flights/{id}'].put.requestBody.content['application/json'].schema.$ref"));
        assertEquals("#/components/schemas/FlightResponse",
                JsonPath.read(document, "$.paths['/api/flights/{id}'].put.responses['200'].content['application/json'].schema.$ref"));
        assertEquals(Set.of("pilotId", "airfieldId", "modelId", "batteryIds", "takeoffAt",
                        "durationSeconds", "takeoffLandingCount", "event", "batteryConnectionMode", "purpose",
                        "weather", "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees",
                        "airPressureHpa", "humidityPercent", "sunDurationSeconds", "weatherCategory",
                        "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds"),
                ((Map<String, Object>) JsonPath.read(document,
                        "$.components.schemas.FlightRequest.properties")).keySet());
        assertEquals(Set.of("id", "pilotId", "airfieldId", "modelId", "batteryIds", "takeoffAt",
                        "durationSeconds", "takeoffLandingCount", "event", "modelImageUrl", "batteryConnectionMode",
                        "purpose", "weather", "temperatureCelsius", "windSpeedKmh", "windGustKmh",
                        "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds",
                        "weatherCategory", "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds"),
                ((Map<String, Object>) JsonPath.read(document,
                        "$.components.schemas.FlightResponse.properties")).keySet());
        Map<String, Object> countRequest = JsonPath.read(document,
                "$.components.schemas.FlightRequest.properties.takeoffLandingCount");
        assertEquals(1, countRequest.get("minimum"));
        assertEquals(2147483647, countRequest.get("maximum"));
        assertEquals(1, countRequest.get("default"));
        assertFalse(((List<?>) JsonPath.read(document,
                "$.components.schemas.FlightRequest.required")).contains("takeoffLandingCount"));
        Map<String, Object> countResponse = JsonPath.read(document,
                "$.components.schemas.FlightResponse.properties.takeoffLandingCount");
        assertEquals(1, countResponse.get("minimum"));
        assertEquals(2147483647, countResponse.get("maximum"));
        assertTrue(((List<?>) JsonPath.read(document,
                "$.components.schemas.FlightResponse.required")).contains("takeoffLandingCount"));
        assertOperationResponses(document, "$.paths['/api/pilots'].get",
                Set.of("200", "400", "401"));
        assertOperationResponses(document, "$.paths['/api/flights/{id}'].put",
                Set.of("200", "400", "401", "403", "404", "409"));
        assertOperationResponses(document, "$.paths['/api/flights/{id}'].delete",
                Set.of("204", "400", "401", "403", "404"));
        assertEquals("Delete a single flight",
                JsonPath.read(document, "$.paths['/api/flights/{id}'].delete.summary"));
        String deleteDescription = JsonPath.read(document, "$.paths['/api/flights/{id}'].delete.description");
        assertTrue(deleteDescription.contains("ADMIN"));
        assertTrue(deleteDescription.contains("PILOT"));
        assertTrue(deleteDescription.contains("actual pilot"));
        assertTrue(deleteDescription.contains("comments and audits are retained"));
        assertTrue(deleteDescription.contains("stable historical target"));
        assertTrue(deleteDescription.contains("FLIGHT_DELETED"));
        Map<String, Object> noContentResponse = JsonPath.read(document,
                "$.paths['/api/flights/{id}'].delete.responses['204']");
        assertFalse(noContentResponse.containsKey("content"), "delete 204 has no response body");
    }

    @Test
    void weatherBackfillOpenApiDocumentsExactOperationsAndSchemas() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String previewPath = "$.paths['/api/flights/weather-backfill/preview'].get";
        String applyPath = "$.paths['/api/flights/weather-backfill'].post";
        assertOperationMetadata(document, "/api/flights/weather-backfill/preview", "get", "Flights",
                "Preview missing flight weather values", "previewFlightWeatherBackfill");
        assertOperationMetadata(document, "/api/flights/weather-backfill", "post", "Flights",
                "Fill missing flight weather values", "applyFlightWeatherBackfill");
        assertEquals("Returns the number of flights with at least one missing weather or wind measurement field. "
                + "ADMIN only; reads no request body and writes no row, audit entry, or token.",
                JsonPath.read(document, previewPath + ".description"));
        assertEquals("Fills only null weather and wind measurement fields on eligible flights from GeoSphere "
                + "Austria suggestions. ADMIN only; existing non-null values, the free-text weather field, and all "
                + "other flight fields stay unchanged. Stops without further provider calls when a provider rate "
                + "limit response is received and reports partial counts.",
                JsonPath.read(document, applyPath + ".description"));
        assertOperationResponses(document, previewPath, Set.of("200", "400", "401", "403"));
        assertOperationResponses(document, applyPath, Set.of("200", "400", "401", "403"));
        assertEquals("#/components/schemas/FlightWeatherBackfillPreviewResponse",
                JsonPath.read(document, previewPath
                        + ".responses['200'].content['application/json'].schema['$ref']"));
        assertEquals("#/components/schemas/FlightWeatherBackfillResponse",
                JsonPath.read(document, applyPath
                        + ".responses['200'].content['application/json'].schema['$ref']"));
        for (String operationPath : List.of(previewPath, applyPath)) {
            Map<String, Object> operation = JsonPath.read(document, operationPath);
            assertFalse(operation.containsKey("requestBody"), operationPath + " documents no request body");
            assertFalse(operation.containsKey("parameters"), operationPath + " documents no parameters");
        }

        Map<String, Object> schemas = JsonPath.read(document, "$.components.schemas");
        Map<String, Object> preview = (Map<String, Object>) schemas.get("FlightWeatherBackfillPreviewResponse");
        Map<String, Object> previewProperties = (Map<String, Object>) preview.get("properties");
        assertEquals(Set.of("eligibleFlightCount"), previewProperties.keySet());
        assertEquals(Set.of("eligibleFlightCount"), Set.copyOf((List<?>) preview.get("required")));
        assertLongField(previewProperties.get("eligibleFlightCount"),
                "Number of flights with at least one missing weather or wind measurement field at the time of the "
                        + "request.");

        Map<String, Object> apply = (Map<String, Object>) schemas.get("FlightWeatherBackfillResponse");
        Map<String, Object> applyProperties = (Map<String, Object>) apply.get("properties");
        Set<String> applyNames = Set.of("candidateCount", "attemptedCount", "updatedCount", "skippedCount",
                "rateLimited");
        assertEquals(applyNames, applyProperties.keySet());
        assertEquals(applyNames, Set.copyOf((List<?>) apply.get("required")));
        assertLongField(applyProperties.get("candidateCount"),
                "Number of eligible flights selected when the run started.");
        assertLongField(applyProperties.get("attemptedCount"),
                "Number of flights for which a weather suggestion request was started.");
        assertLongField(applyProperties.get("updatedCount"),
                "Number of flights where at least one missing weather or wind measurement field was filled.");
        assertLongField(applyProperties.get("skippedCount"),
                "Number of attempted flights left unchanged because no usable suggestion value was available.");
        Map<String, Object> rateLimited = (Map<String, Object>) applyProperties.get("rateLimited");
        assertEquals("boolean", rateLimited.get("type"));
        assertFalse(rateLimited.containsKey("format"));
        assertFalse(rateLimited.containsKey("minimum"));
        assertEquals("True when the provider rate limit stopped the run before all candidates were attempted.",
                rateLimited.get("description"));
    }

    private void assertLongField(Object value, String description) {
        assertTrue(value instanceof Map<?, ?>, "field must be an object schema");
        Map<?, ?> property = (Map<?, ?>) value;
        assertEquals("integer", property.get("type"));
        assertEquals("int64", property.get("format"));
        assertEquals(0, ((Number) property.get("minimum")).intValue());
        assertFalse(property.containsKey("maximum"));
        assertFalse(property.containsKey("nullable"));
        assertEquals(description, property.get("description"));
    }

    @Test
    void airfieldMetadataOpenApiSchemasMatchPublicRequestAndResponse() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Object> request = JsonPath.read(document, "$.components.schemas.AirfieldRequest");
        Map<String, Object> response = JsonPath.read(document, "$.components.schemas.AirfieldResponse");
        Map<String, Object> requestProperties = JsonPath.read(document,
                "$.components.schemas.AirfieldRequest.properties");
        Map<String, Object> responseProperties = JsonPath.read(document,
                "$.components.schemas.AirfieldResponse.properties");
        assertEquals(Set.of("name", "latitude", "longitude", "elevationMeters", "types", "websiteUrl", "madbId",
                        "ownerPilotId", "visibility"),
                requestProperties.keySet());
        assertEquals(Set.of("id", "name", "latitude", "longitude", "elevationMeters", "types",
                        "websiteUrl", "madbId", "ownerPilotId", "visibility", "canEdit", "aeroclub",
                        "flightCount", "lastFlightDate"),
                responseProperties.keySet());
        assertEquals(Set.of("name", "latitude", "longitude"),
                Set.copyOf((List<?>) request.get("required")));
        assertEquals(responseProperties.keySet(), Set.copyOf((List<?>) response.get("required")));
        for (String field : List.of("elevationMeters", "types", "websiteUrl", "madbId")) {
            assertFalse(((List<?>) request.get("required")).contains(field), field + " request remains optional");
            assertNullableSchema((Map<String, Object>) requestProperties.get(field), "AirfieldRequest." + field);
        }
        for (String field : List.of("elevationMeters", "websiteUrl", "madbId", "lastFlightDate")) {
            assertNullableSchema((Map<String, Object>) responseProperties.get(field), "AirfieldResponse." + field);
        }
        Map<String, Object> requestMadbId = (Map<String, Object>) requestProperties.get("madbId");
        Map<String, Object> responseMadbId = (Map<String, Object>) responseProperties.get("madbId");
        String madbRequestPattern = (String) requestMadbId.get("pattern");
        String madbResponsePattern = (String) responseMadbId.get("pattern");
        assertNotNull(madbRequestPattern);
        assertNotNull(madbResponsePattern);
        assertFalse(requestMadbId.containsKey("format"));
        assertFalse(responseMadbId.containsKey("format"));
        assertTrue(((String) requestMadbId.get("description")).contains("surrounding-whitespace trim"));
        assertTrue(((String) requestMadbId.get("description")).contains("blank means clear"));
        assertTrue(((String) requestMadbId.get("description")).contains("ASCII two-letter country code"));
        assertTrue(((String) responseMadbId.get("description")).contains("Trimmed nonblank"));
        assertTrue(((String) responseMadbId.get("description")).contains("two-letter country-code"));
        Pattern requestMadbPattern = Pattern.compile(madbRequestPattern);
        for (String accepted : List.of("", "  ", "4238", " \tAT4238 \n", "DE4238",
                " https://ma-db.com/airfield/4238 ")) {
            assertTrue(requestMadbPattern.matcher(accepted).matches(),
                    "The optional request pattern must accept a trimmed form or blank: " + accepted);
        }
        for (String rejected : List.of(".", "..", "arbitrary text",
                "https://ma-db.com/airfield/not-decimal")) {
            assertFalse(requestMadbPattern.matcher(rejected).matches(),
                    "The request pattern must reject invalid MADB values: " + rejected);
        }
        Pattern responseMadbPattern = Pattern.compile(madbResponsePattern);
        for (String accepted : List.of("4238", "AT4238", "DE4238", "https://ma-db.com/airfield/4238")) {
            assertTrue(responseMadbPattern.matcher(accepted).matches(),
                    "The response pattern must accept a trimmed nonblank form: " + accepted);
        }
        for (String padded : List.of(" 4238 ", "\tAT4238", "https://ma-db.com/airfield/4238 ")) {
            assertFalse(responseMadbPattern.matcher(padded).matches(),
                    "The response pattern must reject padded values: " + padded);
        }
        assertFalse(responseMadbPattern.matcher("").matches(),
                "The response pattern represents only trimmed nonblank values.");
        assertEquals(200, ((Number) requestMadbId.get("maxLength")).intValue());
        assertEquals(200, ((Number) responseMadbId.get("maxLength")).intValue());
        Map<String, Object> requestTypes = (Map<String, Object>) requestProperties.get("types");
        assertEquals(Boolean.TRUE, requestTypes.get("uniqueItems"));
        assertEquals(List.of("array", "null"), requestTypes.get("type"));
        assertEquals("string", ((Map<String, Object>) requestTypes.get("items")).get("type"));
        assertEquals(Set.of("CONVENTIONAL", "SLOPE_SOARING", "WATER_FLYING", "HELIPAD", "INDOOR", "OTHER"),
                Set.copyOf((List<?>) ((Map<String, Object>) requestTypes.get("items")).get("enum")));
        Map<String, Object> elevation = (Map<String, Object>) requestProperties.get("elevationMeters");
        assertEquals(-100000, ((Number) elevation.get("minimum")).intValue());
        assertEquals(100000, ((Number) elevation.get("maximum")).intValue());
        Map<String, Object> website = (Map<String, Object>) requestProperties.get("websiteUrl");
        assertEquals("uri", website.get("format"));
        assertEquals(2048, ((Number) website.get("maxLength")).intValue());
        String websiteRule = (String) website.get("description");
        assertTrue(websiteRule.contains("domain-name host") && websiteRule.contains("IPv4 and IPv6 hosts are rejected"),
                "the request description states the domain-name rule");
        assertTrue(websiteRule.contains("blank or null value clears"), "the description states that blank clears");
        assertTrue(websiteRule.contains("omission on update keeps the stored value"),
                "the description states that update omission keeps the stored value");
        Map<String, Object> recordWebsite = JsonPath.read(document,
                "$.components.schemas.AirfieldRecord.properties.websiteUrl");
        assertEquals("uri", recordWebsite.get("format"));
        assertEquals(2048, ((Number) recordWebsite.get("maxLength")).intValue());
        assertEquals(List.of("string", "null"), recordWebsite.get("type"));
        String importRule = (String) recordWebsite.get("description");
        assertTrue(importRule.contains("Import rejects IPv4 and IPv6 hosts") && importRule.contains("Exports contain "
                + "the stored value unchanged"), "the backup description states the import rule and export behavior");
        Map<String, Object> responseWebsite = (Map<String, Object>) responseProperties.get("websiteUrl");
        assertFalse(responseWebsite.containsKey("description"), "the response website is unchanged");
        Map<String, Object> responseTypes = (Map<String, Object>) responseProperties.get("types");
        assertEquals("array", responseTypes.get("type"));
        assertFalse(responseTypes.containsKey("nullable"));
    }

    @Test
    void flightContextSchemasExposeExactTypesLimitsAndDescriptions() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Map<String, Object>> schemas = JsonPath.read(document, "$.components.schemas");
        List<String> contextFields = List.of("purpose", "weather", "temperatureCelsius", "windSpeedKmh",
                "windGustKmh", "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds",
                "weatherCategory", "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds");
        assertEquals(Set.of("pilotId", "airfieldId", "modelId", "batteryIds", "takeoffAt", "durationSeconds"),
                Set.copyOf((List<?>) schemas.get("FlightRequest").get("required")));
        for (String field : contextFields) {
            assertFalse(((List<?>) schemas.get("FlightRequest").get("required")).contains(field),
                    "FlightRequest." + field + " remains optional");
            assertTrue(((List<?>) schemas.get("FlightResponse").get("required")).contains(field),
                    "FlightResponse." + field + " is always present");
            assertTrue(((List<?>) schemas.get("FlightRecord").get("required")).contains(field),
                    "FlightRecord." + field + " is always present");
        }
        for (String schemaName : List.of("FlightRequest", "FlightResponse", "FlightRecord")) {
            Map<String, Object> properties = JsonPath.read(document,
                    "$.components.schemas." + schemaName + ".properties");
            assertGeneratedType(properties, schemaName, "purpose", List.of("string", "null"));
            assertEquals(java.util.Arrays.asList("TRAINING", "COMPETITION", "TEST", "OTHER", null),
                    ((Map<?, ?>) properties.get("purpose")).get("enum"), schemaName + ".purpose enum");
            assertContainsDescription(properties, schemaName, "purpose", "TRAINING", "COMPETITION", "TEST",
                    "OTHER", "Omission or null", "clears");
            assertGeneratedType(properties, schemaName, "weather", List.of("string", "null"));
            assertEquals(200, ((Number) ((Map<?, ?>) properties.get("weather")).get("maxLength")).intValue());
            assertContainsDescription(properties, schemaName, "weather", "trimmed", "200", "blank becomes null",
                    "Omission or null", "clears");
            assertGeneratedType(properties, schemaName, "temperatureCelsius", List.of("number", "null"));
            assertNumberBound(properties, schemaName, "temperatureCelsius", "minimum", -100);
            assertNumberBound(properties, schemaName, "temperatureCelsius", "maximum", 100);
            assertContainsDescription(properties, schemaName, "temperatureCelsius", "degrees Celsius", "-100",
                    "100", "exact decimal", "numeric strings", "Omission or null", "clears");
            for (String field : List.of("windSpeedKmh", "windGustKmh")) {
                assertGeneratedType(properties, schemaName, field, List.of("number", "null"));
                assertNumberBound(properties, schemaName, field, "minimum", 0);
                assertFalse(((Map<?, ?>) properties.get(field)).containsKey("maximum"), schemaName + "." + field);
                assertContainsDescription(properties, schemaName, field, "km/h", "at least 0", "no maximum",
                        "exact decimal", "numeric strings");
            }
            assertGeneratedType(properties, schemaName, "windDirectionDegrees", List.of("integer", "null"));
            assertEquals("int32", ((Map<?, ?>) properties.get("windDirectionDegrees")).get("format"));
            assertNumberBound(properties, schemaName, "windDirectionDegrees", "minimum", 0);
            assertNumberBound(properties, schemaName, "windDirectionDegrees", "maximum", 359);
            assertContainsDescription(properties, schemaName, "windDirectionDegrees", "degrees", "0", "359",
                    "JSON integer", "fractional");
            assertGeneratedType(properties, schemaName, "airPressureHpa", List.of("number", "null"));
            assertNumberBound(properties, schemaName, "airPressureHpa", "minimum", 0);
            assertNumberBound(properties, schemaName, "airPressureHpa", "maximum", 1500);
            assertContainsDescription(properties, schemaName, "airPressureHpa", "hPa", "0", "1500",
                    "exact decimal", "numeric strings", "Omission or null", "clears");
            assertGeneratedType(properties, schemaName, "humidityPercent", List.of("number", "null"));
            assertNumberBound(properties, schemaName, "humidityPercent", "minimum", 0);
            assertNumberBound(properties, schemaName, "humidityPercent", "maximum", 100);
            assertContainsDescription(properties, schemaName, "humidityPercent", "percent", "0", "100",
                    "exact decimal", "numeric strings", "Omission or null", "clears");
            assertGeneratedType(properties, schemaName, "sunDurationSeconds", List.of("integer", "null"));
            assertEquals("int32", ((Map<?, ?>) properties.get("sunDurationSeconds")).get("format"));
            assertNumberBound(properties, schemaName, "sunDurationSeconds", "minimum", 0);
            assertNumberBound(properties, schemaName, "sunDurationSeconds", "maximum", 600);
            assertContainsDescription(properties, schemaName, "sunDurationSeconds", "whole seconds", "0", "600",
                    "JSON integer", "fractional", "Omission or null", "clears");
            assertGeneratedType(properties, schemaName, "weatherCategory", List.of("string", "null"));
            assertEquals(java.util.Arrays.asList("SUNNY", "CLOUDY", "VERY_CLOUDY", "FOG", null),
                    ((Map<?, ?>) properties.get("weatherCategory")).get("enum"),
                    schemaName + ".weatherCategory enum");
            assertContainsDescription(properties, schemaName, "weatherCategory", "SUNNY", "CLOUDY",
                    "VERY_CLOUDY", "FOG", "Omission or null", "clears");
            assertFalse(((Map<?, ?>) properties.get("weatherCategory")).containsKey("format"),
                    schemaName + ".weatherCategory format");
            for (String field : List.of("energyUsedWh", "fuelUsedMl")) {
                assertGeneratedType(properties, schemaName, field, List.of("number", "null"));
                assertNumberBound(properties, schemaName, field, "exclusiveMinimum", 0);
                assertFalse(((Map<?, ?>) properties.get(field)).containsKey("minimum"), schemaName + "." + field);
                assertFalse(((Map<?, ?>) properties.get(field)).containsKey("maximum"), schemaName + "." + field);
                assertContainsDescription(properties, schemaName, field, "strictly greater than 0", "no maximum",
                        "exact decimal", "numeric strings");
            }
            assertContainsDescription(properties, schemaName, "energyUsedWh", "watt-hours");
            assertContainsDescription(properties, schemaName, "fuelUsedMl", "millilitres");
            assertGeneratedType(properties, schemaName, "motorRunTimeSeconds", List.of("integer", "null"));
            assertEquals("int32", ((Map<?, ?>) properties.get("motorRunTimeSeconds")).get("format"));
            assertNumberBound(properties, schemaName, "motorRunTimeSeconds", "minimum", 1);
            assertNumberBound(properties, schemaName, "motorRunTimeSeconds", "maximum", 2147483647);
            assertContainsDescription(properties, schemaName, "motorRunTimeSeconds", "whole seconds", "1",
                    "2147483647", "JSON integer", "must not be greater than durationSeconds");
        }
    }

    @Test
    void weatherSuggestionResponseOpenApiExposesWeatherCategoryContract() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Map<String, Object>> schemas = JsonPath.read(document, "$.components.schemas");
        Map<String, Object> schema = schemas.get("WeatherSuggestionResponse");
        Set<String> expectedProperties = Set.of("available", "stationName", "observedAt",
                "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "airPressureHpa",
                "humidityPercent", "sunDurationSeconds", "weatherCategory", "weatherCategoryStationName",
                "weatherCategoryObservedAt");
        assertEquals(expectedProperties, ((Map<String, Object>) schema.get("properties")).keySet());
        assertEquals(expectedProperties, Set.copyOf((List<?>) schema.get("required")));
        Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
        assertGeneratedType(properties, "WeatherSuggestionResponse", "weatherCategory",
                List.of("string", "null"));
        assertEquals(java.util.Arrays.asList("SUNNY", "CLOUDY", "VERY_CLOUDY", "FOG", null),
                ((Map<?, ?>) properties.get("weatherCategory")).get("enum"),
                "WeatherSuggestionResponse.weatherCategory enum");
        assertContainsDescription(properties, "WeatherSuggestionResponse", "weatherCategory", "FOG", "40", "49",
                "VV", "1000", "SUNNY", "CLOUDY", "VERY_CLOUDY", "null");
        assertGeneratedType(properties, "WeatherSuggestionResponse", "weatherCategoryStationName",
                List.of("string", "null"));
        assertContainsDescription(properties, "WeatherSuggestionResponse", "weatherCategoryStationName",
                "SYNOP", "null when weatherCategory is null");
        assertGeneratedType(properties, "WeatherSuggestionResponse", "weatherCategoryObservedAt",
                List.of("string", "null"));
        assertEquals("date-time",
                ((Map<?, ?>) properties.get("weatherCategoryObservedAt")).get("format"));
        assertContainsDescription(properties, "WeatherSuggestionResponse", "weatherCategoryObservedAt",
                "SYNOP", "null when weatherCategory is null");
        assertEquals("True when at least one nearby active station provided a usable weather measurement or "
                        + "weather category; false when no suggestion is available, in which case every other "
                        + "property is null.",
                ((Map<?, ?>) properties.get("available")).get("description"));
    }

    @Test
    void airfieldConditionsOpenApiExposesExactOperationAndSchemas() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Object> operation = JsonPath.read(document,
                "$.paths['/api/weather/airfield-conditions'].get");
        assertEquals("getAirfieldConditions", operation.get("operationId"));
        assertEquals(List.of("Weather"), operation.get("tags"));
        assertEquals("Show current airfield conditions and a 12-hour forecast", operation.get("summary"));
        assertContainsDescriptionValue(String.valueOf(operation.get("description")), "nwp-v2-1h-1km",
                "latest available 10-minute observation at or before the current time",
                "latest available hourly observation at or before the current time", "never change the status");
        Map<String, Object> responses = (Map<String, Object>) operation.get("responses");
        assertEquals(Set.of("200", "400", "401", "404"), responses.keySet());
        assertEquals("#/components/schemas/AirfieldConditionsResponse",
                JsonPath.read(document, "$.paths['/api/weather/airfield-conditions'].get.responses['200']"
                        + ".content['application/json'].schema['$ref']"));
        for (String status : List.of("400", "401", "404")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    JsonPath.read(document, "$.paths['/api/weather/airfield-conditions'].get.responses['"
                            + status + "'].content['application/json'].schema['$ref']"), status);
        }
        Map<String, Map<String, Object>> schemas = JsonPath.read(document, "$.components.schemas");
        Map<String, Object> conditions = schemas.get("AirfieldConditionsResponse");
        Set<String> conditionProperties = Set.of("available", "timezone", "stationName", "observedAt",
                "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees", "airPressureHpa",
                "humidityPercent", "sunDurationSeconds", "weatherCategory", "weatherCategoryStationName",
                "weatherCategoryObservedAt", "forecast");
        assertEquals(conditionProperties, ((Map<String, Object>) conditions.get("properties")).keySet());
        assertEquals(conditionProperties, Set.copyOf((List<?>) conditions.get("required")));
        Map<String, Object> properties = (Map<String, Object>) conditions.get("properties");
        assertGeneratedType(properties, "AirfieldConditionsResponse", "stationName", List.of("string", "null"));
        assertGeneratedType(properties, "AirfieldConditionsResponse", "observedAt", List.of("string", "null"));
        assertEquals("date-time", ((Map<?, ?>) properties.get("observedAt")).get("format"));
        assertGeneratedType(properties, "AirfieldConditionsResponse", "temperatureCelsius",
                List.of("number", "null"));
        assertGeneratedType(properties, "AirfieldConditionsResponse", "windSpeedKmh", List.of("number", "null"));
        assertGeneratedType(properties, "AirfieldConditionsResponse", "windGustKmh", List.of("number", "null"));
        assertGeneratedType(properties, "AirfieldConditionsResponse", "windDirectionDegrees",
                List.of("integer", "null"));
        assertEquals("int32", ((Map<?, ?>) properties.get("windDirectionDegrees")).get("format"));
        assertGeneratedType(properties, "AirfieldConditionsResponse", "airPressureHpa",
                List.of("number", "null"));
        assertGeneratedType(properties, "AirfieldConditionsResponse", "humidityPercent",
                List.of("number", "null"));
        assertGeneratedType(properties, "AirfieldConditionsResponse", "sunDurationSeconds",
                List.of("integer", "null"));
        assertEquals("int32", ((Map<?, ?>) properties.get("sunDurationSeconds")).get("format"));
        assertGeneratedType(properties, "AirfieldConditionsResponse", "weatherCategory",
                List.of("string", "null"));
        assertEquals(java.util.Arrays.asList("SUNNY", "CLOUDY", "VERY_CLOUDY", "FOG", null),
                ((Map<?, ?>) properties.get("weatherCategory")).get("enum"),
                "AirfieldConditionsResponse.weatherCategory enum");
        assertGeneratedType(properties, "AirfieldConditionsResponse", "weatherCategoryStationName",
                List.of("string", "null"));
        assertGeneratedType(properties, "AirfieldConditionsResponse", "weatherCategoryObservedAt",
                List.of("string", "null"));
        assertEquals("date-time", ((Map<?, ?>) properties.get("weatherCategoryObservedAt")).get("format"));
        assertEquals("boolean", ((Map<?, ?>) properties.get("available")).get("type"));
        assertEquals("string", ((Map<?, ?>) properties.get("timezone")).get("type"));
        Map<?, ?> forecast = (Map<?, ?>) properties.get("forecast");
        assertEquals("array", forecast.get("type"));
        assertEquals("#/components/schemas/AirfieldForecastEntryResponse",
                ((Map<?, ?>) forecast.get("items")).get("$ref"));
        assertContainsDescription(properties, "AirfieldConditionsResponse", "forecast", "12", "ascending",
                "empty array");

        Map<String, Object> entry = schemas.get("AirfieldForecastEntryResponse");
        Set<String> entryProperties = Set.of("forecastAt", "temperatureCelsius", "windSpeedKmh", "windGustKmh",
                "windDirectionDegrees", "weatherCategory", "precipitationMm");
        assertEquals(entryProperties, ((Map<String, Object>) entry.get("properties")).keySet());
        assertEquals(entryProperties, Set.copyOf((List<?>) entry.get("required")));
        Map<String, Object> entryValues = (Map<String, Object>) entry.get("properties");
        assertGeneratedType(entryValues, "AirfieldForecastEntryResponse", "weatherCategory",
                List.of("string", "null"));
        assertEquals(java.util.Arrays.asList("SUNNY", "CLOUDY", "VERY_CLOUDY", "FOG", null),
                ((Map<?, ?>) entryValues.get("weatherCategory")).get("enum"),
                "AirfieldForecastEntryResponse.weatherCategory enum");
        assertGeneratedType(entryValues, "AirfieldForecastEntryResponse", "windDirectionDegrees",
                List.of("integer", "null"));
        assertEquals("int32", ((Map<?, ?>) entryValues.get("windDirectionDegrees")).get("format"));
        assertGeneratedType(entryValues, "AirfieldForecastEntryResponse", "precipitationMm",
                List.of("number", "null"));
        assertEquals("string", ((Map<?, ?>) entryValues.get("forecastAt")).get("type"));
        assertEquals("date-time", ((Map<?, ?>) entryValues.get("forecastAt")).get("format"));
        assertContainsDescription(entryValues, "AirfieldForecastEntryResponse", "weatherCategory", "tcc",
                "SUNNY", "CLOUDY", "VERY_CLOUDY", "FOG is not derived");
        assertContainsDescription(entryValues, "AirfieldForecastEntryResponse", "windDirectionDegrees",
                "10u", "10v", "both are zero");
    }

    private void assertContainsDescriptionValue(String value, String... tokens) {
        for (String token : tokens) {
            assertTrue(value.contains(token), "description names " + token);
        }
    }

    private void assertGeneratedType(Map<String, Object> properties, String schemaName, String field,
            List<String> expectedType) {
        Map<?, ?> property = (Map<?, ?>) properties.get(field);
        Object type = property.get("type");
        assertTrue(type instanceof List<?>, schemaName + "." + field + " type array");
        assertEquals(expectedType, ((List<?>) type).stream().map(item -> item == null ? null : item.toString())
                .toList(), schemaName + "." + field + " type");
    }

    private void assertNumberBound(Map<String, Object> properties, String schemaName, String field,
            String bound, int expected) {
        Map<?, ?> property = (Map<?, ?>) properties.get(field);
        assertTrue(property.get(bound) instanceof Number, schemaName + "." + field + " " + bound);
        assertEquals(expected, ((Number) property.get(bound)).intValue(), schemaName + "." + field + " " + bound);
    }

    private void assertContainsDescription(Map<String, Object> properties, String schemaName, String field,
            String... tokens) {
        String description = String.valueOf(((Map<?, ?>) properties.get(field)).get("description"));
        for (String token : tokens) {
            assertTrue(description.contains(token), schemaName + "." + field + " description names " + token);
        }
    }

    @Test
    void flightWritesRoundTakeoffTimeBeforeOverlapChecksAndPersistIt() throws Exception {
        String admin = loginAdmin();
        long pilotId = createBoundaryResource("/api/pilots", admin, Map.of("name", "Precision Pilot"));
        long modelId = createBoundaryResource("/api/models", admin,
                Map.of("pilotId", pilotId, "name", "Precision Model", "status", "READY", "type", "PLANE"));
        long airfieldId = createBoundaryResource("/api/airfields", admin,
                Map.of("name", "Precision Field", "latitude", 0, "longitude", 0));
        Map<String, Object> body = new LinkedHashMap<>(flightBody(pilotId, airfieldId, modelId, List.of(), "Precision"));
        body.put("durationSeconds", 60);
        body.put("takeoffAt", "2035-04-01T10:00:00.123456499Z");
        String created = mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.takeoffAt").value("2035-04-01T10:00:00.123456Z"))
                .andReturn().getResponse().getContentAsString();
        long flightId = id(created);
        assertEquals("2035-04-01T10:00:00.123456Z", JsonPath.read(readFlight(admin, flightId), "$.takeoffAt"));

        body.put("takeoffAt", "2035-04-01T10:00:00.123456500Z");
        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), admin).content(json(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.takeoffAt").value("2035-04-01T10:00:00.123457Z"));
        assertEquals("2035-04-01T10:00:00.123457Z", JsonPath.read(readFlight(admin, flightId), "$.takeoffAt"));

        body.put("takeoffAt", "2035-04-01T10:01:00.123456400Z");
        mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(body)))
                .andExpect(status().isConflict());
        body.put("takeoffAt", "2035-04-01T10:01:00.123456700Z");
        mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.takeoffAt").value("2035-04-01T10:01:00.123457Z"));

        body.put("takeoffAt", "1969-12-31T23:59:59.999999500Z");
        String beforeEpoch = mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.takeoffAt").value("1970-01-01T00:00:00Z"))
                .andReturn().getResponse().getContentAsString();
        assertEquals("1970-01-01T00:00:00Z", JsonPath.read(readFlight(admin, id(beforeEpoch)), "$.takeoffAt"));
    }

    @Test
    void flightCountCreateCorrectionDefaultsValidateAndPersistAtomically() throws Exception {
        String admin = loginAdmin();
        long pilotId = createBoundaryResource("/api/pilots", admin, Map.of("name", "Cycle Count Pilot"));
        long modelId = createBoundaryResource("/api/models", admin,
                Map.of("pilotId", pilotId, "name", "Cycle Count Model", "status", "READY", "type", "PLANE"));
        long airfieldId = createBoundaryResource("/api/airfields", admin,
                Map.of("name", "Cycle Count Field", "latitude", 0, "longitude", 0));
        Map<String, Object> base = new LinkedHashMap<>(
                flightBody(pilotId, airfieldId, modelId, List.of(), "Count test"));
        base.put("takeoffAt", "2035-01-01T10:00:00Z");

        String omitted = mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(base)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.takeoffLandingCount").value(1))
                .andReturn().getResponse().getContentAsString();
        long omittedId = id(omitted);
        Map<String, Object> nullable = new LinkedHashMap<>(base);
        nullable.put("takeoffAt", "2035-01-01T11:00:00Z");
        nullable.put("takeoffLandingCount", null);
        String nullDefault = mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(nullable)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.takeoffLandingCount").value(1))
                .andReturn().getResponse().getContentAsString();
        long nullId = id(nullDefault);
        mockMvc.perform(authenticated(put("/api/flights/{id}", omittedId), admin).content(json(base)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.takeoffLandingCount").value(1));
        mockMvc.perform(authenticated(put("/api/flights/{id}", nullId), admin).content(json(nullable)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.takeoffLandingCount").value(1));
        Map<String, Object> explicit = new LinkedHashMap<>(base);
        explicit.put("takeoffAt", "2035-01-01T12:00:00Z");
        explicit.put("takeoffLandingCount", 17);
        String created = mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(explicit)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.takeoffLandingCount").value(17))
                .andReturn().getResponse().getContentAsString();
        long flightId = id(created);
        assertEquals(17, ((Number) JsonPath.read(readFlight(admin, flightId), "$.takeoffLandingCount")).intValue());
        String listedFlights = mockMvc.perform(authenticated(get("/api/flights?size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> flightContent = JsonPath.read(listedFlights, "$.content");
        assertEquals(17, flightContent.stream().filter(flight -> flightId == ((Number) flight.get("id")).longValue())
                .map(flight -> ((Number) flight.get("takeoffLandingCount")).intValue()).findFirst().orElseThrow());

        List<Map<String, Object>> auditBeforeCountCorrection = readFlightAuditEntries(admin, flightId);
        Map<String, Object> correction = new LinkedHashMap<>(explicit);
        correction.put("takeoffLandingCount", 23);
        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), admin).content(json(correction)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(flightId))
                .andExpect(jsonPath("$.takeoffLandingCount").value(23));
        assertEquals(23, ((Number) JsonPath.read(readFlight(admin, flightId), "$.takeoffLandingCount")).intValue());
        assertEquals(23, jdbcTemplate.queryForObject(
                "select takeoff_landing_count from flights where id = ?", Integer.class, flightId));

        List<Map<String, Object>> createAudit = readFlightAuditEntries(admin, flightId);
        assertEquals(auditBeforeCountCorrection.size() + 1, createAudit.size());
        assertNewFlightCorrectionAudit(auditBeforeCountCorrection, admin, flightId, "test-admin");
        long flightRowsBeforeInvalid = jdbcTemplate.queryForObject("select count(*) from flights", Long.class);
        long auditRowsBeforeInvalid = jdbcTemplate.queryForObject("select count(*) from audit_entries", Long.class);
        for (Object invalid : List.of(0, -1, 1.5, 2147483648L, "2")) {
            Map<String, Object> invalidCreate = new LinkedHashMap<>(base);
            invalidCreate.put("takeoffLandingCount", invalid);
            mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(invalidCreate)))
                    .andExpect(result -> assertEquals(400, result.getResponse().getStatus(),
                            "invalid count supplied at create: " + invalid));
            assertEquals(flightRowsBeforeInvalid,
                    jdbcTemplate.queryForObject("select count(*) from flights", Long.class));
            assertEquals(auditRowsBeforeInvalid,
                    jdbcTemplate.queryForObject("select count(*) from audit_entries", Long.class));

            Map<String, Object> invalidCorrection = new LinkedHashMap<>(correction);
            invalidCorrection.put("takeoffLandingCount", invalid);
            mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), admin).content(json(invalidCorrection)))
                    .andExpect(result -> assertEquals(400, result.getResponse().getStatus(),
                            "invalid count supplied at correction: " + invalid));
            assertEquals(23, jdbcTemplate.queryForObject(
                    "select takeoff_landing_count from flights where id = ?", Integer.class, flightId));
            assertEquals(createAudit, readFlightAuditEntries(admin, flightId));
        }
        assertEquals(1, ((Number) JsonPath.read(readFlight(admin, nullId), "$.takeoffLandingCount")).intValue());
    }

        @Test
        void sameModelHalfOpenIntervalsRejectWritesWithoutChangingFlightsOrAudits() throws Exception {
            String admin = loginAdmin();
            long firstPilot = createBoundaryResource("/api/pilots", admin, Map.of("name", "Overlap Pilot One"));
            long secondPilot = createBoundaryResource("/api/pilots", admin, Map.of("name", "Overlap Pilot Two"));
            long sharedModel = createBoundaryResource("/api/models", admin, Map.of("pilotId", firstPilot,
                    "name", "Overlap Shared Model", "status", "READY", "type", "PLANE"));
            mockMvc.perform(authenticated(post("/api/models/{id}/pilots", sharedModel), admin)
                            .content(json(Map.of("pilotId", secondPilot))))
                    .andExpect(status().isOk());
            long differentModel = createBoundaryResource("/api/models", admin, Map.of("pilotId", secondPilot,
                    "name", "Overlap Different Model", "status", "READY", "type", "PLANE"));
            long firstField = createBoundaryResource("/api/airfields", admin,
                    Map.of("name", "Overlap Field One", "latitude", 0, "longitude", 0));
            long secondField = createBoundaryResource("/api/airfields", admin,
                    Map.of("name", "Overlap Field Two", "latitude", 1, "longitude", 1));
            Instant start = Instant.parse("2035-02-01T10:00:00Z");
            Map<String, Object> initial = overlapFlightBody(firstPilot, firstField, sharedModel, start, 60,
                    "overlap baseline");
            String created = mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(initial)))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            long firstFlight = id(created);
            String beforeFlight = readFlight(admin, firstFlight);
            List<Map<String, Object>> beforeAudit = readFlightAuditEntries(admin, firstFlight);
            long flightsBeforeRejectedCreate = jdbcTemplate.queryForObject("select count(*) from flights", Long.class);
            long auditsBeforeRejectedCreate = jdbcTemplate.queryForObject("select count(*) from audit_entries",
                    Long.class);
            List<AuditState> fullAuditBeforeRejectedCreate = auditState();

            Map<String, Object> overlapping = overlapFlightBody(secondPilot, secondField, sharedModel,
                    start.plusSeconds(30), 60, "must be rejected");
            mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(overlapping)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.timestamp").exists())
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.error").value("Conflict"))
                    .andExpect(jsonPath("$.message").value(
                            "The aircraft model is already flying during this interval"))
                    .andExpect(jsonPath("$.fieldErrors").isEmpty());
            assertEquals(flightsBeforeRejectedCreate, jdbcTemplate.queryForObject("select count(*) from flights",
                    Long.class));
            assertEquals(auditsBeforeRejectedCreate, jdbcTemplate.queryForObject("select count(*) from audit_entries",
                    Long.class));
            assertEquals(fullAuditBeforeRejectedCreate, auditState(),
                    "Rejected create preserves the complete audit inventory");
            assertEquals(beforeAudit, readFlightAuditEntries(admin, firstFlight));
            assertEquals(beforeFlight, readFlight(admin, firstFlight));

            Map<String, Object> adjacent = overlapFlightBody(secondPilot, secondField, sharedModel,
                    start.plusSeconds(60), 60, "adjacent interval");
            String adjacentResponse = mockMvc.perform(authenticated(post("/api/flights"), admin).content(json(adjacent)))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            long adjacentFlight = id(adjacentResponse);
            mockMvc.perform(authenticated(post("/api/flights"), admin)
                            .content(json(overlapFlightBody(secondPilot, secondField, differentModel, start, 60,
                                    "different model may overlap"))))
                    .andExpect(status().isCreated());

            Map<String, Object> correction = overlapFlightBody(secondPilot, secondField, sharedModel,
                    start.plusSeconds(30), 60, "rejected correction");
            List<Map<String, Object>> adjacentAudit = readFlightAuditEntries(admin, adjacentFlight);
            long auditsBeforeCorrection = jdbcTemplate.queryForObject("select count(*) from audit_entries", Long.class);
            String completeFlightBeforeCorrection = readFlight(admin, adjacentFlight);
            List<AuditState> fullAuditBeforeCorrection = auditState();
            var correctionResult = mockMvc.perform(authenticated(put("/api/flights/{id}", adjacentFlight), admin)
                            .content(json(correction)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.error").value("Conflict"))
                    .andReturn();
            recordCorrectionResponseTrigger("409.same-model-overlap", correctionResult.getResponse().getStatus());
            assertEquals(adjacentAudit, readFlightAuditEntries(admin, adjacentFlight));
            assertEquals(auditsBeforeCorrection, jdbcTemplate.queryForObject("select count(*) from audit_entries",
                    Long.class));
            assertEquals(completeFlightBeforeCorrection, readFlight(admin, adjacentFlight),
                    "Rejected correction preserves its complete public flight record");
            assertEquals(fullAuditBeforeCorrection, auditState(),
                    "Rejected correction preserves all audits and leaves no orphan audit");

            mockMvc.perform(authenticated(put("/api/flights/{id}", firstFlight), admin).content(json(initial)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(firstFlight))
                    .andExpect(jsonPath("$.takeoffAt").value(start.toString()));
        }

        @Test
        void concurrentSameModelCreatesPersistAtMostOneOverlappingFlight() throws Exception {
            String admin = loginAdmin();
            long pilotId = createBoundaryResource("/api/pilots", admin, Map.of("name", "Concurrent Overlap Pilot"));
            long modelId = createBoundaryResource("/api/models", admin, Map.of("pilotId", pilotId,
                    "name", "Concurrent Overlap Model", "status", "READY", "type", "PLANE"));
            long fieldId = createBoundaryResource("/api/airfields", admin,
                    Map.of("name", "Concurrent Overlap Field", "latitude", 0, "longitude", 0));
            Map<String, Object> body = overlapFlightBody(pilotId, fieldId, modelId,
                    Instant.parse("2035-03-01T10:00:00Z"), 120, "concurrent request");
            List<AuditState> completeAuditBefore = auditState();
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService executor = Executors.newFixedThreadPool(2);
            try {
                Future<Integer> first = executor.submit(() -> concurrentCreate(admin, body, ready, start));
                Future<Integer> second = executor.submit(() -> concurrentCreate(admin, body, ready, start));
                assertTrue(ready.await(10, TimeUnit.SECONDS), "Both requests reach the start barrier");
                start.countDown();
                int firstStatus = first.get(30, TimeUnit.SECONDS);
                int secondStatus = second.get(30, TimeUnit.SECONDS);
                assertEquals(1, List.of(firstStatus, secondStatus).stream().filter(status -> status == 201).count());
                assertEquals(1, List.of(firstStatus, secondStatus).stream().filter(status -> status == 409).count());
            } finally {
                start.countDown();
                executor.shutdownNow();
            }
            assertEquals(1, jdbcTemplate.queryForObject("select count(*) from flights where model_id = ?",
                    Integer.class, modelId));
            assertEquals(1, jdbcTemplate.queryForObject("select count(*) from audit_entries where entity_type = 'FLIGHT' "
                    + "and entity_id in (select id from flights where model_id = ?)", Integer.class, modelId));
            assertEquals(completeAuditBefore.size() + 1, auditState().size(),
                    "Only the persisted create adds one audit; rejection adds no orphan or extra audit");
        }

        private int concurrentCreate(String token, Map<String, Object> body, CountDownLatch ready, CountDownLatch start)
                throws Exception {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent flight test start timed out");
            }
            return mockMvc.perform(authenticated(post("/api/flights"), token).content(json(body)))
                    .andReturn().getResponse().getStatus();
        }

        private Map<String, Object> overlapFlightBody(long pilotId, long airfieldId, long modelId, Instant takeoffAt,
                int duration, String event) {
            return Map.of("pilotId", pilotId, "airfieldId", airfieldId, "modelId", modelId,
                    "batteryIds", List.of(), "takeoffAt", takeoffAt.toString(), "durationSeconds", duration,
                    "event", event);
        }

    @Test
    void authenticatedPilotCanReadPilotList() throws Exception {
        String pilotToken = registerPilot("PILOT");

        mockMvc.perform(authenticated(get("/api/pilots"), pilotToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void everyProtectedOperationDocumentsForbiddenOnlyForConcreteAuthorizationRules() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Set<String> protectedOperationsExpected = Set.of(
                "GET /api/pilots", "POST /api/pilots", "GET /api/pilots/{id}", "PUT /api/pilots/{id}",
                "POST /api/pilots/{id}/managers", "DELETE /api/pilots/{id}/managers/{userId}",
                "GET /api/pilots/{id}/image", "PUT /api/pilots/{id}/image", "DELETE /api/pilots/{id}/image",
                "GET /api/models", "POST /api/models", "GET /api/models/{id}", "PUT /api/models/{id}",
                "POST /api/models/{id}/pilots", "DELETE /api/models/{id}/pilots/{pilotId}",
                "GET /api/models/{id}/image", "PUT /api/models/{id}/image", "DELETE /api/models/{id}/image",
                "PATCH /api/models/{id}/status",
                "GET /api/batteries", "POST /api/batteries", "GET /api/batteries/{id}", "PUT /api/batteries/{id}",
                "POST /api/batteries/{id}/pilots", "DELETE /api/batteries/{id}/pilots/{pilotId}",
                "GET /api/batteries/{id}/charges", "POST /api/batteries/{id}/charges",
                "POST /api/batteries/{id}/retire",
                "GET /api/battery-health",
                "GET /api/weather/suggestion",
                "GET /api/weather/airfield-conditions",
                "GET /api/flight-statistics",
                "GET /api/pilots/{id}/statistics", "GET /api/models/{id}/statistics",
                "GET /api/flight-days",
                "GET /api/search",
                "GET /api/flights", "POST /api/flights", "GET /api/flights/{id}", "PUT /api/flights/{id}",
                "DELETE /api/flights/{id}", "GET /api/flights/weather-backfill/preview",
                "GET /api/saved-views", "POST /api/saved-views", "DELETE /api/saved-views/{id}",
                "POST /api/flights/weather-backfill",
                "GET /api/airfields", "POST /api/airfields", "GET /api/airfields/{id}", "PUT /api/airfields/{id}",
                "GET /api/airfields/{id}/shares", "POST /api/airfields/{id}/shares",
                "DELETE /api/airfields/{id}/shares/{pilotId}",
                "GET /api/models/{modelId}/maintenance", "POST /api/models/{modelId}/maintenance",
                "PUT /api/maintenance/{id}",
                "GET /api/{entityType}/{entityId}/comments", "POST /api/{entityType}/{entityId}/comments",
                "GET /api/{entityType}/{entityId}/audit",
                "GET /api/{entityType}/{entityId}/attachments", "POST /api/{entityType}/{entityId}/attachments",
                "GET /api/{entityType}/{entityId}/attachments/{attachmentId}",
                "DELETE /api/{entityType}/{entityId}/attachments/{attachmentId}",
                "GET /api/users", "PATCH /api/users/{id}/role", "PUT /api/users/{id}",
                "DELETE /api/users/{id}",
                "GET /api/me/preferences", "PUT /api/me/preferences",
                "GET /api/battery-transfers/export",
                "POST /api/battery-transfers/preview", "POST /api/battery-transfers/import",
                "GET /api/flight-transfers/export", "GET /api/flight-transfers/references",
                "POST /api/flight-transfers/preview", "POST /api/flight-transfers/import",
                "GET /api/data-transfers/backup",
                "POST /api/data-transfers/backup/preview", "POST /api/data-transfers/backup/import");
        Set<String> forbiddenExpected = Set.of(
                "POST /api/pilots", "PUT /api/pilots/{id}",
                "POST /api/pilots/{id}/managers", "DELETE /api/pilots/{id}/managers/{userId}",
                "PUT /api/pilots/{id}/image", "DELETE /api/pilots/{id}/image",
                "POST /api/models", "PUT /api/models/{id}", "PUT /api/models/{id}/image",
                "POST /api/models/{id}/pilots", "DELETE /api/models/{id}/pilots/{pilotId}",
                "DELETE /api/models/{id}/image", "PATCH /api/models/{id}/status",
                "POST /api/batteries", "PUT /api/batteries/{id}",
                "POST /api/batteries/{id}/pilots", "DELETE /api/batteries/{id}/pilots/{pilotId}",
                "POST /api/batteries/{id}/charges", "POST /api/batteries/{id}/retire",
                "POST /api/flights", "PUT /api/flights/{id}", "DELETE /api/flights/{id}",
                "GET /api/flights/weather-backfill/preview", "POST /api/flights/weather-backfill",
                "POST /api/airfields", "PUT /api/airfields/{id}",
                "GET /api/airfields/{id}/shares", "POST /api/airfields/{id}/shares",
                "DELETE /api/airfields/{id}/shares/{pilotId}",
                "POST /api/models/{modelId}/maintenance", "PUT /api/maintenance/{id}",
                "POST /api/{entityType}/{entityId}/attachments",
                "DELETE /api/{entityType}/{entityId}/attachments/{attachmentId}",
                "GET /api/users", "PATCH /api/users/{id}/role", "PUT /api/users/{id}",
                "DELETE /api/users/{id}",
                "POST /api/battery-transfers/preview", "POST /api/battery-transfers/import",
                "POST /api/flight-transfers/preview", "POST /api/flight-transfers/import",
                "GET /api/data-transfers/backup",
                "POST /api/data-transfers/backup/preview", "POST /api/data-transfers/backup/import");
        Map<String, Map<String, Map<String, Object>>> paths = JsonPath.read(document, "$.paths");
        Set<String> protectedOperations = new java.util.HashSet<>();
        Set<String> forbiddenOperations = new java.util.HashSet<>();
        paths.forEach((path, operations) -> operations.forEach((method, operation) -> {
            if (operation.containsKey("security")) {
                String key = method.toUpperCase() + " " + path;
                protectedOperations.add(key);
                assertTrue(((List<?>) operation.get("security")).stream().anyMatch(requirement ->
                        ((Map<?, ?>) requirement).containsKey("bearerAuth")), key + " bearer security");
                Map<?, ?> responses = (Map<?, ?>) operation.get("responses");
                if (responses.containsKey("403")) {
                    forbiddenOperations.add(key);
                    assertEquals("#/components/schemas/ApiErrorResponse",
                            JsonPath.read(document, "$.paths['" + path + "']." + method
                                    + ".responses['403'].content['application/json'].schema['$ref']"),
                            key + " forbidden response schema");
                }
            }
        }));
        assertEquals(protectedOperationsExpected, protectedOperations, "all protected operations are audited");
        assertEquals(forbiddenExpected, forbiddenOperations, "403 is limited to concrete authorization rules");
    }

    @Test
    void airfieldPrivacyRouteStatusInventoryMatchesIndependentDocumentedExpectations() throws Exception {
        Map<String, Set<String>> expected = Map.ofEntries(
                Map.entry("GET /api/airfields", Set.of("200", "400", "401")),
                Map.entry("POST /api/airfields", Set.of("201", "400", "401", "403")),
                Map.entry("GET /api/airfields/{id}", Set.of("200", "400", "401", "404")),
                Map.entry("PUT /api/airfields/{id}", Set.of("200", "400", "401", "403", "404")),
                Map.entry("POST /api/{entityType}/{entityId}/comments",
                        Set.of("201", "400", "401", "404")),
                Map.entry("GET /api/{entityType}/{entityId}/comments",
                        Set.of("200", "400", "401", "404")),
                Map.entry("GET /api/{entityType}/{entityId}/audit",
                        Set.of("200", "400", "401", "404")),
                Map.entry("GET /api/{entityType}/{entityId}/attachments",
                        Set.of("200", "400", "401", "404")),
                Map.entry("POST /api/{entityType}/{entityId}/attachments",
                        Set.of("201", "400", "401", "403", "404")),
                Map.entry("GET /api/{entityType}/{entityId}/attachments/{attachmentId}",
                        Set.of("200", "400", "401", "404")),
                Map.entry("DELETE /api/{entityType}/{entityId}/attachments/{attachmentId}",
                        Set.of("204", "400", "401", "403", "404")),
                Map.entry("GET /api/flights", Set.of("200", "400", "401")),
                Map.entry("POST /api/flights", Set.of("201", "400", "401", "403", "404", "409")),
                Map.entry("GET /api/flights/{id}", Set.of("200", "400", "401", "404")),
                Map.entry("PUT /api/flights/{id}", Set.of("200", "400", "401", "403", "404", "409")),
                Map.entry("DELETE /api/flights/{id}", Set.of("204", "400", "401", "403", "404")),
                Map.entry("GET /api/flight-transfers/export", Set.of("200", "400", "401", "406")),
                Map.entry("GET /api/flight-transfers/references", Set.of("200", "400", "401")),
                Map.entry("POST /api/flight-transfers/preview", Set.of("200", "400", "401", "403", "409")),
                Map.entry("POST /api/flight-transfers/import", Set.of("200", "400", "401", "403", "409")));
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Map<String, Map<String, Object>>> paths = JsonPath.read(document, "$.paths");
        Set<String> discovered = new java.util.HashSet<>();
        for (String path : List.of(
                "/api/airfields", "/api/airfields/{id}", "/api/{entityType}/{entityId}/comments",
                "/api/{entityType}/{entityId}/audit", "/api/{entityType}/{entityId}/attachments",
                "/api/{entityType}/{entityId}/attachments/{attachmentId}", "/api/flights", "/api/flights/{id}",
                "/api/flight-transfers/export", "/api/flight-transfers/references",
                "/api/flight-transfers/preview", "/api/flight-transfers/import")) {
            Map<String, Map<String, Object>> operations = paths.get(path);
            assertNotNull(operations, "documented affected path " + path);
            operations.keySet().forEach(method -> discovered.add(method.toUpperCase(java.util.Locale.ROOT)
                    + " " + path));
        }
        assertEquals(expected.keySet(), discovered, "every affected route has one test-owned status inventory");
        expected.forEach((route, statuses) -> {
            String[] parts = route.split(" ", 2);
            assertOperationResponses(document, "$.paths['" + parts[1] + "']." + parts[0].toLowerCase(
                    java.util.Locale.ROOT), statuses);
        });
    }

    @Test
    void attachmentOpenApiContractDocumentsExactResponseSchemaAndEntityTypes() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Map<String, Object>> schemas = JsonPath.read(document, "$.components.schemas");
        Map<String, Object> response = schemas.get("AttachmentResponse");
        assertNotNull(response, "AttachmentResponse schema");
        Map<?, ?> properties = (Map<?, ?>) response.get("properties");
        Set<String> propertyNames = new java.util.HashSet<>();
        properties.keySet().forEach(name -> propertyNames.add(String.valueOf(name)));
        assertEquals(Set.of("id", "kind", "filename", "contentType", "sizeBytes", "contentUrl"), propertyNames,
                "AttachmentResponse properties");
        Object requiredValue = response.get("required");
        assertTrue(requiredValue instanceof List<?>, "AttachmentResponse required must be an array");
        List<?> required = (List<?>) requiredValue;
        assertTrue(required.stream().allMatch(String.class::isInstance),
                "AttachmentResponse required members must be strings");
        assertEquals(propertyNames, required.stream().map(String.class::cast)
                .collect(java.util.stream.Collectors.toSet()), "AttachmentResponse requires every property");

        Map<?, ?> id = (Map<?, ?>) properties.get("id");
        assertEquals("integer", id.get("type"));
        assertEquals("int64", id.get("format"));
        assertEquals("Stable attachment identifier.", id.get("description"));
        Map<?, ?> kind = (Map<?, ?>) properties.get("kind");
        assertEquals("string", kind.get("type"));
        Object kindEnum = kind.get("enum");
        assertTrue(kindEnum instanceof List<?>, "kind enum must be an array");
        List<?> kindValues = (List<?>) kindEnum;
        assertTrue(kindValues.stream().allMatch(String.class::isInstance), "kind enum members must be strings");
        assertEquals(Set.of("PHOTO", "VIDEO", "TELEMETRY"), kindValues.stream().map(String.class::cast)
                .collect(java.util.stream.Collectors.toSet()), "kind enum values");
        assertEquals("Attachment kind: PHOTO, VIDEO, or TELEMETRY.", kind.get("description"));
        Map<?, ?> filename = (Map<?, ?>) properties.get("filename");
        assertEquals("string", filename.get("type"));
        assertEquals(1, ((Number) filename.get("minLength")).intValue());
        assertEquals("Stored filename with surrounding whitespace trimmed.", filename.get("description"));
        Map<?, ?> contentType = (Map<?, ?>) properties.get("contentType");
        assertEquals("string", contentType.get("type"));
        assertEquals(1, ((Number) contentType.get("minLength")).intValue());
        assertEquals("Normalized base media type of the stored attachment bytes.", contentType.get("description"));
        Map<?, ?> sizeBytes = (Map<?, ?>) properties.get("sizeBytes");
        assertEquals("integer", sizeBytes.get("type"));
        assertEquals("int64", sizeBytes.get("format"));
        assertEquals(1, ((Number) sizeBytes.get("minimum")).intValue(), "sizeBytes minimum");
        assertEquals("Exact stored attachment byte length, at least 1.", sizeBytes.get("description"));
        Map<?, ?> contentUrl = (Map<?, ?>) properties.get("contentUrl");
        assertEquals("string", contentUrl.get("type"));
        assertEquals("Authenticated download URL at /api/{entityType}/{entityId}/attachments/{id} using flights or "
                + "maintenance as the entity type.", contentUrl.get("description"));

        for (String route : List.of("GET /api/{entityType}/{entityId}/attachments",
                "POST /api/{entityType}/{entityId}/attachments",
                "GET /api/{entityType}/{entityId}/attachments/{attachmentId}",
                "DELETE /api/{entityType}/{entityId}/attachments/{attachmentId}")) {
            String[] parts = route.split(" ", 2);
            List<Map<String, Object>> parameters = JsonPath.read(document,
                    "$.paths['" + parts[1] + "']." + parts[0].toLowerCase(java.util.Locale.ROOT) + ".parameters");
            List<Map<String, Object>> entityTypes = parameters.stream()
                    .filter(parameter -> "entityType".equals(parameter.get("name"))).toList();
            assertEquals(1, entityTypes.size(), route + " entityType parameter");
            Map<?, ?> schema = (Map<?, ?>) entityTypes.get(0).get("schema");
            assertEquals(Set.of("flights", "maintenance"), Set.copyOf((List<?>) schema.get("enum")),
                    route + " entityType values");
        }
        for (String route : List.of("GET /api/{entityType}/{entityId}/comments",
                "POST /api/{entityType}/{entityId}/comments", "GET /api/{entityType}/{entityId}/audit")) {
            String[] parts = route.split(" ", 2);
            List<Map<String, Object>> parameters = JsonPath.read(document,
                    "$.paths['" + parts[1] + "']." + parts[0].toLowerCase(java.util.Locale.ROOT) + ".parameters");
            Map<?, ?> schema = (Map<?, ?>) parameters.stream()
                    .filter(parameter -> "entityType".equals(parameter.get("name"))).findFirst().orElseThrow()
                    .get("schema");
            assertEquals(Set.of("pilots", "models", "airfields", "flights", "batteries", "maintenance"),
                    Set.copyOf((List<?>) schema.get("enum")), route + " entityType values");
        }
    }

    @Test
    void generatedOpenApiDescribesRequestValidationAndEveryPagedOperation() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Map<String, Object>> schemas = JsonPath.read(document, "$.components.schemas");
        Map<String, Object> flightRequestBatteryIds = JsonPath.read(document,
                "$.components.schemas.FlightRequest.properties.batteryIds");
        Map<String, Object> flightRequestBatteryItems = JsonPath.read(document,
                "$.components.schemas.FlightRequest.properties.batteryIds.items");
        Map<String, Object> flightResponseBatteryIds = JsonPath.read(document,
                "$.components.schemas.FlightResponse.properties.batteryIds");
        Map<String, Object> flightResponseBatteryItems = JsonPath.read(document,
                "$.components.schemas.FlightResponse.properties.batteryIds.items");
        assertTrue(((List<?>) schemas.get("FlightRequest").get("required")).contains("batteryIds"));
        assertEquals("array", flightRequestBatteryIds.get("type"));
        assertEquals("integer", flightRequestBatteryItems.get("type"));
        assertEquals("int64", flightRequestBatteryItems.get("format"));
        assertTrue(Boolean.TRUE.equals(flightRequestBatteryIds.get("uniqueItems")));
        assertFalse(flightRequestBatteryIds.containsKey("minItems"));
        assertTrue(((String) flightRequestBatteryIds.get("description")).contains("empty array is allowed"));
        assertTrue(((List<?>) schemas.get("FlightResponse").get("required")).contains("batteryIds"));
        assertEquals("array", flightResponseBatteryIds.get("type"));
        assertEquals("integer", flightResponseBatteryItems.get("type"));
        assertEquals("int64", flightResponseBatteryItems.get("format"));
        assertFalse(flightResponseBatteryIds.containsKey("minItems"));
        Map<String, List<String>> nullableFields = Map.ofEntries(
                Map.entry("PilotRequest", List.of("description", "registration")),
                Map.entry("PilotResponse", List.of("description", "registration", "lastFlightDate")),
                Map.entry("ModelRequest", List.of("buildDate", "batteryCompatibility", "wingspanMm",
                        "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes")),
                Map.entry("ModelUpdateRequest", List.of("buildDate", "batteryCompatibility", "wingspanMm",
                        "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes")),
                Map.entry("ModelResponse", List.of("buildDate", "batteryCompatibility", "wingspanMm",
                        "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes")),
                Map.entry("BatteryRequest", List.of("weightGrams")),
                Map.entry("BatteryResponse", List.of("weightGrams")),
                Map.entry("AirfieldRequest", List.of("elevationMeters", "types", "websiteUrl", "madbId")),
                Map.entry("AirfieldResponse", List.of("elevationMeters", "websiteUrl", "madbId",
                        "lastFlightDate")),
                Map.entry("FlightRequest", List.of("event", "batteryConnectionMode", "purpose", "weather",
                        "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees",
                        "airPressureHpa", "humidityPercent", "sunDurationSeconds", "weatherCategory",
                        "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds")),
                Map.entry("FlightResponse", List.of("event", "batteryConnectionMode", "purpose", "weather",
                        "temperatureCelsius", "windSpeedKmh", "windGustKmh", "windDirectionDegrees",
                        "airPressureHpa", "humidityPercent", "sunDurationSeconds", "weatherCategory",
                        "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds")),
                Map.entry("RegisterRequest", List.of("role")));
        nullableFields.forEach((name, fields) -> fields.forEach(field -> {
            Map<String, Object> property = JsonPath.read(document,
                    "$.components.schemas." + name + ".properties." + field);
            assertNullableSchema(property, name + "." + field);
            @SuppressWarnings("unchecked")
            List<String> required = (List<String>) schemas.get(name).getOrDefault("required", List.of());
            if (name.endsWith("Response")) {
                assertTrue(required.contains(field), name + "." + field + " is always present");
            } else {
                assertFalse(required.contains(field), name + "." + field + " remains optional");
            }

        }));
        Map<String, List<String>> nonblankFields = Map.of(
                "PilotRequest", List.of("name"), "ModelRequest", List.of("name"),
                "ModelUpdateRequest", List.of("name"),
                "BatteryRequest", List.of("name"), "AirfieldRequest", List.of("name"),
                "CommentRequest", List.of("text"), "LoginRequest", List.of("username", "password"),
                "RegisterRequest", List.of("username", "password"));
        nonblankFields.forEach((name, fields) -> fields.forEach(field -> {
            Map<String, Object> property = JsonPath.read(document,
                    "$.components.schemas." + name + ".properties." + field);
            assertTrue(((List<?>) schemas.get(name).get("required")).contains(field), name + "." + field);
            assertTrue(((Number) property.get("minLength")).intValue() >= 1, name + "." + field);
            Pattern pattern = Pattern.compile((String) property.get("pattern"));
            for (String blank : List.of("", " ", "\t\n", "\u2003", "\u001c")) {
                assertFalse(pattern.matcher(blank).find(), name + "." + field + " rejects blank");
            }

            assertTrue(pattern.matcher("x").find());
            if (!name.equals("RegisterRequest") || !field.equals("username")) {
                assertTrue(pattern.matcher("\n x \n").find());
                assertTrue(pattern.matcher("\u00a0").find(), "Java does not classify NBSP as whitespace");
            }
        }));
        String usernameDescription = "Username from 3 to 64 characters using letters, digits, dot, underscore, "
                + "or hyphen.";
        String email254 = "a".repeat(254 - "@example.org".length()) + "@example.org";
        assertEquals(254, email254.length());
        Map<String, String> emailDescriptions = Map.of(
                "RegisterRequest", "Email address such as pilot+club@example.org, matched without regard to case.",
                "UserUpdateRequest", "Nullable email address used as an alternative case-insensitive login "
                        + "identifier. Null clears the address.");
        for (String schemaName : List.of("RegisterRequest", "UserUpdateRequest")) {
            Map<String, Object> username = JsonPath.read(document,
                    "$.components.schemas." + schemaName + ".properties.username");
            assertEquals("string", username.get("type"), schemaName + ".username type");
            assertEquals(usernameDescription, username.get("description"), schemaName + ".username description");
            assertExactSchemaLength(username, "minLength", 3, schemaName + ".username");
            assertExactSchemaLength(username, "maxLength", 64, schemaName + ".username");
            assertTrue(((List<?>) schemas.get(schemaName).get("required")).contains("username"),
                    schemaName + ".username is required");
            Pattern usernamePattern = Pattern.compile((String) username.get("pattern"));
            for (String invalid : List.of("bad name", "abc ", " abc", "abc@")) {
                assertFalse(usernamePattern.matcher(invalid).find(),
                        schemaName + ".username rejects " + invalid);
            }
            for (String valid : List.of("abc", "a._-", "a".repeat(64))) {
                assertTrue(usernamePattern.matcher(valid).find(),
                        schemaName + ".username accepts " + valid);
            }

            Map<String, Object> email = JsonPath.read(document,
                    "$.components.schemas." + schemaName + ".properties.email");
            assertEquals(emailDescriptions.get(schemaName), email.get("description"),
                    schemaName + ".email description");
            assertEquals("email", email.get("format"), schemaName + ".email format");
            assertExactSchemaLength(email, "minLength", 1, schemaName + ".email");
            assertExactSchemaLength(email, "maxLength", 254, schemaName + ".email");
            if (schemaName.equals("RegisterRequest")) {
                assertEquals("string", email.get("type"), schemaName + ".email type");
                assertTrue(((List<?>) schemas.get(schemaName).get("required")).contains("email"),
                        schemaName + ".email is required");
            } else {
                assertNullableSchema(email, schemaName + ".email");
                assertEquals(List.of("string", "null"), email.get("type"),
                        schemaName + ".email remains nullable string");
                assertFalse(((List<?>) schemas.get(schemaName).getOrDefault("required", List.of()))
                        .contains("email"), schemaName + ".email remains optional");
            }
            Pattern emailPattern = Pattern.compile((String) email.get("pattern"));
            for (String invalid : List.of("junk a@b.co junk", " a@b.co", "a@b.co ")) {
                assertFalse(emailPattern.matcher(invalid).find(),
                        schemaName + ".email rejects " + invalid);
            }
            for (String valid : List.of("a@b.co", "Pilot+Club@Example.Org", email254)) {
                assertTrue(emailPattern.matcher(valid).find(),
                        schemaName + ".email accepts " + valid);
            }
        }
        Map<String, Integer> boundedTextFields = Map.of(
                "PilotRequest.name", 120,
                "ModelRequest.name", 120,
                "ModelUpdateRequest.name", 120,
                "BatteryRequest.name", 120,
                "AirfieldRequest.name", 120,
                "CommentRequest.text", 2000);
        for (Map.Entry<String, Integer> target : boundedTextFields.entrySet()) {
            String[] parts = target.getKey().split("\\.");
            Map<String, Object> property = JsonPath.read(document,
                    "$.components.schemas." + parts[0] + ".properties." + parts[1]);
            assertTrue(((List<?>) schemas.get(parts[0]).get("required")).contains(parts[1]), target.getKey());
            assertEquals("string", property.get("type"), target.getKey());
            assertExactSchemaLength(property, "minLength", 1, target.getKey());
            assertExactSchemaLength(property, "maxLength", target.getValue(), target.getKey());
            Pattern pattern = Pattern.compile((String) property.get("pattern"));
            for (String blank : List.of("", " ", "\t\n", "\u2003", "\u001c")) {
                assertFalse(pattern.matcher(blank).find(), target.getKey() + " rejects " + blank);
            }
            assertTrue(pattern.matcher("x").find(), target.getKey() + " accepts a one-character value");
            assertTrue(pattern.matcher("\n representative \n").find(),
                    target.getKey() + " accepts representative nonblank text");
        }
        for (String property : List.of("BatteryRequest.cellCount", "FlightRequest.durationSeconds")) {
            String[] parts = property.split("\\.");
            Map<String, Object> schema = JsonPath.read(document,
                    "$.components.schemas." + parts[0] + ".properties." + parts[1]);
            assertEquals(1, ((Number) schema.get("minimum")).intValue(), property);
            assertEquals("integer", schema.get("type"), property);
            assertEquals("int32", schema.get("format"), property);
            assertFalse(schema.containsKey("maximum"), property);
            assertTrue(((List<?>) schemas.get(parts[0]).get("required")).contains(parts[1]), property);
        }
        Map<String, Map<String, Map<String, Object>>> paths = JsonPath.read(document, "$.paths");
        Set<String> pagedPaths = Set.of("/api/users", "/api/pilots", "/api/models", "/api/airfields",
                "/api/airfields/{id}/shares",
                "/api/batteries", "/api/flights", "/api/flight-days", "/api/batteries/{id}/charges",
                "/api/models/{modelId}/maintenance", "/api/{entityType}/{entityId}/comments",
                "/api/{entityType}/{entityId}/audit", "/api/{entityType}/{entityId}/attachments",
                "/api/flight-transfers/references", "/api/saved-views");
        Set<String> discovered = new java.util.HashSet<>();
        paths.forEach((path, operations) -> operations.forEach((method, operation) -> {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> parameters = (List<Map<String, Object>>) operation.getOrDefault("parameters", List.of());
            for (Map<String, Object> parameter : parameters) {
                String name = (String) parameter.get("name");
                @SuppressWarnings("unchecked")
                Map<String, Object> schema = (Map<String, Object>) parameter.get("schema");
                if (name.equals("page") || name.equals("size")) {
                    discovered.add(path);
                    assertEquals("get", method);
                    assertEquals("query", parameter.get("in"));
                    assertEquals(false, parameter.get("required"));
                    assertEquals("integer", schema.get("type"), path);
                    assertEquals("int32", schema.get("format"), path);
                    assertEquals(name.equals("page") ? 0 : 1, ((Number) schema.get("minimum")).intValue(), path);
                    assertEquals(name.equals("page") ? 0 : 20, ((Number) schema.get("default")).intValue(), path);
                    if (name.equals("size")) {
                        assertEquals(100, ((Number) schema.get("maximum")).intValue(), path);
                    } else {
                        assertFalse(schema.containsKey("maximum"), "No runtime upper bound on page");
                    }
                }
                if (name.equals("entityType")) {
                    assertEquals("path", parameter.get("in"));
                    assertEquals(true, parameter.get("required"));
                    Set<String> expectedEntityTypes =
                            path.equals("/api/{entityType}/{entityId}/attachments")
                                    || path.equals("/api/{entityType}/{entityId}/attachments/{attachmentId}")
                                    ? Set.of("flights", "maintenance")
                                    : Set.of("pilots", "models", "airfields", "flights", "batteries",
                                            "maintenance");
                    assertEquals(expectedEntityTypes, Set.copyOf((List<?>) schema.get("enum")),
                            path + " " + method);
                }
            }
        }));
        assertEquals(pagedPaths, discovered);
        for (String path : pagedPaths) {
            List<Map<String, Object>> parameters = JsonPath.read(document, "$.paths['" + path + "'].get.parameters");
            assertTrue(parameters.stream().anyMatch(parameter -> "page".equals(parameter.get("name"))), path);
            assertTrue(parameters.stream().anyMatch(parameter -> "size".equals(parameter.get("name"))), path);
        }
        for (String operation : List.of("comments'].get", "comments'].post", "audit'].get")) {
            List<Map<String, Object>> parameters = JsonPath.read(document,
                    "$.paths['/api/{entityType}/{entityId}/" + operation + ".parameters");
            assertEquals(1, parameters.stream().filter(parameter -> "entityType".equals(parameter.get("name"))).count());
        }
    }

    @Test
    void generatedOpenApiDocumentsBatteryCompatibilityModeAndNullableResponseShapes() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Map<String, Object>> schemas = JsonPath.read(document, "$.components.schemas");
        Map<?, ?> guideRequest = (Map<?, ?>) schemas.get("BatteryCompatibilityRequest");
        Map<?, ?> guideRequestProperties = (Map<?, ?>) guideRequest.get("properties");
        Map<?, ?> guideResponse = (Map<?, ?>) schemas.get("BatteryCompatibilityResponse");
        Map<?, ?> guideResponseProperties = (Map<?, ?>) guideResponse.get("properties");
        Set<String> bounds = Set.of("minCells", "maxCells", "minCapacity", "maxCapacity",
                "minWeightGrams", "maxWeightGrams");
        assertEquals(bounds, guideRequestProperties.keySet());
        assertEquals(bounds, guideResponseProperties.keySet());
        assertTrue(((String) guideRequest.get("description")).contains("advisory"));
        assertTrue(((String) guideRequest.get("description")).contains("unknown"));
        String guideDescription = (String) guideRequest.get("description");
        assertTrue(guideDescription.contains("For each of cells, capacity, and combined weight"), guideDescription);
        assertTrue(guideDescription.contains("when both minimum and maximum are supplied"), guideDescription);
        assertTrue(guideDescription.contains("the minimum must not exceed the maximum"), guideDescription);
        assertEquals(bounds, Set.copyOf((List<?>) guideResponse.get("required")));
        for (String field : List.of("minCells", "maxCells")) {
            Map<?, ?> request = (Map<?, ?>) guideRequestProperties.get(field);
            Map<?, ?> response = (Map<?, ?>) guideResponseProperties.get(field);
            assertEquals(List.of("integer", "null"), request.get("type"), field);
            assertEquals(List.of("integer", "null"), response.get("type"), field);
            assertEquals("int32", request.get("format"), field);
            assertEquals("int32", response.get("format"), field);
            assertEquals(1, ((Number) request.get("minimum")).intValue(), field);
            assertEquals(2_147_483_647L, ((Number) request.get("maximum")).longValue(), field);
            assertFalse(guideRequest.get("required") instanceof List<?> required && required.contains(field), field);
            assertTrue(((List<?>) guideResponse.get("required")).contains(field), field);
            assertEquals(1, ((Number) response.get("minimum")).intValue(), field);
            assertEquals(2_147_483_647L, ((Number) response.get("maximum")).longValue(), field);
        }
        for (String field : List.of("minCapacity", "maxCapacity")) {
            Map<?, ?> request = (Map<?, ?>) guideRequestProperties.get(field);
            Map<?, ?> response = (Map<?, ?>) guideResponseProperties.get(field);
            assertEquals(List.of("number", "null"), request.get("type"), field);
            assertEquals(List.of("number", "null"), response.get("type"), field);
            assertEquals(0.01, ((Number) request.get("minimum")).doubleValue(), field);
            assertFalse(guideRequest.get("required") instanceof List<?> required && required.contains(field), field);
            assertTrue(((List<?>) guideResponse.get("required")).contains(field), field);
            assertEquals(0.01, ((Number) response.get("minimum")).doubleValue(), field);
        }
        for (String field : List.of("minWeightGrams", "maxWeightGrams")) {
            Map<?, ?> request = (Map<?, ?>) guideRequestProperties.get(field);
            Map<?, ?> response = (Map<?, ?>) guideResponseProperties.get(field);
            assertNullableSchema(request, "BatteryCompatibilityRequest." + field);
            assertNullableSchema(response, "BatteryCompatibilityResponse." + field);
            assertStrictlyPositiveProperty(request);
            assertFalse(guideRequest.get("required") instanceof List<?> required && required.contains(field), field);
            assertTrue(((List<?>) guideResponse.get("required")).contains(field), field);
            assertStrictlyPositiveProperty(response);
            assertTrue(((String) response.get("description")).contains("strictly greater than zero"), field);
        }

        assertNullableOptionalRequestField(schemas, "ModelRequest", "batteryCompatibility");
        assertNullableOptionalRequestField(schemas, "ModelUpdateRequest", "batteryCompatibility");
        assertNullableOptionalRequestField(schemas, "BatteryRequest", "weightGrams");
        assertNullableOptionalRequestField(schemas, "FlightRequest", "batteryConnectionMode");
        assertRequiredNullableResponseField(schemas, "ModelResponse", "batteryCompatibility");
        assertRequiredNullableResponseField(schemas, "BatteryResponse", "weightGrams");
        assertRequiredNullableResponseField(schemas, "FlightResponse", "batteryConnectionMode");
        assertStrictlyPositiveProperty((Map<?, ?>) ((Map<?, ?>) schemas.get("BatteryRequest")
                .get("properties")).get("weightGrams"));
        assertStrictlyPositiveProperty((Map<?, ?>) ((Map<?, ?>) schemas.get("BatteryResponse")
                .get("properties")).get("weightGrams"));
        Map<?, ?> modeProperty = (Map<?, ?>) ((Map<?, ?>) schemas.get("FlightRequest").get("properties"))
                .get("batteryConnectionMode");
        List<Object> expectedModes = new ArrayList<>(List.of("SERIES", "PARALLEL"));
        expectedModes.add(null);
        assertEquals(expectedModes, modeProperty.get("enum"));
        assertTrue(((String) modeProperty.get("description")).contains("legacy"));
        assertTrue(((String) modeProperty.get("description")).contains("advisory"));
    }

    private void assertNullableOptionalRequestField(Map<String, Map<String, Object>> schemas, String schemaName,
            String field) {
        Map<?, ?> schema = schemas.get(schemaName);
        Map<?, ?> property = (Map<?, ?>) ((Map<?, ?>) schema.get("properties")).get(field);
        Object requiredValue = schema.get("required");
        List<?> required = requiredValue instanceof List<?> fields ? fields : List.of();
        assertNullableSchema(property, schemaName + "." + field);
        assertFalse(required.contains(field), schemaName + "." + field);
    }

    private void assertRequiredNullableResponseField(Map<String, Map<String, Object>> schemas, String schemaName,
            String field) {
        Map<?, ?> schema = schemas.get(schemaName);
        Map<?, ?> property = (Map<?, ?>) ((Map<?, ?>) schema.get("properties")).get(field);
        assertNullableSchema(property, schemaName + "." + field);
        assertTrue(((List<?>) schema.get("required")).contains(field), schemaName + "." + field);
    }

    private void assertNullableSchema(Map<?, ?> property, String label) {
        Object typeValue = property.get("type");
        boolean nullableType = typeValue instanceof List<?> types && types.contains("null");
        Object anyOfValue = property.get("anyOf");
        boolean nullableBranch = anyOfValue instanceof List<?> alternatives
                && alternatives.stream().anyMatch(alternative -> alternative instanceof Map<?, ?> schema
                        && ("null".equals(schema.get("type"))
                                || schema.get("type") instanceof List<?> types && types.contains("null")));
        assertTrue(nullableType || nullableBranch, label);
    }

    private void assertStrictlyPositiveProperty(Map<?, ?> property) {
        assertEquals(0, ((Number) property.get("minimum")).intValue());
        Object anyOfValue = property.get("anyOf");
        if (anyOfValue instanceof List<?> alternatives) {
            boolean positiveNumber = alternatives.stream().anyMatch(alternative ->
                    alternative instanceof Map<?, ?> schema
                            && "number".equals(schema.get("type"))
                            && schema.get("not") instanceof Map<?, ?> not
                            && Integer.valueOf(0).equals(((Number) not.get("maximum")).intValue()));
            boolean nullableBranch = alternatives.stream().anyMatch(alternative ->
                    alternative instanceof Map<?, ?> schema && "null".equals(schema.get("type")));
            assertTrue(positiveNumber, "positive numeric branch must reject zero and negatives");
            assertTrue(nullableBranch, "positive nullable property must include null");
            return;
        }
        if (Boolean.TRUE.equals(property.get("exclusiveMinimum"))) {
            return;
        }
        Object excluded = property.get("not");
        assertTrue(excluded instanceof Map<?, ?>, "strict positivity must exclude zero");
        Map<?, ?> excludedZero = (Map<?, ?>) excluded;
        assertEquals(0, ((Number) excludedZero.get("maximum")).intValue());
    }

    @Test
    void batteryMetadataSchemaHasExactPropertiesAndNullableSets() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Map<String, Object>> schemas = JsonPath.read(document, "$.components.schemas");
        Set<String> nullable = Set.of("cRating", "chargeCRating", "maxDischargeCRating", "manufacturer",
                "batteryType", "cycles", "purchaseDate", "weightGrams");
        Set<String> commonFields = Set.of("name", "cellCount", "capacity", "cRating",
                "chargeCRating", "maxDischargeCRating", "manufacturer", "batteryType", "cycles",
                "purchaseDate", "weightGrams");
        Set<String> requestFields = new java.util.HashSet<>(commonFields);
        requestFields.add("pilotId");
        Set<String> responseFields = new java.util.HashSet<>(commonFields);
        responseFields.addAll(Set.of("id", "pilots", "status", "health"));
        Set<String> recordFields = new java.util.HashSet<>(responseFields);
        recordFields.removeAll(Set.of("id", "pilots", "health"));
        recordFields.addAll(Set.of("key", "pilotKeys"));
        for (String name : List.of("BatteryRequest", "BatteryUpdateRequest", "BatteryResponse", "BatteryRecord")) {
            Map<String, Object> schema = schemas.get(name);
            Map<?, ?> properties = (Map<?, ?>) schema.get("properties");
            Set<String> expected = name.equals("BatteryRequest") ? requestFields
                    : name.equals("BatteryUpdateRequest") ? commonFields
                    : name.equals("BatteryResponse") ? responseFields : recordFields;
            assertEquals(expected, properties.keySet(), name);
            assertEquals(name.equals("BatteryRequest") ? Set.of("pilotId", "name", "cellCount", "capacity")
                    : name.equals("BatteryUpdateRequest") ? Set.of("name", "cellCount", "capacity")
                    : expected, new java.util.HashSet<>((List<?>) schema.get("required")), name);
            for (String field : nullable) {
                assertNullableSchema((Map<?, ?>) properties.get(field), name + "." + field);
            }
            for (String rating : List.of("cRating", "chargeCRating", "maxDischargeCRating")) {
                Map<?, ?> property = (Map<?, ?>) properties.get(rating);
                assertEquals(0, new BigDecimal("0.01").compareTo(new BigDecimal(property.get("minimum").toString())));
                assertTrue(property.get("description").toString().contains("C"));
            }
            Map<?, ?> cycles = (Map<?, ?>) properties.get("cycles");
            assertEquals("int32", cycles.get("format"));
            assertEquals(0, ((Number) cycles.get("minimum")).intValue());
            assertEquals(Integer.MAX_VALUE, ((Number) cycles.get("maximum")).intValue());
            assertEquals("date", ((Map<?, ?>) properties.get("purchaseDate")).get("format"));
            for (String field : List.of("manufacturer", "batteryType")) {
                Map<?, ?> property = (Map<?, ?>) properties.get(field);
                assertFalse(property.containsKey("enum"));
                assertFalse(property.containsKey("maxLength"));
            }
        }
        Map<?, ?> requestProperties = (Map<?, ?>) schemas.get("BatteryRequest").get("properties");
        for (String field : List.of("cRating", "chargeCRating", "maxDischargeCRating", "manufacturer",
                "batteryType", "purchaseDate")) {
            String description = ((Map<?, ?>) requestProperties.get(field)).get("description").toString();
            assertTrue(description.contains("omission or null") || description.contains("Omission or null"), field);
            assertTrue(description.contains("unknown on create"), field);
        }
        String cycleDescription = ((Map<?, ?>) requestProperties.get("cycles")).get("description").toString();
        assertTrue(cycleDescription.contains("create omission defaults to zero"));
        assertTrue(cycleDescription.contains("Explicit null means unknown"));
        Map<?, ?> updateProperties = (Map<?, ?>) schemas.get("BatteryUpdateRequest").get("properties");
        assertFalse(updateProperties.containsKey("pilotId"));
        for (String field : List.of("cRating", "chargeCRating", "maxDischargeCRating", "manufacturer",
                "batteryType", "purchaseDate")) {
            String description = ((Map<?, ?>) updateProperties.get(field)).get("description").toString();
            assertTrue(description.toLowerCase(java.util.Locale.ROOT).contains("omission or null"), field);
            assertTrue(description.contains("clears the value"), field);
        }
        String updateCycleDescription = ((Map<?, ?>) updateProperties.get("cycles")).get("description").toString();
        assertTrue(updateCycleDescription.contains("Omission preserves the current value"));
        assertTrue(updateCycleDescription.contains("Explicit null means unknown"));
    }

    @Test
    void batteryMetadataOmissionValidationAndKnownZeroSurvivePublicRoutes() throws Exception {
        String token = registerPilot("PILOT");
        long pilotId = createBoundaryResource("/api/pilots", token, Map.of("name", "Optional metadata pilot"));
        String base = "\"pilotId\":" + pilotId + ",\"name\":\"Optional pack\",\"cellCount\":1,\"capacity\":1000";
        String created = mockMvc.perform(authenticated(post("/api/batteries"), token)
                        .content("{" + base + ",\"cRating\":40,\"chargeCRating\":2,"
                                + "\"manufacturer\":\"  Maker  \",\"batteryType\":\"  custom  \","
                                + "\"purchaseDate\":\"2025-02-01\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Map<String, Object> initial = JsonPath.read(created, "$");
        long id = ((Number) initial.get("id")).longValue();
        assertEquals(0, initial.get("cycles"));
        assertEquals("Maker", initial.get("manufacturer"));
        assertEquals("custom", initial.get("batteryType"));
        assertNull(initial.get("maxDischargeCRating"));
        assertEquals(2, ((Number) initial.get("chargeCRating")).intValue());
        mockMvc.perform(authenticated(get("/api/batteries/{id}", id), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.manufacturer").value("Maker"))
                .andExpect(jsonPath("$.batteryType").value("custom"))
                .andExpect(jsonPath("$.cRating").value(40))
                .andExpect(jsonPath("$.chargeCRating").value(2))
                .andExpect(jsonPath("$.purchaseDate").value("2025-02-01"));
        String populated = mockMvc.perform(authenticated(put("/api/batteries/{id}", id), token)
                        .content("{" + base + ",\"cRating\":40,\"chargeCRating\":2,"
                                + "\"maxDischargeCRating\":80,\"manufacturer\":\"Maker\","
                                + "\"batteryType\":\"custom\",\"purchaseDate\":\"2025-02-01\",\"cycles\":7}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Map<String, Object> populatedRow = JsonPath.read(populated, "$");
        assertEquals(80, ((Number) populatedRow.get("maxDischargeCRating")).intValue());
        String populatedPage = mockMvc.perform(authenticated(get("/api/batteries?size=100"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> populatedRows = JsonPath.read(populatedPage, "$.content");
        assertTrue(populatedRows.stream().anyMatch(row -> ((Number) row.get("id")).longValue() == id
                && "Maker".equals(row.get("manufacturer"))
                && ((Number) row.get("maxDischargeCRating")).intValue() == 80
                && Integer.valueOf(7).equals(row.get("cycles"))));
        String updated = mockMvc.perform(authenticated(put("/api/batteries/{id}", id), token)
                        .content("{" + base + ",\"manufacturer\":\"   \",\"batteryType\":\" \\t \"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Map<String, Object> cleared = JsonPath.read(updated, "$");
        assertEquals(7, cleared.get("cycles"));
        for (String field : List.of("cRating", "chargeCRating", "maxDischargeCRating",
                "manufacturer", "batteryType", "purchaseDate")) {
            assertTrue(cleared.containsKey(field), field);
            assertNull(cleared.get(field), field);
        }
        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", id), token)
                        .content("{\"chargedAt\":\"2025-01-01T10:00:00Z\","
                                + "\"capacityCharged\":100,\"cellVoltages\":[3.8]}"))
                .andExpect(status().isCreated());
        mockMvc.perform(authenticated(get("/api/batteries/{id}", id), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(8));
        String page = mockMvc.perform(authenticated(get("/api/batteries?size=100"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> rows = JsonPath.read(page, "$.content");
        assertTrue(rows.stream().anyMatch(row -> ((Number) row.get("id")).longValue() == id
                && Integer.valueOf(8).equals(row.get("cycles"))));
        for (String value : List.of("-1", "1.5", "2147483648", "\"1\"")) {
            mockMvc.perform(authenticated(post("/api/batteries"), token)
                            .content("{" + base + ",\"cycles\":" + value + "}"))
                    .andExpect(status().isBadRequest());
        }
        String zeroCreated = mockMvc.perform(authenticated(post("/api/batteries"), token)
                        .content("{" + base + ",\"cycles\":0}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long zeroId = ((Number) JsonPath.read(zeroCreated, "$.id")).longValue();
        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", zeroId), token)
                        .content("{\"chargedAt\":\"2025-01-03T10:00:00Z\","
                                + "\"capacityCharged\":100,\"cellVoltages\":[3.8]}"))
                .andExpect(status().isCreated());
        mockMvc.perform(authenticated(get("/api/batteries/{id}", zeroId), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(1));
        mockMvc.perform(authenticated(get("/api/batteries/{id}/charges", zeroId), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        String unknownCreated = mockMvc.perform(authenticated(post("/api/batteries"), token)
                        .content("{" + base + ",\"cycles\":null}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Map<String, Object> unknown = JsonPath.read(unknownCreated, "$");
        assertTrue(unknown.containsKey("cycles"));
        assertNull(unknown.get("cycles"));
        long unknownId = ((Number) unknown.get("id")).longValue();
        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", unknownId), token)
                        .content("{\"chargedAt\":\"2025-01-03T10:00:00Z\","
                                + "\"capacityCharged\":100,\"cellVoltages\":[3.8]}"))
                .andExpect(status().isCreated());
        String unknownRead = mockMvc.perform(authenticated(get("/api/batteries/{id}", unknownId), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Map<String, Object> unknownReloaded = JsonPath.read(unknownRead, "$");
        assertTrue(unknownReloaded.containsKey("cycles"));
        assertNull(unknownReloaded.get("cycles"));
        mockMvc.perform(authenticated(get("/api/batteries/{id}/charges?size=1", unknownId), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        for (String field : List.of("cRating", "chargeCRating", "maxDischargeCRating")) {
            mockMvc.perform(authenticated(post("/api/batteries"), token)
                            .content("{" + base + ",\"" + field + "\":0}"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(authenticated(put("/api/batteries/{id}", id), token)
                        .content("{" + base + ",\"cycles\":2147483647}"))
                .andExpect(status().isOk());
        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", id), token)
                        .content("{\"chargedAt\":\"2025-01-03T10:00:00Z\","
                                + "\"capacityCharged\":100,\"cellVoltages\":[3.8]}"))
                .andExpect(status().isConflict());
        mockMvc.perform(authenticated(get("/api/batteries/{id}", id), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(Integer.MAX_VALUE));
        mockMvc.perform(authenticated(get("/api/batteries/{id}/charges", id), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void batteryMetadataAndLifetimeCyclesRoundTripIndependentlyOfChargeHistory() throws Exception {
        String token = registerPilot("PILOT");
        long pilotId = createBoundaryResource("/api/pilots", token, Map.of("name", "Metadata Test Pilot"));
        String base = "\"pilotId\":" + pilotId + ",\"name\":\"Metadata Pack\",\"cellCount\":1,\"capacity\":1000";
        String created = mockMvc.perform(authenticated(post("/api/batteries"), token)
                        .content("{" + base + ",\"cRating\":40,\"chargeCRating\":2,"
                                + "\"manufacturer\":\"  Maker  \",\"batteryType\":\"  custom chemistry  \","
                                + "\"cycles\":12}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Map<String, Object> initial = JsonPath.read(created, "$");
        assertEquals(12, initial.get("cycles"));
        assertEquals("Maker", initial.get("manufacturer"));
        assertEquals("custom chemistry", initial.get("batteryType"));
        assertNull(initial.get("maxDischargeCRating"));
        assertTrue(initial.containsKey("maxDischargeCRating"));
        long id = ((Number) initial.get("id")).longValue();
        mockMvc.perform(authenticated(get("/api/batteries/{id}/charges", id), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(authenticated(get("/api/batteries/{id}", id), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(12));
        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", id), token)
                        .content("{\"chargedAt\":\"2025-01-01T10:00:00Z\","
                                + "\"capacityCharged\":100,\"cellVoltages\":[3.8]}"))
                .andExpect(status().isCreated());
        mockMvc.perform(authenticated(get("/api/batteries/{id}", id), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(13));
        mockMvc.perform(authenticated(get("/api/batteries/{id}/charges", id), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(authenticated(get("/api/batteries/{id}", id), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(13));
        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", id), token)
                        .content("{\"chargedAt\":\"2025-01-02T10:00:00Z\","
                                + "\"capacityCharged\":100,\"cellVoltages\":[3.8]}"))
                .andExpect(status().isCreated());
        for (int page = 0; page < 2; page++) {
            mockMvc.perform(authenticated(get("/api/batteries/{id}/charges?page={page}&size=1", id, page), token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                    .andExpect(jsonPath("$.content.length()").value(1));
            mockMvc.perform(authenticated(get("/api/batteries/{id}", id), token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(14));
        }
        String cleared = mockMvc.perform(authenticated(put("/api/batteries/{id}", id), token)
                        .content("{" + base + ",\"cycles\":null}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Map<String, Object> unknown = JsonPath.read(cleared, "$");
        assertTrue(unknown.containsKey("cycles"));
        assertNull(unknown.get("cycles"));
        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", id), token)
                        .content("{\"chargedAt\":\"2025-01-03T10:00:00Z\","
                                + "\"capacityCharged\":100,\"cellVoltages\":[3.8]}"))
                .andExpect(status().isCreated());
        String read = mockMvc.perform(authenticated(get("/api/batteries/{id}", id), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Map<String, Object> reloaded = JsonPath.read(read, "$");
        assertTrue(reloaded.containsKey("cycles"));
        assertNull(reloaded.get("cycles"));
        for (int page = 0; page < 3; page++) {
            mockMvc.perform(authenticated(get("/api/batteries/{id}/charges?page={page}&size=1", id, page), token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                    .andExpect(jsonPath("$.content.length()").value(1));
            String afterPage = mockMvc.perform(authenticated(get("/api/batteries/{id}", id), token))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            Map<String, Object> afterPageBattery = JsonPath.read(afterPage, "$");
            assertTrue(afterPageBattery.containsKey("cycles"));
            assertNull(afterPageBattery.get("cycles"));
        }
    }

    @Test
    void batteryListFiltersByNameBeforePaginationAndPreservesResponseContract() throws Exception {
        String admin = loginAdmin();
        String nonce = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String needle = "T36MixedFilter" + nonce;
        long pilotId = createBoundaryResource("/api/pilots", admin,
                Map.of("name", "Battery filter pilot " + nonce));
        List<Long> createdIds = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            String name = "Filter pack " + index + " "
                    + (index % 2 == 0 ? needle : needle.toLowerCase());
            createdIds.add(createBoundaryResource("/api/batteries", admin, Map.of("pilotId", pilotId,
                    "name", name, "cellCount", 1, "capacity", 1000)));
        }
        long otherId = createBoundaryResource("/api/batteries", admin, Map.of("pilotId", pilotId,
                "name", "Unrelated pack " + nonce, "cellCount", 1, "capacity", 1000));

        String unfiltered = mockMvc.perform(authenticated(get("/api/batteries?size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String emptyName = mockMvc.perform(authenticated(get("/api/batteries?size=100").param("name", ""), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String blankName = mockMvc.perform(authenticated(get("/api/batteries?size=100")
                        .param("name", " \t "), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Object unfilteredTotal = JsonPath.read(unfiltered, "$.totalElements");
        Object unfilteredIds = JsonPath.read(unfiltered, "$.content[*].id");
        assertEquals(unfilteredTotal, JsonPath.read(emptyName, "$.totalElements"));
        assertEquals(unfilteredIds, JsonPath.read(emptyName, "$.content[*].id"));
        assertEquals(unfilteredTotal, JsonPath.read(blankName, "$.totalElements"));
        assertEquals(unfilteredIds, JsonPath.read(blankName, "$.content[*].id"));

        List<Map<String, Object>> allRows = new ArrayList<>();
        for (int page = 0;; page++) {
            String response = mockMvc.perform(authenticated(get("/api/batteries?size=100")
                            .param("page", "" + page), admin))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            List<Map<String, Object>> content = JsonPath.read(response, "$.content");
            allRows.addAll(content);
            if (page + 1 >= ((Number) JsonPath.read(response, "$.totalPages")).intValue()) {
                break;
            }
        }
        List<Long> expectedMatchingIds = allRows.stream()
                .filter(row -> String.valueOf(row.get("name")).toLowerCase()
                        .contains(needle.toLowerCase()))
                .map(row -> ((Number) row.get("id")).longValue())
                .toList();
        assertEquals(Set.copyOf(createdIds), Set.copyOf(expectedMatchingIds));
        assertFalse(expectedMatchingIds.contains(otherId));

        Set<String> expectedBatteryProperties = Set.of("id", "pilots", "name", "cellCount", "capacity",
                "cRating", "chargeCRating", "maxDischargeCRating", "manufacturer", "batteryType", "cycles",
                "purchaseDate", "status", "weightGrams", "health");
        String mixedCaseQuery = "  " + needle.toUpperCase() + "  ";
        List<Long> filteredIds = new ArrayList<>();
        List<Integer> pageSizes = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            String response = mockMvc.perform(authenticated(get("/api/batteries?size=2")
                            .param("page", "" + page).param("name", mixedCaseQuery), admin))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(5))
                    .andExpect(jsonPath("$.totalPages").value(3))
                    .andReturn().getResponse().getContentAsString();
            List<Map<String, Object>> content = JsonPath.read(response, "$.content");
            pageSizes.add(content.size());
            filteredIds.addAll(content.stream().map(row -> ((Number) row.get("id")).longValue()).toList());
            for (Map<String, Object> row : content) {
                assertEquals(expectedBatteryProperties, row.keySet());
                assertFalse(((Number) row.get("id")).longValue() == otherId);
                assertTrue(String.valueOf(row.get("name")).toLowerCase().contains(needle.toLowerCase()));
                List<Map<String, Object>> pilots = JsonPath.read(row, "$.pilots");
                assertEquals(1, pilots.size());
                assertEquals(Set.of("id", "name"), pilots.get(0).keySet());
            }
        }
        assertEquals(List.of(2, 2, 1), pageSizes);
        assertEquals(expectedMatchingIds, filteredIds);

        mockMvc.perform(authenticated(get("/api/batteries").param("name", "NoSuchBattery" + nonce), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));

        for (String query : List.of("page=-1", "size=0", "size=101")) {
            mockMvc.perform(authenticated(get("/api/batteries?" + query).param("name", needle), admin))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
        mockMvc.perform(get("/api/batteries").param("name", needle))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        List<Long> firstFilteredPage = filteredIds.subList(0, 2);
        for (String reader : authenticatedReaderTokens(admin)) {
            String response = mockMvc.perform(authenticated(get("/api/batteries?size=2")
                            .param("name", needle), reader))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(5))
                    .andExpect(jsonPath("$.totalPages").value(3))
                    .andReturn().getResponse().getContentAsString();
            List<Number> ids = JsonPath.read(response, "$.content[*].id");
            assertEquals(firstFilteredPage, ids.stream().map(Number::longValue).toList());
        }
    }

    @Test
    void batteryListOpenApiDocumentsOptionalNameFilterAndPreservesResponseContract() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> parameters = JsonPath.read(document,
                "$.paths['/api/batteries'].get.parameters");
        assertEquals(Set.of("page", "size", "name", "sort", "order"),
                parameters.stream().map(parameter -> (String) parameter.get("name")).collect(Collectors.toSet()));
        Map<String, Object> nameParameter = parameters.stream()
                .filter(parameter -> "name".equals(parameter.get("name"))).findFirst().orElseThrow();
        assertEquals("query", nameParameter.get("in"));
        assertEquals(Boolean.FALSE, nameParameter.get("required"));
        Map<?, ?> nameSchema = (Map<?, ?>) nameParameter.get("schema");
        assertEquals("string", nameSchema.get("type"));
        assertFalse(nameSchema.containsKey("nullable"));
        Map<String, Object> sortParameter = parameters.stream()
                .filter(parameter -> "sort".equals(parameter.get("name"))).findFirst().orElseThrow();
        assertEquals("query", sortParameter.get("in"));
        assertEquals(Boolean.FALSE, sortParameter.get("required"));
        Map<?, ?> sortSchema = (Map<?, ?>) sortParameter.get("schema");
        assertEquals("string", sortSchema.get("type"));
        assertFalse(sortSchema.containsKey("format"));
        assertEquals(List.of("name", "cellCount", "capacity", "cycles", "healthScore", "status"),
                sortSchema.get("enum"));
        assertTrue(sortParameter.get("description") instanceof String sortDescription
                && !sortDescription.isBlank());
        Map<String, Object> orderParameter = parameters.stream()
                .filter(parameter -> "order".equals(parameter.get("name"))).findFirst().orElseThrow();
        assertEquals("query", orderParameter.get("in"));
        assertEquals(Boolean.FALSE, orderParameter.get("required"));
        Map<?, ?> orderSchema = (Map<?, ?>) orderParameter.get("schema");
        assertEquals("string", orderSchema.get("type"));
        assertFalse(orderSchema.containsKey("format"));
        assertEquals(List.of("asc", "desc"), orderSchema.get("enum"));
        assertTrue(orderParameter.get("description") instanceof String orderDescription
                && !orderDescription.isBlank());
        assertEquals("#/components/schemas/PageResponseBatteryResponse", JsonPath.read(document,
                "$.paths['/api/batteries'].get.responses['200'].content['application/json'].schema['$ref']"));
        for (String status : List.of("400", "401")) {
            assertEquals("#/components/schemas/ApiErrorResponse", JsonPath.read(document,
                    "$.paths['/api/batteries'].get.responses['" + status
                            + "'].content['application/json'].schema['$ref']"));
        }
        Map<String, Object> batteryResponse = JsonPath.read(document, "$.components.schemas.BatteryResponse");
        Set<String> expectedProperties = Set.of("id", "pilots", "name", "cellCount", "capacity", "cRating",
                "chargeCRating", "maxDischargeCRating", "manufacturer", "batteryType", "cycles",
                "purchaseDate", "status", "weightGrams", "health");
        assertEquals(expectedProperties, ((Map<?, ?>) batteryResponse.get("properties")).keySet());
        assertEquals(expectedProperties, Set.copyOf((List<?>) batteryResponse.get("required")));
    }

    @Test
    void chargeResistanceOpenApiDocumentsOptionalNullableOrderedPositiveReadings() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Map<String, Object>> schemas = JsonPath.read(document, "$.components.schemas");

        assertChargeSchema(schemas.get("ChargeRequest"), Set.of("chargedAt", "capacityCharged", "cellVoltages",
                "cellResistances"), Set.of("chargedAt", "capacityCharged", "cellVoltages"), false);
        assertChargeSchema(schemas.get("ChargeResponse"), Set.of("id", "batteryId", "chargedAt",
                "capacityCharged", "cellVoltages", "cellResistances", "healthScore"), Set.of("id", "batteryId",
                "chargedAt", "capacityCharged", "cellVoltages", "cellResistances", "healthScore"), true);
    }

    @Test
    void chargesAcceptOptionalResistanceRejectInvalidListsAndReturnPersistedHistory() throws Exception {
        String pilotToken = registerPilot("PILOT");
        long pilotId = createBoundaryResource("/api/pilots", pilotToken, Map.of("name", "Resistance Test Pilot"));
        long batteryId = createBoundaryResource("/api/batteries", pilotToken,
                Map.of("pilotId", pilotId, "name", "Resistance Test Pack", "cellCount", 3, "capacity", 2200,
                        "cRating", 45, "purchaseDate", "2025-01-01"));
        chargeRepository.save(new Charge(batteryId, Instant.parse("2024-12-01T10:00:00Z"),
                new BigDecimal("900"), List.of(new BigDecimal("3.7"), new BigDecimal("3.8"),
                        new BigDecimal("3.9")), null));

        String omittedResistance = """
                {"chargedAt":"2025-01-01T10:00:00Z","capacityCharged":1000,
                 "cellVoltages":[3.7,3.8,3.9]}
                """;
        String nullResistance = """
                {"chargedAt":"2025-01-02T10:00:00Z","capacityCharged":1100,
                 "cellVoltages":[3.7,3.8,3.9],"cellResistances":null}
                """;
        for (String request : List.of(omittedResistance, nullResistance)) {
            String created = mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", batteryId), pilotToken)
                            .content(request))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            Map<String, Object> createdCharge = JsonPath.read(created, "$");
            assertTrue(createdCharge.containsKey("cellResistances"));
            assertNull(createdCharge.get("cellResistances"));
        }

        String recorded = mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", batteryId), pilotToken)
                        .content("""
                                {"chargedAt":"2025-01-03T10:00:00Z","capacityCharged":1200,
                                 "cellVoltages":[3.7,3.8,3.9],"cellResistances":[8.25,9.5,10.75]}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertEquals(List.of(new BigDecimal("8.25"), new BigDecimal("9.5"), new BigDecimal("10.75")),
                decimalList(JsonPath.read(recorded, "$.cellResistances")));

        for (String invalidResistances : List.of("[]", "[8.25,9.5]", "[8.25,null,10.75]",
                "[8.25,0,10.75]", "[8.25,-1,10.75]")) {
            String invalidRequest = """
                    {"chargedAt":"2025-02-01T10:00:00Z","capacityCharged":1200,
                     "cellVoltages":[3.7,3.8,3.9],"cellResistances":%s}
                    """.formatted(invalidResistances);
            mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", batteryId), pilotToken)
                            .content(invalidRequest))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", batteryId), pilotToken)
                        .content("""
                                {"chargedAt":"2025-02-02T10:00:00Z","capacityCharged":1200,
                                 "cellVoltages":[3.7,3.8],"cellResistances":[8.25,9.5,10.75]}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(authenticated(get("/api/batteries/{id}", batteryId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(3));
        String history = mockMvc.perform(authenticated(get("/api/batteries/{id}/charges?size=20", batteryId),
                        pilotToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> historyCharges = JsonPath.read(history, "$.content");
        assertEquals(4, historyCharges.size());
        assertTrue(historyCharges.get(0).containsKey("cellResistances"));
        assertNull(historyCharges.get(0).get("cellResistances"), "persisted pre-feature charge has no readings");
        assertTrue(historyCharges.get(1).containsKey("cellResistances"));
        assertNull(historyCharges.get(1).get("cellResistances"), "omitted resistance is represented as null");
        assertTrue(historyCharges.get(2).containsKey("cellResistances"));
        assertNull(historyCharges.get(2).get("cellResistances"), "explicit null resistance is represented as null");
        assertEquals(List.of(new BigDecimal("8.25"), new BigDecimal("9.5"), new BigDecimal("10.75")),
                decimalList((List<?>) historyCharges.get(3).get("cellResistances")));

        String audit = mockMvc.perform(authenticated(get("/api/BATTERIES/{id}/audit?size=100", batteryId),
                        pilotToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> auditEntries = JsonPath.read(audit, "$.content");
        assertEquals(3L, auditEntries.stream().filter(entry -> "BATTERY_CHARGED".equals(entry.get("action"))).count());
    }

    @Test
    void publicChargeApiPreservesCapacityValidationAndPilotAuthorization() throws Exception {
        String managingPilotToken = registerPilot("PILOT");
        long managedPilotId = createBoundaryResource("/api/pilots", managingPilotToken,
                Map.of("name", "Charge Boundary Pilot"));
        long batteryId = createBoundaryResource("/api/batteries", managingPilotToken,
                Map.of("pilotId", managedPilotId, "name", "Charge Boundary Pack", "cellCount", 3, "capacity", 2200,
                        "cRating", 45, "purchaseDate", "2025-01-01"));
        String unrelatedPilotToken = registerPilot("PILOT");
        createBoundaryResource("/api/pilots", unrelatedPilotToken, Map.of("name", "Unrelated Charge Pilot"));
        String adminToken = loginAdmin();
        String validCharge = """
                {"chargedAt":"2025-03-01T10:00:00Z","capacityCharged":1200,
                 "cellVoltages":[3.7,3.8,3.9]}
                """;
        String auditBefore = batteryChargeAudit(managingPilotToken, batteryId);

        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", batteryId), managingPilotToken)
                        .content("""
                                {"chargedAt":"2025-03-01T10:00:00Z","capacityCharged":0.00,
                                 "cellVoltages":[3.7,3.8,3.9]}
                                """))
                .andExpect(status().isBadRequest());
        assertNoChargeSideEffects(managingPilotToken, batteryId, auditBefore);

        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", batteryId), unrelatedPilotToken)
                        .content(validCharge))
                .andExpect(status().isForbidden());
        assertNoChargeSideEffects(managingPilotToken, batteryId, auditBefore);

        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", batteryId), adminToken)
                        .content(validCharge))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.capacityCharged").value(1200));
        mockMvc.perform(authenticated(get("/api/batteries/{id}", batteryId), managingPilotToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cycles").value(1));
        String history = mockMvc.perform(authenticated(get("/api/batteries/{id}/charges?size=100", batteryId),
                        managingPilotToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> charges = JsonPath.read(history, "$.content");
        assertEquals(1, charges.size());
        assertEquals(0, new BigDecimal("1200").compareTo(
                new BigDecimal(charges.get(0).get("capacityCharged").toString())));

        String auditAfter = batteryChargeAudit(managingPilotToken, batteryId);
        List<Map<String, Object>> auditEntries = JsonPath.read(auditAfter, "$.content");
        List<Map<String, Object>> chargeEvents = auditEntries.stream()
                .filter(entry -> "BATTERY_CHARGED".equals(entry.get("action"))).toList();
        assertEquals(1, chargeEvents.size());
        assertEquals("test-admin", chargeEvents.get(0).get("actorUsername"));
    }

    @Test
    @Transactional
    void publicHttpPreservesNonblankPositiveAndPaginationBoundaries() throws Exception {
        String token = loginAdmin();
        long pilotId = createBoundaryResource("/api/pilots", token, Map.of("name", "x"));
        Map<String, Object> nullableDescription = new LinkedHashMap<>();
        nullableDescription.put("name", "nullable description");
        nullableDescription.put("description", null);
        mockMvc.perform(authenticated(post("/api/pilots"), token).content(json(nullableDescription)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value(org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(authenticated(post("/api/pilots"), token)
                        .content(json(Map.of("name", "text description", "description", "A valid description."))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("A valid description."));
        Map<String, Object> oversizedDescription = new LinkedHashMap<>();
        oversizedDescription.put("name", "oversized description");
        oversizedDescription.put("description", "x".repeat(2001));
        String oversizedDescriptionResponse = mockMvc.perform(authenticated(post("/api/pilots"), token)
                        .content(json(oversizedDescription)))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertStandardFieldError(oversizedDescriptionResponse, "description");
        Map<String, Object> model = Map.of("pilotId", pilotId, "name", "x", "status", "READY", "type", "OTHER");
        long modelId = createBoundaryResource("/api/models", token, model);
        Map<String, Object> airfield = Map.of("name", "x", "latitude", 0, "longitude", 0);
        long airfieldId = createBoundaryResource("/api/airfields", token, airfield);
        Map<String, Object> battery = Map.of("pilotId", pilotId, "name", "x", "cellCount", 1,
                "capacity", 0.01, "cRating", 0.01, "purchaseDate", "2025-01-01");
        long batteryId = createBoundaryResource("/api/batteries", token, battery);
        Map<String, Object> flight = Map.of("pilotId", pilotId, "modelId", modelId, "airfieldId", airfieldId,
                "batteryIds", List.of(batteryId), "takeoffAt", "2025-01-01T00:00:00Z", "durationSeconds", 1);
        long flightId = createBoundaryResource("/api/flights", token, flight);
        long maintenanceId = createBoundaryResource("/api/models/" + modelId + "/maintenance", token,
                Map.of("date", "2025-01-01", "testEntry", false));
        Map<String, Long> targets = Map.of("pilots", pilotId, "models", modelId, "airfields", airfieldId,
                "batteries", batteryId, "flights", flightId, "maintenance", maintenanceId);
        assertTextBoundaries("/api/pilots", pilotId, token, Map.of("name", "x"), "name", 120);
        assertTextBoundaries("/api/models", modelId, token, model, "name", 120);
        assertTextBoundaries("/api/airfields", airfieldId, token, airfield, "name", 120);
        assertTextBoundaries("/api/batteries", batteryId, token, battery, "name", 120);
        assertPositiveBoundaries("/api/batteries", batteryId, token, battery, "cellCount");
        assertPositiveBoundaries("/api/flights", flightId, token, flight, "durationSeconds");
        List<String> pagedRoutes = new java.util.ArrayList<>(List.of("/api/users", "/api/pilots", "/api/models",
                "/api/airfields", "/api/batteries", "/api/flights", "/api/batteries/" + batteryId + "/charges",
                "/api/models/" + modelId + "/maintenance"));
        for (Map.Entry<String, Long> target : targets.entrySet()) {
            String route = "/api/" + target.getKey() + "/" + target.getValue();
            assertTextBoundaries(route + "/comments", null, token, Map.of("text", "x"), "text", 2000);
            pagedRoutes.add(route + "/comments");
            pagedRoutes.add(route + "/audit");
        }
        for (String route : pagedRoutes) {
            mockMvc.perform(authenticated(get(route), token)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20));
            for (int page : new int[] {0, 1}) {
                for (int size : new int[] {1, 100}) {
                    mockMvc.perform(authenticated(get(route).param("page", "" + page).param("size", "" + size), token))
                            .andExpect(status().isOk()).andExpect(jsonPath("$.page").value(page))
                            .andExpect(jsonPath("$.size").value(size));
                }
            }
            for (String query : List.of("?page=-1", "?size=0", "?size=-1", "?size=101")) {
                mockMvc.perform(authenticated(get(route + query), token)).andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.status").value(400));
            }
        }
        for (String suffix : List.of("comments", "audit")) {
            mockMvc.perform(authenticated(get("/api/unsupported/1/" + suffix), token))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Unsupported entity type"));
            mockMvc.perform(authenticated(get("/api/PILOTS/" + pilotId + "/" + suffix), token))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(authenticated(post("/api/unsupported/1/comments"), token).content("{\"text\":\"x\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Unsupported entity type"));
        mockMvc.perform(authenticated(post("/api/PILOTS/" + pilotId + "/comments"), token).content("{\"text\":\"x\"}"))
                .andExpect(status().isCreated());

        assertNamedTextMutationBoundaries("/api/pilots", pilotId, token,
                Map.of("name", "pilot"), Map.of("name", "pilot"), "name", 120);
        assertNamedTextMutationBoundaries("/api/models", modelId, token, model,
                Map.of("name", "updated model", "status", "READY", "type", "OTHER"), "name", 120);
        assertNamedTextMutationBoundaries("/api/batteries", batteryId, token, battery,
                Map.of("pilotId", pilotId, "name", "battery", "cellCount", 1,
                        "capacity", 0.01, "cRating", 0.01, "purchaseDate", "2025-01-01"),
                "name", 120);
        assertNamedTextMutationBoundaries("/api/airfields", airfieldId, token, airfield,
                Map.of("name", "airfield", "latitude", 0, "longitude", 0), "name", 120);
        for (Map.Entry<String, Long> target : targets.entrySet()) {
            String route = "/api/" + target.getKey() + "/" + target.getValue() + "/comments";
            assertNamedTextCreateBoundaries(route, token, Map.of("text", "comment"), "text", 2000);
        }
    }

    private void assertNamedTextMutationBoundaries(String route, long resourceId, String token,
            Map<String, Object> createBody, Map<String, Object> updateBody, String field, int max) throws Exception {
        assertNamedTextCreateBoundaries(route, token, createBody, field, max);
        for (Object invalid : new Object[] {MissingField.VALUE, null, "", " ", "\t\n", "\u2003", "\u001c",
                "x".repeat(max + 1)}) {
            Map<String, Object> body = new LinkedHashMap<>(updateBody);
            if (invalid == MissingField.VALUE) {
                body.remove(field);
            } else {
                body.put(field, invalid);
            }
            assertNamedTextRejection(put(route + "/" + resourceId), token, body, field);
        }
        for (String accepted : List.of("x", "\n representative \n", "x".repeat(max))) {
            Map<String, Object> body = new LinkedHashMap<>(updateBody);
            body.put(field, accepted);
            assertNamedTextSuccess(put(route + "/" + resourceId), token, body, field, accepted, 200);
        }
    }

    private void assertNamedTextCreateBoundaries(String route, String token, Map<String, Object> validBody,
            String field, int max) throws Exception {
        for (Object invalid : new Object[] {MissingField.VALUE, null, "", " ", "\t\n", "\u2003", "\u001c",
                "x".repeat(max + 1)}) {
            Map<String, Object> body = new LinkedHashMap<>(validBody);
            if (invalid == MissingField.VALUE) {
                body.remove(field);
            } else {
                body.put(field, invalid);
            }
            assertNamedTextRejection(post(route), token, body, field);
        }
        for (String accepted : List.of("x", "\n representative \n", "x".repeat(max))) {
            Map<String, Object> body = new LinkedHashMap<>(validBody);
            body.put(field, accepted);
            assertNamedTextSuccess(post(route), token, body, field, accepted, 201);
        }
    }

    private void assertNamedTextRejection(MockHttpServletRequestBuilder request, String token,
            Map<String, Object> body, String field) throws Exception {
        String response = mockMvc.perform(authenticated(request, token).content(json(body)))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertStandardFieldError(response, field);
    }

    private void assertNamedTextSuccess(MockHttpServletRequestBuilder request, String token,
            Map<String, Object> body, String field, String value, int expectedStatus) throws Exception {
        mockMvc.perform(authenticated(request, token).content(json(body)))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$." + field).value(value));
    }

    private void assertStandardFieldError(String response, String field) {
        Object timestamp = JsonPath.read(response, "$.timestamp");
        Object error = JsonPath.read(response, "$.error");
        Object message = JsonPath.read(response, "$.message");
        Object statusValue = JsonPath.read(response, "$.status");
        Object fieldErrors = JsonPath.read(response, "$.fieldErrors");
        assertTrue(timestamp instanceof String && !((String) timestamp).isBlank());
        assertNotNull(Instant.parse((String) timestamp));
        assertEquals(400, ((Number) statusValue).intValue());
        assertTrue(error instanceof String && !((String) error).isBlank());
        assertTrue(message instanceof String && !((String) message).isBlank());
        assertTrue(fieldErrors instanceof Map<?, ?>);
        assertTrue(((Map<?, ?>) fieldErrors).containsKey(field), field);
        Object fieldError = ((Map<?, ?>) fieldErrors).get(field);
        assertTrue(fieldError instanceof String && !((String) fieldError).isBlank(), field);
    }

    private void assertExactSchemaLength(Map<String, Object> property, String lengthField, int expected,
            String context) {
        Object value = property.get(lengthField);
        assertTrue(value instanceof Number, context + "." + lengthField + " is numeric");
        BigDecimal actual = new BigDecimal(value.toString());
        assertEquals(0, actual.compareTo(BigDecimal.valueOf(expected)),
                context + "." + lengthField + " exact value");
    }

    private enum MissingField {
        VALUE
    }

    private long createBoundaryResource(String route, String token, Map<String, Object> body) throws Exception {
        return id(mockMvc.perform(authenticated(post(route), token).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private TestUser registerNamedPilot(String prefix) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(registrationBody(username, "PilotPassword123!"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new TestUser(username, JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue());
    }

    private Map<String, Object> registrationBody(String username, String password) {
        return new LinkedHashMap<>(Map.of("name", username, "username", username, "email",
                "synthetic-" + username + "@example.org", "password", password));
    }

    private TestUser loginNamedUser(String username, long userId) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", "PilotPassword123!"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new TestUser(username, JsonPath.read(response, "$.token"), userId);
    }

    private void assignManager(String admin, long pilotId, long userId) throws Exception {
        mockMvc.perform(authenticated(post("/api/pilots/{id}/managers", pilotId), admin)
                        .content("{\"userId\":" + userId + "}"))
                .andExpect(status().isOk());
    }

    private long createFlight(String token, long pilotId, long airfieldId, long modelId, Long batteryId,
            String event) throws Exception {
        List<Long> batteryIds = batteryId == null ? List.of() : List.of(batteryId);
        String response = mockMvc.perform(authenticated(post("/api/flights"), token)
                        .content(json(flightBody(pilotId, airfieldId, modelId, batteryIds, event))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private Map<String, Object> flightBody(long pilotId, long airfieldId, long modelId, List<Long> batteryIds,
            String event) {
        return Map.of("pilotId", pilotId, "airfieldId", airfieldId, "modelId", modelId,
                "batteryIds", batteryIds, "takeoffAt", Instant.now()
                        .plusSeconds(FLIGHT_START_SEQUENCE.getAndIncrement() * 600).toString(),
                "durationSeconds", 480, "event", event);
    }

    private String readFlight(String token, long flightId) throws Exception {
        return mockMvc.perform(authenticated(get("/api/flights/{id}", flightId), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private List<String> readFlightAudit(String token, long flightId) throws Exception {
        List<String> pages = new java.util.ArrayList<>();
        int expectedPages = -1;
        int expectedEntries = -1;
        int observedEntries = 0;
        for (int page = 0; expectedPages < 0 || page < expectedPages; page++) {
            String response = mockMvc.perform(authenticated(
                            get("/api/flights/{id}/audit", flightId).param("page", "" + page).param("size", "1"),
                            token))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            Number responsePage = JsonPath.read(response, "$.page");
            Number totalPages = JsonPath.read(response, "$.totalPages");
            Number totalElements = JsonPath.read(response, "$.totalElements");
            Object content = JsonPath.read(response, "$.content");
            assertEquals(page, responsePage.intValue(), "Audit response page must match the requested page");
            assertTrue(totalPages.intValue() > 0, "A recorded flight must have at least one audit page");
            assertTrue(content instanceof List<?>, "Audit content must be an array");
            List<?> entries = (List<?>) content;
            assertTrue(entries.size() <= 1, "The preservation helper intentionally traverses one entry per page");
            if (expectedPages < 0) {
                expectedPages = totalPages.intValue();
                expectedEntries = totalElements.intValue();
            }
            assertEquals(expectedPages, totalPages.intValue(), "Audit page count must remain stable during traversal");
            assertEquals(expectedEntries, totalElements.intValue(),
                    "Audit total must remain stable during traversal");
            observedEntries += entries.size();
            pages.add(response);
        }
        assertEquals(expectedEntries, observedEntries, "Every audit entry must be traversed");
        return pages;
    }

    private List<Map<String, Object>> readFlightAuditEntries(String token, long flightId) throws Exception {
        List<Map<String, Object>> entries = new java.util.ArrayList<>();
        for (String page : readFlightAudit(token, flightId)) {
            List<Map<String, Object>> pageEntries = JsonPath.read(page, "$.content");
            entries.addAll(pageEntries);
        }
        return entries;
    }

    private void assertNewFlightCorrectionAudit(List<Map<String, Object>> previousEntries, String reader,
            long flightId, String expectedActor) throws Exception {
        Set<Long> previousIds = previousEntries.stream()
                .map(entry -> ((Number) entry.get("id")).longValue()).collect(Collectors.toSet());
        List<Map<String, Object>> newEntries = readFlightAuditEntries(reader, flightId).stream()
                .filter(entry -> entry.get("id") instanceof Number)
                .filter(entry -> !previousIds.contains(((Number) entry.get("id")).longValue()))
                .toList();
        assertEquals(1, newEntries.size(), "One correction operation must add exactly one flight audit entry");
        Map<String, Object> created = newEntries.getFirst();
        assertEquals("FLIGHT_CORRECTED", created.get("action"));
        assertEquals(expectedActor, created.get("actorUsername"));
        assertEquals("Flight corrected", created.get("summary"));
        long auditId = ((Number) created.get("id")).longValue();
        AuditEntry persisted = auditEntryRepository.findById(auditId).orElseThrow();
        assertEquals(EntityType.FLIGHT, persisted.getEntityType());
        assertEquals(flightId, persisted.getEntityId());
        assertEquals(expectedActor, persisted.getActorUsername());
        assertEquals("FLIGHT_CORRECTED", persisted.getAction());
    }

    private String readBattery(String token, long batteryId) throws Exception {
        return mockMvc.perform(authenticated(get("/api/batteries/{id}", batteryId), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private List<String> readBatteries(String token, List<Long> batteryIds) throws Exception {
        List<String> batteries = new java.util.ArrayList<>();
        for (Long batteryId : batteryIds) {
            batteries.add(readBattery(token, batteryId));
        }
        return batteries;
    }

    private void assertRejectedCorrectionWithoutSideEffects(String trigger, String token, int expectedStatus, long flightId,
            String reader, long batteryId, Map<String, Object> body) throws Exception {
        assertRejectedCorrectionWithoutSideEffects(trigger, token, expectedStatus, flightId, reader,
                List.of(batteryId), body);
    }

    private void assertRejectedCorrectionWithoutSideEffects(String trigger, String token, int expectedStatus,
            long flightId,
            String reader, List<Long> batteryIds, Map<String, Object> body) throws Exception {
        assertRejectedCorrectionRequestWithoutSideEffects(trigger, token, expectedStatus, flightId, reader, batteryIds,
                json(body));
    }

    private void assertRejectedCorrectionRequestWithoutSideEffects(String trigger, String token, int expectedStatus,
            long flightId, String reader, List<Long> batteryIds, String body) throws Exception {
        String flightBefore = readFlight(reader, flightId);
        List<String> auditBefore = readFlightAudit(reader, flightId);
        List<AuditState> completeAuditBefore = auditState();
        List<String> batteriesBefore = new java.util.ArrayList<>();
        for (Long batteryId : batteryIds) {
            batteriesBefore.add(readBattery(reader, batteryId));
        }
        MockHttpServletRequestBuilder request = put("/api/flights/{id}", flightId);
        if (token != null) {
            request = authenticated(request, token);
        } else {
            request.contentType(MediaType.APPLICATION_JSON);
        }
        String rejection = mockMvc.perform(request.content(body))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        recordCorrectionResponseTrigger(trigger, expectedStatus);
        assertStandardCorrectionErrorShape(rejection, expectedStatus);
        assertEquals(flightBefore, readFlight(reader, flightId), "Rejected correction preserves full flight response");
        assertEquals(auditBefore, readFlightAudit(reader, flightId),
                "Rejected correction preserves every page and entry of audit history");
        assertEquals(completeAuditBefore, auditState(),
                "Rejected correction preserves every persisted audit resource and actor");
        List<String> batteriesAfter = new java.util.ArrayList<>();
        for (Long batteryId : batteryIds) {
            batteriesAfter.add(readBattery(reader, batteryId));
        }
        assertEquals(batteriesBefore, batteriesAfter, "Rejected correction preserves battery state and cycles");
    }

    private void assertStandardCorrectionErrorShape(String response, int expectedStatus) {
        Object timestampNode = JsonPath.read(response, "$.timestamp");
        Object statusNode = JsonPath.read(response, "$.status");
        Object errorNode = JsonPath.read(response, "$.error");
        Object messageNode = JsonPath.read(response, "$.message");
        Object fieldErrorsNode = JsonPath.read(response, "$.fieldErrors");
        assertTrue(timestampNode instanceof String && !((String) timestampNode).isBlank(),
                "Every standard flight-correction error response includes a timestamp string");
        assertNotNull(Instant.parse((String) timestampNode),
                "The standard flight-correction error timestamp is an ISO-8601 instant");
        assertTrue(statusNode instanceof Number);
        assertEquals(expectedStatus, ((Number) statusNode).intValue());
        assertTrue(errorNode instanceof String && !((String) errorNode).isBlank());
        assertTrue(messageNode instanceof String && !((String) messageNode).isBlank());
        assertTrue(fieldErrorsNode instanceof Map<?, ?>);
    }

    private record TestUser(String username, String token, long userId) {
    }

    private record ValidCorrection(String token, String actor, List<Long> batteryIds, String takeoffAt,
            int durationSeconds, String event) {
    }

    private record AuditState(Long id, EntityType entityType, Long entityId, String actorUsername,
            String action, String summary, Instant createdAt) {
    }

    private List<AuditState> auditState() {
        return auditEntryRepository.findAll().stream()
                .map(entry -> new AuditState(entry.getId(), entry.getEntityType(), entry.getEntityId(),
                        entry.getActorUsername(), entry.getAction(), entry.getSummary(), entry.getCreatedAt()))
                .sorted((first, second) -> Long.compare(first.id(), second.id()))
                .toList();
    }

    private void assertNoChargeSideEffects(String token, long batteryId, String auditBefore) throws Exception {
        mockMvc.perform(authenticated(get("/api/batteries/{id}", batteryId), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cycles").value(0));
        String history = mockMvc.perform(authenticated(get("/api/batteries/{id}/charges?size=100", batteryId), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andReturn().getResponse().getContentAsString();
        assertTrue(((List<?>) JsonPath.read(history, "$.content")).isEmpty());

        String auditAfter = batteryChargeAudit(token, batteryId);
        assertEquals(auditBefore, auditAfter, "rejected charge must not change public battery audit history");
        List<Map<String, Object>> auditEntries = JsonPath.read(auditAfter, "$.content");
        assertFalse(auditEntries.stream().anyMatch(entry -> "BATTERY_CHARGED".equals(entry.get("action"))));
    }

    private String batteryChargeAudit(String token, long batteryId) throws Exception {
        return mockMvc.perform(authenticated(get("/api/BATTERIES/{id}/audit?size=100", batteryId), token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @SuppressWarnings("unchecked")
    private void assertChargeSchema(Map<String, Object> schema, Set<String> expectedProperties,
            Set<String> expectedRequired, boolean response) {
        Map<String, Map<String, Object>> properties = (Map<String, Map<String, Object>>) schema.get("properties");
        assertEquals(expectedProperties, properties.keySet());
        assertEquals(expectedRequired, Set.copyOf((List<String>) schema.getOrDefault("required", List.of())));
        properties.forEach((name, property) -> {
            Object type = property.get("type");
            if (name.equals("cellResistances")) {
                assertEquals(List.of("array", "null"), type);
                assertEquals(1, ((Number) property.get("minItems")).intValue());
                Map<String, Object> items = (Map<String, Object>) property.get("items");
                assertEquals("number", items.get("type"));
                Map<String, Object> nonPositive = (Map<String, Object>) items.get("not");
                assertEquals("number", nonPositive.get("type"));
                assertEquals(0, ((Number) nonPositive.get("maximum")).intValue());
                String description = ((String) property.get("description")).toLowerCase();
                assertTrue(description.contains("milliohm"));
                assertTrue(description.contains("positive"));
                assertTrue(description.contains(response ? "ordered" : "all cells or none"));
            } else if (name.equals("healthScore")) {
                assertEquals(List.of("integer", "null"), type);
                assertEquals("int32", property.get("format"));
                assertEquals(0, ((Number) property.get("minimum")).intValue());
                assertEquals(100, ((Number) property.get("maximum")).intValue());
                assertTrue(((String) property.get("description")).contains("0 to 100"));
            } else if (type instanceof List<?> types) {
                assertFalse(types.contains("null"), name + " is non-nullable");
            }
        });
        if (response) {
            assertEquals(expectedProperties, expectedRequired);
        }
    }

    private List<BigDecimal> decimalList(List<?> values) {
        return values.stream().map(value -> new BigDecimal(((Number) value).toString())).toList();
    }

    private void assertOperationResponses(String document, String operationPath, Set<String> expectedCodes) {
        Map<String, Object> responses = JsonPath.read(document, operationPath + ".responses");
        assertEquals(expectedCodes, responses.keySet(), operationPath + " response codes");
        for (String code : List.of("400", "401", "403", "404", "409")) {
            if (expectedCodes.contains(code)) {
                assertEquals("#/components/schemas/ApiErrorResponse",
                        JsonPath.read(document, operationPath + ".responses['" + code
                                + "'].content['application/json'].schema['$ref']"),
                        operationPath + " " + code + " schema");
            }
        }
    }

    private void assertBackupModeParameter(String document, String operationPath) {
        List<Map<String, Object>> parameters = JsonPath.read(document, operationPath + ".parameters");
        Map<String, Object> mode = parameters.stream()
                .filter(parameter -> "mode".equals(parameter.get("name")))
                .findFirst().orElseThrow();
        assertEquals("mode", mode.get("name"));
        assertEquals("query", mode.get("in"));
        assertEquals(Boolean.FALSE, mode.get("required"));
        Map<String, Object> schema = (Map<String, Object>) mode.get("schema");
        assertEquals("string", schema.get("type"));
        assertEquals(List.of("merge", "replace"), schema.get("enum"));
        assertEquals("merge", schema.get("default"));
        assertFalse(schema.containsKey("format"));
    }

    private void assertTextBoundaries(String route, Long resourceId, String token, Map<String, Object> body,
            String field, int max) throws Exception {
        for (String accepted : List.of("x", "x".repeat(max), "\n x \n", "\u00a0")) {
            assertBoundaryMutation(route, resourceId, token, body, field, accepted, true);
        }
        for (String rejected : List.of("", " ", "\t\n", "\u2003", "\u001c", "x".repeat(max + 1))) {
            assertBoundaryMutation(route, resourceId, token, body, field, rejected, false);
        }
        assertBoundaryMutation(route, resourceId, token, body, field, null, false);
    }

    private void assertPositiveBoundaries(String route, long resourceId, String token, Map<String, Object> body,
            String field) throws Exception {
        for (int accepted : new int[] {1, Integer.MAX_VALUE}) {
            assertBoundaryMutation(route, resourceId, token, body, field, accepted, true);
        }
        for (Integer rejected : new Integer[] {0, -1, null}) {
            assertBoundaryMutation(route, resourceId, token, body, field, rejected, false);
        }
    }

    private void assertBoundaryMutation(String route, Long resourceId, String token, Map<String, Object> body,
            String field, Object value, boolean accepted) throws Exception {
        Map<String, Object> changed = new LinkedHashMap<>(body);
        changed.put(field, value);
        List<MockHttpServletRequestBuilder> requests = new java.util.ArrayList<>(List.of(post(route)));
        if (resourceId != null) {
            requests.add(put(route + "/" + resourceId));
        }
        for (MockHttpServletRequestBuilder request : requests) {
            Map<String, Object> requestBody = new LinkedHashMap<>(changed);
            if (route.equals("/api/flights")) {
                requestBody.put("takeoffAt", Instant.now()
                        .plusSeconds(FLIGHT_START_SEQUENCE.getAndIncrement() * 3_000_000_000L).toString());
            }
            var result = mockMvc.perform(authenticated(request, token).content(json(requestBody)));
            if (accepted) {
                result.andExpect(status().is2xxSuccessful()).andExpect(jsonPath("$." + field).value(value));
            } else {
                result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.fieldErrors." + field).exists());
            }
        }
    }

    private String json(Map<String, Object> body) {
        return com.jayway.jsonpath.Configuration.defaultConfiguration().jsonProvider().toJson(body);
    }

    @Test
    void publicHttpPreservesAuthenticationTextBoundaries() throws Exception {
        for (int length : new int[] {3, 64}) {
            String username = length == 3 ? "t2x" : UUID.randomUUID().toString().replace("-", "") + "x".repeat(32);
            String password = "x".repeat(8);
            String body = json(registrationBody(username, password));
            mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isCreated());
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", username, "password", password))))
                    .andExpect(status().isOk());
        }
        for (String password : List.of("       x", "\u00a0".repeat(8))) {
            String username = "auth" + UUID.randomUUID();
            String body = json(registrationBody(username, password));
            mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isCreated());
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", username, "password", password))))
                    .andExpect(status().isOk());
        }
        String email254 = "a".repeat(254 - "@example.org".length()) + "@example.org";
        assertEquals(254, email254.length());
        for (String email : List.of("a@b.co", email254)) {
            String username = "mail" + UUID.randomUUID().toString().replace("-", "");
            Map<String, Object> body = new LinkedHashMap<>(registrationBody(username, "xxxxxxxx"));
            body.put("email", email);
            mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(body)))
                    .andExpect(status().isCreated());
        }
        String email255 = "a".repeat(255 - "@example.org".length()) + "@example.org";
        assertEquals(255, email255.length());
        Map<String, Object> overlongEmailBody = new LinkedHashMap<>(registrationBody(
                "over" + UUID.randomUUID().toString().replace("-", ""), "xxxxxxxx"));
        overlongEmailBody.put("email", email255);
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(overlongEmailBody)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.email").exists());
        for (String field : List.of("username", "password")) {
            List<String> rejected = new java.util.ArrayList<>(List.of("", " ", "\t\n", "\u2003"));
            rejected.add("x".repeat(field.equals("username") ? 2 : 7));
            rejected.add("x".repeat(field.equals("username") ? 65 : 101));
            rejected.add(" ".repeat(field.equals("username") ? 3 : 8));
            for (String value : rejected) {
                String username = "auth" + UUID.randomUUID();
                Map<String, Object> body = new LinkedHashMap<>(registrationBody(username, "xxxxxxxx"));
                body.put(field, value);
                mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(body)))
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors." + field).exists());
            }
            for (String value : List.of("x", "\n x \n", "\u00a0")) {
                Map<String, Object> body = new LinkedHashMap<>(Map.of("username", "nonexistent", "password", "x"));
                body.put(field, value);
                mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                                .content(json(body)))
                        .andExpect(status().isUnauthorized());
            }
            for (String value : List.of("", " ", "\t\n", "\u2003")) {
                Map<String, Object> body = new LinkedHashMap<>(Map.of("username", "nonexistent", "password", "x"));
                body.put(field, value);
                mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json(body)))
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors." + field).exists());
            }
            for (String route : List.of("/api/auth/register", "/api/auth/login")) {
                String username = "nonexistent" + UUID.randomUUID();
                Map<String, Object> body = new LinkedHashMap<>(registrationBody(username, "xxxxxxxx"));
                body.put(field, null);
                mockMvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content(json(body)))
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors." + field).exists());
            }
        }
    }

    @Test
    void flightListOpenApiDocumentsExactlyTheOptionalQueryParameters() throws Exception {
        String openApi = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> parameters = JsonPath.read(openApi, "$.paths['/api/flights'].get.parameters");

        assertEquals(Set.of("pilotId", "modelId", "airfieldId", "batteryId", "search", "fromDate", "toDate", "page",
                        "size", "sort", "order"),
                parameters.stream().map(parameter -> parameter.get("name")).collect(Collectors.toSet()));
        parameters.forEach(parameter -> {
            String name = (String) parameter.get("name");
            assertEquals("query", parameter.get("in"), name + " parameter location");
            assertEquals(Boolean.FALSE, parameter.get("required"), name + " parameter required");
        });
        assertFalse(parameters.stream().anyMatch(parameter -> "filters".equals(parameter.get("name"))));
        assertFalse(parameters.stream().anyMatch(parameter -> Boolean.TRUE.equals(parameter.get("required"))));
        assertEquals(Map.ofEntries(
                        Map.entry("pilotId", List.of("integer", "int64")),
                        Map.entry("modelId", List.of("integer", "int64")),
                        Map.entry("airfieldId", List.of("integer", "int64")),
                        Map.entry("batteryId", List.of("integer", "int64")),
                        Map.entry("search", java.util.Arrays.asList("string", null)),
                        Map.entry("fromDate", List.of("string", "date")),
                        Map.entry("toDate", List.of("string", "date")),
                        Map.entry("page", List.of("integer", "int32")),
                        Map.entry("size", List.of("integer", "int32")),
                        Map.entry("sort", java.util.Arrays.asList("string", null)),
                        Map.entry("order", java.util.Arrays.asList("string", null))),
                parameters.stream().collect(Collectors.toMap(
                        parameter -> (String) parameter.get("name"),
                        parameter -> {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> schema = (Map<String, Object>) parameter.get("schema");
                            return java.util.Arrays.asList(schema.get("type"), schema.get("format"));
                        })));
        Map<String, Object> sortParameter = parameters.stream()
                .filter(parameter -> "sort".equals(parameter.get("name"))).findFirst().orElseThrow();
        Map<?, ?> sortSchema = (Map<?, ?>) sortParameter.get("schema");
        assertEquals(List.of("pilotName", "modelName", "takeoffAt", "durationSeconds", "takeoffLandingCount"),
                sortSchema.get("enum"));
        assertTrue(sortParameter.get("description") instanceof String sortDescription
                && !sortDescription.isBlank());
        Map<String, Object> orderParameter = parameters.stream()
                .filter(parameter -> "order".equals(parameter.get("name"))).findFirst().orElseThrow();
        Map<?, ?> orderSchema = (Map<?, ?>) orderParameter.get("schema");
        assertEquals(List.of("asc", "desc"), orderSchema.get("enum"));
        assertTrue(orderParameter.get("description") instanceof String orderDescription
                && !orderDescription.isBlank());
    }

    @Test
    void modelSharingOpenApiDocumentsAssociationRequestResponseAndFilterContract() throws Exception {
        String openApi = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertOperationMetadata(openApi, "/api/models", "get", "Models", "List models", "list_1");
        assertOperationMetadata(openApi, "/api/models/{id}", "get", "Models", "Get a model", "get_1");
        assertOperationMetadata(openApi, "/api/models/{id}/pilots", "post", "Models",
                "Associate an existing pilot with a model (administrator only)", "addPilot");
        assertOperationMetadata(openApi, "/api/models/{id}/pilots/{pilotId}", "delete", "Models",
                "Remove a pilot association from a model (administrator only)", "removePilot");
        List<Map<String, Object>> modelParameters = JsonPath.read(openApi,
                "$.paths['/api/models'].get.parameters");
        Map<String, Object> pilotFilter = modelParameters.stream()
                .filter(parameter -> "pilotId".equals(parameter.get("name"))).findFirst().orElseThrow();
        assertEquals("query", pilotFilter.get("in"));
        assertEquals(Boolean.FALSE, pilotFilter.get("required"));
        assertEquals(List.of("integer", "int64"), schemaTypeAndFormat(pilotFilter));

        assertAssociationPathParameter(openApi, "/api/models/{id}/pilots", "post", "id");
        assertAssociationPathParameter(openApi, "/api/models/{id}/pilots/{pilotId}", "delete", "id");
        assertAssociationPathParameter(openApi, "/api/models/{id}/pilots/{pilotId}", "delete", "pilotId");
        assertOperationResponses(openApi, "$.paths['/api/models/{id}/pilots'].post",
                Set.of("200", "400", "401", "403", "404", "409"));
        assertOperationResponses(openApi, "$.paths['/api/models/{id}/pilots/{pilotId}'].delete",
                Set.of("204", "400", "401", "403", "404", "409"));

        Map<String, Object> schemas = JsonPath.read(openApi, "$.components.schemas");
        Map<?, ?> modelResponse = (Map<?, ?>) schemas.get("ModelResponse");
        Map<?, ?> modelProperties = (Map<?, ?>) modelResponse.get("properties");
        Set<String> modelResponseFields = Set.of("id", "name", "buildDate", "status", "type", "imageUrl",
                "pilots", "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                "sourceUrl", "notes", "flightCount", "totalDurationSeconds");
        assertEquals(modelResponseFields, modelProperties.keySet());
        assertFalse(modelProperties.containsKey("pilotId"));
        assertEquals(modelResponseFields, Set.copyOf((List<?>) modelResponse.get("required")));
        Map<?, ?> guideProperty = (Map<?, ?>) modelProperties.get("batteryCompatibility");
        assertNullableSchema(guideProperty, "ModelResponse.batteryCompatibility");
        List<?> guideAlternatives = (List<?>) guideProperty.get("anyOf");
        assertTrue(guideAlternatives.stream().anyMatch(alternative -> alternative instanceof Map<?, ?> schema
                && "#/components/schemas/BatteryCompatibilityResponse".equals(schema.get("$ref"))));
        Map<?, ?> modelPilots = (Map<?, ?>) modelProperties.get("pilots");
        assertEquals("array", modelPilots.get("type"));
        assertFalse(modelPilots.containsKey("nullable"));
        Map<?, ?> modelPilotsItems = (Map<?, ?>) modelPilots.get("items");
        assertEquals("#/components/schemas/ModelPilotResponse", modelPilotsItems.get("$ref"));
        Map<?, ?> modelDate = (Map<?, ?>) modelProperties.get("buildDate");
        assertEquals(List.of("string", "null"), modelDate.get("type"));
        for (String field : Set.of("id", "name", "status", "type", "imageUrl", "flightCount",
                "totalDurationSeconds")) {
            Object type = ((Map<?, ?>) modelProperties.get(field)).get("type");
            assertFalse(type instanceof List<?> types && types.contains("null"), "ModelResponse." + field);
        }
        Map<?, ?> pilotSummaries = (Map<?, ?>) modelProperties.get("pilots");
        Map<?, ?> pilotItem = (Map<?, ?>) pilotSummaries.get("items");
        Map<?, ?> pilotSchema = (Map<?, ?>) schemas.get("ModelPilotResponse");
        assertEquals(Set.of("id", "name"), Set.copyOf((List<?>) pilotSchema.get("required")));
        assertEquals(Set.of("id", "name"), ((Map<?, ?>) pilotSchema.get("properties")).keySet());
        Map<?, ?> pilotProperties = (Map<?, ?>) pilotSchema.get("properties");
        Map<?, ?> summaryId = (Map<?, ?>) pilotProperties.get("id");
        Map<?, ?> summaryName = (Map<?, ?>) pilotProperties.get("name");
        assertEquals("integer", summaryId.get("type"));
        assertEquals("int64", summaryId.get("format"));
        assertEquals("string", summaryName.get("type"));
        assertFalse(summaryId.containsKey("nullable"));
        assertFalse(summaryName.containsKey("nullable"));
        assertFalse(summaryId.get("type") instanceof List<?>);
        assertFalse(summaryName.get("type") instanceof List<?>);
        assertEquals("#/components/schemas/ModelPilotResponse", pilotItem.get("$ref"));

        Map<?, ?> associationBody = (Map<?, ?>) JsonPath.read(openApi,
                "$.paths['/api/models/{id}/pilots'].post.requestBody.content['application/json'].schema");
        assertEquals("#/components/schemas/ModelPilotRequest", associationBody.get("$ref"));
        assertEquals(Boolean.TRUE, JsonPath.read(openApi,
                "$.paths['/api/models/{id}/pilots'].post.requestBody.required"));
        assertEquals("#/components/schemas/ModelResponse", JsonPath.read(openApi,
                "$.paths['/api/models/{id}/pilots'].post.responses['200'].content"
                        + "['application/json'].schema['$ref']"));
        assertTrue(JsonPath.read(openApi, "$.paths['/api/models/{id}/pilots'].post.security") instanceof List<?>);
        assertFalse(((Map<?, ?>) JsonPath.read(openApi,
                "$.paths['/api/models/{id}/pilots/{pilotId}'].delete.responses['204']")).containsKey("content"));
        Map<?, ?> associationRequest = (Map<?, ?>) schemas.get("ModelPilotRequest");
        assertEquals(List.of("pilotId"), associationRequest.get("required"));
        Map<String, Object> associationPilotId =
                (Map<String, Object>) ((Map<?, ?>) associationRequest.get("properties")).get("pilotId");
        assertEquals(List.of("integer", "int64"), schemaTypeAndFormat(associationPilotId));
        assertFalse(associationPilotId.get("type") instanceof List<?>);
        Map<?, ?> updateBody = (Map<?, ?>) JsonPath.read(openApi,
                "$.paths['/api/models/{id}'].put.requestBody.content['application/json'].schema");
        assertEquals("#/components/schemas/ModelUpdateRequest", updateBody.get("$ref"));
        assertFalse(((Map<?, ?>) ((Map<?, ?>) schemas.get("ModelUpdateRequest")).get("properties"))
                .containsKey("pilotId"));
        Map<?, ?> createRequest = (Map<?, ?>) schemas.get("ModelRequest");
        assertTrue(((List<?>) createRequest.get("required")).contains("pilotId"));
        Map<String, Object> createPilotId =
                (Map<String, Object>) ((Map<?, ?>) createRequest.get("properties")).get("pilotId");
        assertEquals(List.of("integer", "int64"), schemaTypeAndFormat(createPilotId));
        assertFalse(createPilotId.containsKey("nullable"));
    }

    @Test
    void modelMetadataOpenApiSchemasHaveExactPropertiesBoundsAndDescriptions() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Map<String, Object>> schemas = JsonPath.read(document, "$.components.schemas");
        Set<String> metadataFields = Set.of("wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                "sourceUrl", "notes");
        Set<String> requestNullable = Set.of("buildDate", "batteryCompatibility", "wingspanMm", "lengthMm",
                "weightGrams", "manufacturer", "sourceUrl", "notes");
        Map<String, Set<String>> expectedProperties = Map.of(
                "ModelRequest", Set.of("pilotId", "name", "buildDate", "status", "type",
                        "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                        "sourceUrl", "notes"),
                "ModelUpdateRequest", Set.of("name", "buildDate", "status", "type", "batteryCompatibility",
                        "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes"),
                "ModelResponse", Set.of("id", "pilots", "name", "buildDate", "status", "type", "imageUrl",
                        "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                        "sourceUrl", "notes", "flightCount", "totalDurationSeconds"),
                "ModelRecord", Set.of("key", "name", "buildDate", "type", "status", "pilotKeys",
                        "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                        "sourceUrl", "notes"));
        Map<String, Set<String>> expectedRequired = Map.of(
                "ModelRequest", Set.of("pilotId", "name", "status", "type"),
                "ModelUpdateRequest", Set.of("name", "status", "type"),
                "ModelResponse", expectedProperties.get("ModelResponse"),
                "ModelRecord", expectedProperties.get("ModelRecord"));
        for (String schemaName : List.of("ModelRequest", "ModelUpdateRequest", "ModelResponse", "ModelRecord")) {
            Map<?, ?> schema = schemas.get(schemaName);
            Map<?, ?> properties = (Map<?, ?>) schema.get("properties");
            assertEquals(expectedProperties.get(schemaName), properties.keySet(), schemaName + " properties");
            assertEquals(expectedRequired.get(schemaName), Set.copyOf((List<?>) schema.get("required")),
                    schemaName + " required");
            assertEquals(requestNullable, nullableModelPropertyNames(properties), schemaName + " nullable");
            assertEquals(metadataFields, metadataFields.stream().filter(properties::containsKey)
                    .collect(Collectors.toSet()), schemaName + " metadata properties");

            Map<String, String> descriptions = expectedModelMetadataDescriptions(schemaName);
            boolean requestSchema = schemaName.endsWith("Request");
            for (String field : List.of("wingspanMm", "lengthMm")) {
                Map<?, ?> property = (Map<?, ?>) properties.get(field);
                assertEquals(List.of("integer", "null"), property.get("type"),
                        schemaName + "." + field + " type");
                assertEquals("int32", property.get("format"), schemaName + "." + field + " format");
                assertEquals(1, ((Number) property.get("minimum")).intValue(),
                        schemaName + "." + field + " minimum");
                assertEquals(2_147_483_647L, ((Number) property.get("maximum")).longValue(),
                        schemaName + "." + field + " maximum");
                assertEquals(descriptions.get(field), property.get("description"),
                        schemaName + "." + field + " description");
            }
            Map<?, ?> weight = (Map<?, ?>) properties.get("weightGrams");
            assertNullableSchema(weight, schemaName + ".weightGrams");
            assertStrictlyPositiveProperty(weight);
            assertEquals(descriptions.get("weightGrams"), weight.get("description"),
                    schemaName + ".weightGrams description");
            assertFalse(weight.containsKey("maximum"), schemaName + ".weightGrams maximum");
            assertFalse(weight.containsKey("multipleOf"), schemaName + ".weightGrams scale");
            List<?> weightAlternatives = (List<?>) weight.get("anyOf");
            Map<?, ?> numericBranch = weightAlternatives.stream()
                    .filter(alternative -> alternative instanceof Map<?, ?> branch
                            && "number".equals(branch.get("type")))
                    .map(alternative -> (Map<?, ?>) alternative)
                    .findFirst().orElseThrow();
            assertFalse(numericBranch.containsKey("maximum"), schemaName + ".weightGrams branch maximum");
            assertFalse(numericBranch.containsKey("multipleOf"), schemaName + ".weightGrams branch scale");
            if (requestSchema) {
                assertEquals(0, ((Number) weight.get("exclusiveMinimum")).intValue(),
                        schemaName + ".weightGrams exclusiveMinimum");
            } else {
                assertFalse(weight.containsKey("exclusiveMinimum"),
                        schemaName + ".weightGrams exclusiveMinimum");
            }
            Map<?, ?> manufacturer = (Map<?, ?>) properties.get("manufacturer");
            assertEquals(List.of("string", "null"), manufacturer.get("type"),
                    schemaName + ".manufacturer type");
            assertEquals(120, ((Number) manufacturer.get("maxLength")).intValue(),
                    schemaName + ".manufacturer maxLength");
            assertFalse(manufacturer.containsKey("format"), schemaName + ".manufacturer format");
            assertEquals(descriptions.get("manufacturer"), manufacturer.get("description"),
                    schemaName + ".manufacturer description");
            Map<?, ?> sourceUrl = (Map<?, ?>) properties.get("sourceUrl");
            assertEquals(List.of("string", "null"), sourceUrl.get("type"), schemaName + ".sourceUrl type");
            assertEquals("uri", sourceUrl.get("format"), schemaName + ".sourceUrl format");
            assertEquals(2048, ((Number) sourceUrl.get("maxLength")).intValue(),
                    schemaName + ".sourceUrl maxLength");
            assertEquals(descriptions.get("sourceUrl"), sourceUrl.get("description"),
                    schemaName + ".sourceUrl description");
            Map<?, ?> notes = (Map<?, ?>) properties.get("notes");
            assertEquals(List.of("string", "null"), notes.get("type"), schemaName + ".notes type");
            assertEquals(2000, ((Number) notes.get("maxLength")).intValue(), schemaName + ".notes maxLength");
            assertFalse(notes.containsKey("format"), schemaName + ".notes format");
            assertEquals(descriptions.get("notes"), notes.get("description"), schemaName + ".notes description");
        }
    }

    @Test
    void modelStatusOpenApiSchemasHaveExactEnumValuesAndUnchangedProperties() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Map<String, Object>> schemas = JsonPath.read(document, "$.components.schemas");
        List<String> statuses = List.of("BUILDING", "READY", "MAINTENANCE_NEEDED", "CRASHED", "RETIRED");
        Map<String, Set<String>> expectedProperties = Map.of(
                "ModelStatusRequest", Set.of("status"),
                "ModelRequest", Set.of("pilotId", "name", "buildDate", "status", "type",
                        "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                        "sourceUrl", "notes"),
                "ModelUpdateRequest", Set.of("name", "buildDate", "status", "type", "batteryCompatibility",
                        "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes"),
                "ModelResponse", Set.of("id", "pilots", "name", "buildDate", "status", "type", "imageUrl",
                        "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                        "sourceUrl", "notes", "flightCount", "totalDurationSeconds"),
                "ModelRecord", Set.of("key", "name", "buildDate", "type", "status", "pilotKeys",
                        "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                        "sourceUrl", "notes"));
        Map<String, Set<String>> expectedRequired = Map.of(
                "ModelStatusRequest", Set.of("status"),
                "ModelRequest", Set.of("pilotId", "name", "status", "type"),
                "ModelUpdateRequest", Set.of("name", "status", "type"),
                "ModelResponse", expectedProperties.get("ModelResponse"),
                "ModelRecord", expectedProperties.get("ModelRecord"));
        for (String schemaName : List.of("ModelStatusRequest", "ModelRequest", "ModelUpdateRequest",
                "ModelResponse", "ModelRecord")) {
            Map<?, ?> schema = schemas.get(schemaName);
            Map<?, ?> properties = (Map<?, ?>) schema.get("properties");
            assertEquals(expectedProperties.get(schemaName), properties.keySet(), schemaName + " properties");
            assertEquals(expectedRequired.get(schemaName), Set.copyOf((List<?>) schema.get("required")),
                    schemaName + " required");
            Map<?, ?> statusProperty = (Map<?, ?>) properties.get("status");
            assertEquals("string", statusProperty.get("type"), schemaName + " status type");
            assertEquals(statuses, statusProperty.get("enum"), schemaName + " status enum");
        }
    }

    @Test
    void modelMetadataSerializesExplicitNullsAcrossResponsesAndBackupExport() throws Exception {
        String admin = loginAdmin();
        long pilotId = createBoundaryResource("/api/pilots", admin,
                Map.of("name", "Metadata serialization pilot"));
        long secondPilotId = createBoundaryResource("/api/pilots", admin,
                Map.of("name", "Metadata serialization pilot two"));
        Map<String, Object> emptyBody = new LinkedHashMap<>();
        emptyBody.put("pilotId", pilotId);
        emptyBody.put("name", "Metadata empty model");
        emptyBody.put("status", "READY");
        emptyBody.put("type", "PLANE");
        String emptyCreated = mockMvc.perform(authenticated(post("/api/models"), admin).content(json(emptyBody)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long emptyModelId = id(emptyCreated);
        assertModelMetadataResponse(emptyCreated, "create with omitted metadata", null, null, null, null, null, null);
        assertModelMetadataResponse(mockMvc.perform(authenticated(get("/api/models/{id}", emptyModelId), admin))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "get legacy-free empty model", null, null, null, null, null, null);

        Map<String, Object> populatedBody = new LinkedHashMap<>();
        populatedBody.put("pilotId", pilotId);
        populatedBody.put("name", "Metadata populated model");
        populatedBody.put("status", "READY");
        populatedBody.put("type", "PLANE");
        String populatedCreated = mockMvc.perform(authenticated(post("/api/models"), admin)
                        .content(json(populatedBody)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long modelId = id(populatedCreated);
        assertModelMetadataResponse(populatedCreated, "create populated model", null, null, null, null, null, null);

        String updated = mockMvc.perform(authenticated(put("/api/models/{id}", modelId), admin)
                        .content("""
                                {"name":"Metadata populated model","status":"READY","type":"PLANE",
                                 "wingspanMm":1500,"lengthMm":1200,"weightGrams":1234.5678,
                                 "manufacturer":"Acme Aero","sourceUrl":"https://example.com/models/1",
                                 "notes":"Serialized notes"}
                                """))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertModelMetadataResponse(updated, "update", 1500, 1200, "1234.5678", "Acme Aero",
                "https://example.com/models/1", "Serialized notes");

        String statusChanged = mockMvc.perform(authenticated(patch("/api/models/{id}/status", modelId), admin)
                        .content("{\"status\":\"MAINTENANCE_NEEDED\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertModelMetadataResponse(statusChanged, "status change", 1500, 1200, "1234.5678", "Acme Aero",
                "https://example.com/models/1", "Serialized notes");

        String imageUploaded = mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                        .file(new MockMultipartFile("file", "model.png", "image/png", MODEL_METADATA_PNG))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertModelMetadataResponse(imageUploaded, "image upload", 1500, 1200, "1234.5678", "Acme Aero",
                "https://example.com/models/1", "Serialized notes");

        String imageRemoved = mockMvc.perform(authenticated(delete("/api/models/{id}/image", modelId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertModelMetadataResponse(imageRemoved, "image removal", 1500, 1200, "1234.5678", "Acme Aero",
                "https://example.com/models/1", "Serialized notes");

        String associated = mockMvc.perform(authenticated(post("/api/models/{id}/pilots", modelId), admin)
                        .content("{\"pilotId\":" + secondPilotId + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertModelMetadataResponse(associated, "pilot association", 1500, 1200, "1234.5678", "Acme Aero",
                "https://example.com/models/1", "Serialized notes");

        String fetched = mockMvc.perform(authenticated(get("/api/models/{id}", modelId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertModelMetadataResponse(fetched, "get after operations", 1500, 1200, "1234.5678", "Acme Aero",
                "https://example.com/models/1", "Serialized notes");
        String listed = mockMvc.perform(authenticated(get("/api/models").param("size", "100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> listedMatches = JsonPath.read(listed,
                "$.content[?(@.id==" + modelId + ")]");
        assertEquals(1, listedMatches.size());
        assertModelMetadataMap(listedMatches.getFirst(), "list populated model", 1500, 1200, "1234.5678",
                "Acme Aero", "https://example.com/models/1", "Serialized notes");
        List<Map<String, Object>> listedEmpty = JsonPath.read(listed,
                "$.content[?(@.id==" + emptyModelId + ")]");
        assertEquals(1, listedEmpty.size());
        assertModelMetadataMap(listedEmpty.getFirst(), "list empty model", null, null, null, null, null, null);

        String legacyKey = "legacy-metadata-model-" + UUID.randomUUID();
        jdbcTemplate.update("""
                insert into models (version, transfer_key, pilot_id, name, build_date, status, type)
                values (0, ?, ?, 'Legacy migrated model', '2023-01-01', 'READY', 'PLANE')
                """, legacyKey, pilotId);
        Long legacyId = jdbcTemplate.queryForObject("select id from models where transfer_key = ?",
                Long.class, legacyKey);
        assertNotNull(legacyId);
        jdbcTemplate.update("insert into model_pilots (model_id, pilot_id) values (?, ?)", legacyId, pilotId);
        String legacyResponse = mockMvc.perform(authenticated(get("/api/models/{id}", legacyId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertModelMetadataResponse(legacyResponse, "legacy migrated model", null, null, null, null, null, null);

        String populatedKey = jdbcTemplate.queryForObject("select transfer_key from models where id = ?",
                String.class, modelId);
        String emptyKey = jdbcTemplate.queryForObject("select transfer_key from models where id = ?",
                String.class, emptyModelId);
        String backup = mockMvc.perform(get("/api/data-transfers/backup")
                        .accept(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertModelMetadataMap(findBackupModelRecord(backup, populatedKey), "backup export populated model",
                1500, 1200, "1234.5678", "Acme Aero", "https://example.com/models/1", "Serialized notes");
        assertModelMetadataMap(findBackupModelRecord(backup, emptyKey), "backup export empty model",
                null, null, null, null, null, null);
        assertModelMetadataMap(findBackupModelRecord(backup, legacyKey), "backup export legacy model",
                null, null, null, null, null, null);
    }

    private Set<String> nullableModelPropertyNames(Map<?, ?> properties) {
        Set<String> nullable = new java.util.HashSet<>();
        properties.forEach((name, value) -> {
            Map<?, ?> property = (Map<?, ?>) value;
            Object type = property.get("type");
            boolean nullableType = type instanceof List<?> types && types.contains("null");
            Object anyOf = property.get("anyOf");
            boolean nullableBranch = anyOf instanceof List<?> alternatives
                    && alternatives.stream().anyMatch(alternative -> alternative instanceof Map<?, ?> schema
                            && "null".equals(schema.get("type")));
            if (nullableType || nullableBranch) {
                nullable.add(name.toString());
            }
        });
        return nullable;
    }

    private Map<String, String> expectedModelMetadataDescriptions(String schemaName) {
        return switch (schemaName) {
            case "ModelRequest" -> Map.of(
                    "wingspanMm", "Optional wingspan in whole millimetres, from 1 through 2147483647. "
                            + "Omission or null means not recorded.",
                    "lengthMm", "Optional length in whole millimetres, from 1 through 2147483647. "
                            + "Omission or null means not recorded.",
                    "weightGrams", "Optional empty weight in grams, greater than zero; it excludes the "
                            + "battery and uses an empty fuel tank for IC engines. Omission or null means not "
                            + "recorded; decimals are preserved exactly.",
                    "manufacturer", "Optional manufacturer or 3D-print designer, trimmed to at most 120 "
                            + "characters; blank, null, or omission means not recorded.",
                    "sourceUrl", "Optional source product page URL, trimmed to at most 2048 characters. It "
                            + "must be an absolute HTTP(S) URL with a domain-name host and no credentials; IPv4 "
                            + "and IPv6 hosts are rejected. Blank, null, or omission means not recorded.",
                    "notes", "Optional free-text notes, trimmed to at most 2000 characters; blank, null, or "
                            + "omission means not recorded.");
            case "ModelUpdateRequest" -> Map.of(
                    "wingspanMm", "Optional wingspan in whole millimetres, from 1 through 2147483647. "
                            + "Omission or null clears the stored value.",
                    "lengthMm", "Optional length in whole millimetres, from 1 through 2147483647. "
                            + "Omission or null clears the stored value.",
                    "weightGrams", "Optional empty weight in grams, greater than zero; it excludes the "
                            + "battery and uses an empty fuel tank for IC engines. Omission or null clears the "
                            + "stored value; decimals are preserved exactly.",
                    "manufacturer", "Optional manufacturer or 3D-print designer, trimmed to at most 120 "
                            + "characters; blank, null, or omission clears the stored value.",
                    "sourceUrl", "Optional source product page URL, trimmed to at most 2048 characters. It "
                            + "must be an absolute HTTP(S) URL with a domain-name host and no credentials; IPv4 "
                            + "and IPv6 hosts are rejected. Blank, null, or omission clears the stored value.",
                    "notes", "Optional free-text notes, trimmed to at most 2000 characters; blank, null, or "
                            + "omission clears the stored value.");
            case "ModelResponse", "ModelRecord" -> Map.of(
                    "wingspanMm", "Wingspan in whole millimetres, from 1 through 2147483647, or null when not "
                            + "recorded.",
                    "lengthMm", "Length in whole millimetres, from 1 through 2147483647, or null when not "
                            + "recorded.",
                    "weightGrams", "Empty weight in grams, greater than zero, or null when not recorded; it "
                            + "excludes the battery and uses an empty fuel tank for IC engines.",
                    "manufacturer", "Trimmed manufacturer or 3D-print designer, or null when not recorded.",
                    "sourceUrl", "Trimmed source product page URL, or null when not recorded.",
                    "notes", "Trimmed free-text notes, or null when not recorded.");
            default -> throw new IllegalArgumentException(schemaName);
        };
    }

    private void assertModelMetadataResponse(String json, String context, Integer wingspanMm, Integer lengthMm,
            String weightGrams, String manufacturer, String sourceUrl, String notes) throws Exception {
        Map<String, Object> model = JsonPath.read(json, "$");
        assertModelMetadataMap(model, context, wingspanMm, lengthMm, weightGrams, manufacturer, sourceUrl, notes);
    }

    private void assertModelMetadataMap(Map<String, Object> model, String context, Integer wingspanMm,
            Integer lengthMm, String weightGrams, String manufacturer, String sourceUrl, String notes) {
        for (String field : MODEL_METADATA_FIELDS) {
            assertTrue(model.containsKey(field), context + " must include explicit " + field + ": " + model);
        }
        if (wingspanMm == null) {
            assertNull(model.get("wingspanMm"), context + " wingspanMm");
        } else {
            assertEquals(wingspanMm.intValue(), ((Number) model.get("wingspanMm")).intValue(),
                    context + " wingspanMm");
        }
        if (lengthMm == null) {
            assertNull(model.get("lengthMm"), context + " lengthMm");
        } else {
            assertEquals(lengthMm.intValue(), ((Number) model.get("lengthMm")).intValue(),
                    context + " lengthMm");
        }
        if (weightGrams == null) {
            assertNull(model.get("weightGrams"), context + " weightGrams");
        } else {
            assertEquals(0, new BigDecimal(model.get("weightGrams").toString())
                    .compareTo(new BigDecimal(weightGrams)), context + " weightGrams");
        }
        assertEquals(manufacturer, model.get("manufacturer"), context + " manufacturer");
        assertEquals(sourceUrl, model.get("sourceUrl"), context + " sourceUrl");
        assertEquals(notes, model.get("notes"), context + " notes");
    }

    private Map<String, Object> findBackupModelRecord(String backupJson, String key) {
        List<Map<String, Object>> matches = JsonPath.read(backupJson,
                "$.models[?(@.key=='" + key + "')]");
        assertEquals(1, matches.size(), "Backup export must contain model " + key);
        return matches.getFirst();
    }

    private void assertOperationMetadata(String openApi, String path, String method, String tag, String summary,
            String operationId) {
        String operationPath = "$.paths['" + path + "']." + method;
        assertEquals(List.of(tag), JsonPath.read(openApi, operationPath + ".tags"));
        assertEquals(summary, JsonPath.read(openApi, operationPath + ".summary"));
        assertEquals(operationId, JsonPath.read(openApi, operationPath + ".operationId"));
    }

    private void assertAssociationPathParameter(String openApi, String path, String method, String name) {
        List<Map<String, Object>> parameters = JsonPath.read(openApi, "$.paths['" + path + "']." + method + ".parameters");
        Map<String, Object> parameter = parameters.stream()
                .filter(candidate -> name.equals(candidate.get("name"))).findFirst().orElseThrow();
        assertEquals("path", parameter.get("in"));
        assertEquals(Boolean.TRUE, parameter.get("required"));
        assertEquals(List.of("integer", "int64"), schemaTypeAndFormat(parameter));
    }

    private List<Object> schemaTypeAndFormat(Map<String, Object> parameter) {
        @SuppressWarnings("unchecked")
        Map<String, Object> schema = (Map<String, Object>) parameter.getOrDefault("schema", parameter);
        return List.of(schema.get("type"), schema.get("format"));
    }

    @Test
    void publicHttpAcceptsAndSerializesExplicitNullForNullableFields() throws Exception {
        String username = "nullable" + UUID.randomUUID().toString().replace("-", "");
        String registerBody = """
                {"name":"%1$s","username":"%1$s","email":"synthetic-%1$s@example.org",\
                "password":"PilotPassword123!","role":null}
                """.formatted(username);
        String registerJson = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("PILOT"))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(registerJson, "$.token");
        String pilotJson = mockMvc.perform(authenticated(post("/api/pilots"), token)
                        .content("""
                                {"name":"Nullable Pilot","description":null,"registration":null}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.registration").value(org.hamcrest.Matchers.nullValue()))
                .andReturn().getResponse().getContentAsString();
        long pilotId = id(pilotJson);
        String modelJson = mockMvc.perform(authenticated(post("/api/models"), token)
                        .content("""
                                {"pilotId":%d,"name":"Nullable Model","buildDate":null,"status":"READY","type":"OTHER"}
                                """.formatted(pilotId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.buildDate").value(org.hamcrest.Matchers.nullValue()))
                .andReturn().getResponse().getContentAsString();
        long modelId = id(modelJson);
        String airfieldJson = mockMvc.perform(authenticated(post("/api/airfields"), loginAdmin())
                        .content("""
                                {"name":"Nullable Field","latitude":0,"longitude":0}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String batteryJson = mockMvc.perform(authenticated(post("/api/batteries"), token)
                        .content("""
                                {"pilotId":%d,"name":"Nullable Battery","cellCount":2,"capacity":1000,
                                 "cRating":10,"purchaseDate":"2025-01-01"}
                                """.formatted(pilotId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(authenticated(post("/api/flights"), token)
                        .content("""
                                {"pilotId":%d,"airfieldId":%d,"modelId":%d,"batteryIds":[%d],
                                 "takeoffAt":"2025-01-01T10:00:00Z","durationSeconds":60,"event":null}
                                """.formatted(pilotId, id(airfieldJson), modelId, id(batteryJson))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.event").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void registrationChargeFlightAndRetirementRespectDomainRules() throws Exception {
        String pilotToken = registerPilot("PILOT");
        String adminToken = loginAdmin();
        String pilotJson = mockMvc.perform(authenticated(post("/api/pilots"), pilotToken)
                        .content("""
                                {"name":"Test Pilot","description":"","registration":null}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferKey").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long pilotId = id(pilotJson);
        assertStoredTransferKey("pilots", pilotId);

        String modelJson = mockMvc.perform(authenticated(post("/api/models"), pilotToken)
                        .content("""
                                {"pilotId":%d,"name":"Test Model","buildDate":"2024-01-01","status":"READY","type":"PLANE"}
                                """.formatted(pilotId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferKey").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long modelId = id(modelJson);
        assertStoredTransferKey("models", modelId);

        String airfieldJson = mockMvc.perform(authenticated(post("/api/airfields"), adminToken)
                        .content("""
                                {"name":"Test Field","latitude":51.5,"longitude":-0.12}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferKey").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long airfieldId = id(airfieldJson);
        assertStoredTransferKey("airfields", airfieldId);

        String batteryJson = mockMvc.perform(authenticated(post("/api/batteries"), pilotToken)
                        .content("""
                                {"pilotId":%d,"name":"Pack 1","cellCount":3,"capacity":2200,
                                 "cRating":45,"purchaseDate":"2025-01-01"}
                                """.formatted(pilotId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferKey").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long batteryId = id(batteryJson);
        assertStoredTransferKey("batteries", batteryId);
        String secondBatteryJson = mockMvc.perform(authenticated(post("/api/batteries"), pilotToken)
                        .content("""
                                {"pilotId":%d,"name":"Pack 2","cellCount":3,"capacity":2200,
                                 "cRating":45,"purchaseDate":"2025-01-01"}
                                """.formatted(pilotId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long secondBatteryId = id(secondBatteryJson);

        String flightBody = """
                {"pilotId":%d,"airfieldId":%d,"modelId":%d,"batteryIds":[%d,%d],
                 "takeoffAt":"%s","durationSeconds":480,"event":""}
                """.formatted(pilotId, airfieldId, modelId, batteryId, secondBatteryId, Instant.now());
        String flightJson = mockMvc.perform(authenticated(post("/api/flights"), pilotToken)
                        .content(flightBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferKey").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long flightId = id(flightJson);
        assertStoredTransferKey("flights", flightId);
        mockMvc.perform(authenticated(get("/api/flights?pilotId=" + pilotId + "&size=10"), pilotToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.content[0].batteryIds.length()").value(2))
                .andExpect(jsonPath("$.content[0].modelImageUrl").value("/api/models/" + modelId + "/image"));
        mockMvc.perform(authenticated(get("/api/pilots?size=100"), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalPages").isNumber());

        mockMvc.perform(authenticated(get("/api/batteries/{id}", batteryId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(0));
        mockMvc.perform(authenticated(get("/api/batteries/{id}", secondBatteryId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(0));

        String chargeJson = mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", batteryId), pilotToken)
                        .content("""
                                {"chargedAt":"%s","capacityCharged":1800,
                                 "cellVoltages":[3.72,3.71,3.73]}
                                """.formatted(Instant.now())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferKey").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertStoredTransferKey("charges", id(chargeJson));

        mockMvc.perform(authenticated(get("/api/batteries/{id}", batteryId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(1));
        mockMvc.perform(authenticated(get("/api/batteries/{id}", secondBatteryId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(0));

        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), pilotToken)
                        .content(flightBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(flightId));
        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), adminToken)
                        .content(flightBody))
                .andExpect(status().isOk());
        mockMvc.perform(authenticated(get("/api/flights/{id}/audit", flightId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(authenticated(post("/api/batteries/{id}/retire", batteryId), pilotToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(authenticated(post("/api/batteries/{id}/charges", batteryId), pilotToken)
                        .content("""
                                {"chargedAt":"%s","capacityCharged":1800,
                                 "cellVoltages":[3.72,3.71,3.73]}
                                """.formatted(Instant.now())))
                .andExpect(status().isConflict());
        mockMvc.perform(authenticated(post("/api/flights"), pilotToken).content(flightBody))
                .andExpect(status().isConflict());
    }

    @Test
    void flightCorrectionManagerMatrixAndNeighborPolicies() throws Exception {
        String admin = loginAdmin();
        TestUser managerA = registerNamedPilot("manager-a");
        TestUser managerB = registerNamedPilot("manager-b");
        TestUser nonManager = registerNamedPilot("non-manager");
        TestUser viewerRegistration = registerNamedPilot("viewer");
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", viewerRegistration.userId()), admin)
                        .content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isOk());
        TestUser viewer = loginNamedUser(viewerRegistration.username(), viewerRegistration.userId());

        long managedPilot = createBoundaryResource("/api/pilots", admin, Map.of("name", "Correction Managed Pilot"));
        long unrelatedPilot = createBoundaryResource("/api/pilots", admin, Map.of("name", "Correction Unrelated Pilot"));
        assignManager(admin, managedPilot, managerA.userId());
        assignManager(admin, managedPilot, managerB.userId());
        assignManager(admin, unrelatedPilot, nonManager.userId());
        long modelId = createBoundaryResource("/api/models", admin, Map.of("pilotId", managedPilot,
                "name", "Correction Shared Model", "status", "READY", "type", "PLANE"));
        mockMvc.perform(authenticated(post("/api/models/{id}/pilots", modelId), admin)
                        .content("{\"pilotId\":" + unrelatedPilot + "}"))
                .andExpect(status().isOk());
        long airfieldId = createBoundaryResource("/api/airfields", admin,
                Map.of("name", "Correction Field", "latitude", 0, "longitude", 0));
        long batteryId = createBoundaryResource("/api/batteries", admin, Map.of("pilotId", managedPilot,
                "name", "Correction Pack", "cellCount", 3, "capacity", 2200, "cRating", 40,
                "purchaseDate", "2025-01-01"));
        long secondBatteryId = createBoundaryResource("/api/batteries", admin, Map.of("pilotId", managedPilot,
                "name", "Correction Second Pack", "cellCount", 3, "capacity", 2200, "cRating", 40,
                "purchaseDate", "2025-01-01"));

        long managerCreatedFlight = createFlight(managerA.token(), managedPilot, airfieldId, modelId, batteryId,
                "Created by manager A");
        long managerBFlight = createFlight(managerB.token(), managedPilot, airfieldId, modelId, batteryId,
                "Created by manager B");
        long adminCreatedFlight = createFlight(admin, managedPilot, airfieldId, modelId, batteryId,
                "Created by administrator");
        List<String> batteryStateBeforeCorrections = List.of(readBattery(admin, batteryId),
                readBattery(admin, secondBatteryId));
        for (TestUser manager : List.of(managerA, managerB)) {
            for (long flightId : List.of(managerCreatedFlight, managerBFlight, adminCreatedFlight)) {
                String corrected = json(flightBody(managedPilot, airfieldId, modelId,
                        List.of(batteryId, secondBatteryId),
                        "Corrected by " + manager.username()));
                List<Map<String, Object>> auditBefore = readFlightAuditEntries(admin, flightId);
                String creator = flightId == managerCreatedFlight ? "manager-a"
                        : flightId == managerBFlight ? "manager-b" : "admin";
                String correctingManager = manager.username().equals(managerA.username())
                        ? "manager-a" : "manager-b";
                String correctedResponse =
                        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), manager.token())
                                        .content(corrected))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id").value(flightId))
                                .andExpect(jsonPath("$.event").value("Corrected by " + manager.username()))
                                .andExpect(jsonPath("$.pilotId").value(managedPilot))
                                .andExpect(jsonPath("$.batteryIds[0]").value(batteryId))
                                .andExpect(jsonPath("$.batteryIds[1]").value(secondBatteryId))
                                .andReturn().getResponse().getContentAsString();
                recordCorrectionResponseTrigger(
                        "200.pilot." + correctingManager + "." + creator + "-created", 200);
                assertEquals((Object) JsonPath.read(correctedResponse, "$"),
                        (Object) JsonPath.read(readFlight(admin, flightId), "$"),
                        "A successful correction must be persisted for the public detail read");
                assertNewFlightCorrectionAudit(auditBefore, admin, flightId, manager.username());
            }
        }
        assertEquals(batteryStateBeforeCorrections,
                List.of(readBattery(admin, batteryId), readBattery(admin, secondBatteryId)),
                "Successful corrections never increment battery cycles");

        long unmanagedFlight = createFlight(admin, unrelatedPilot, airfieldId, modelId, null,
                "Shared model does not authorize correction");
        assertRejectedCorrectionWithoutSideEffects("403.shared-model-only", managerA.token(), 403, unmanagedFlight, admin,
                List.of(batteryId, secondBatteryId),
                flightBody(unrelatedPilot, airfieldId, modelId, List.of(), "manager of shared model"));
        assertRejectedCorrectionWithoutSideEffects("403.non-manager-pilot", nonManager.token(), 403,
                managerCreatedFlight, admin,
                List.of(batteryId, secondBatteryId),
                flightBody(managedPilot, airfieldId, modelId, List.of(batteryId), "not a manager"));
        assertRejectedCorrectionWithoutSideEffects("403.viewer", viewer.token(), 403, managerCreatedFlight, admin,
                List.of(batteryId, secondBatteryId),
                flightBody(managedPilot, airfieldId, modelId, List.of(batteryId), "viewer"));
        assertRejectedCorrectionWithoutSideEffects("401.missing-authentication", null, 401,
                managerCreatedFlight, admin,
                List.of(batteryId, secondBatteryId),
                flightBody(managedPilot, airfieldId, modelId, List.of(batteryId), "anonymous"));
        assertRejectedCorrectionWithoutSideEffects("401.invalid-token", "invalid.synthetic.token", 401,
                managerCreatedFlight, admin,
                List.of(batteryId, secondBatteryId),
                flightBody(managedPilot, airfieldId, modelId, List.of(batteryId), "invalid authentication"));
        List<Long> unmanagedPilotFlightsBeforeDeniedCreate = flightIds(admin, unrelatedPilot);
        List<Long> auditIdsBeforeDeniedCreate = auditEntryRepository.findAll().stream()
                .map(AuditEntry::getId).sorted().toList();
        mockMvc.perform(authenticated(post("/api/flights"), managerA.token())
                        .content(json(flightBody(unrelatedPilot, airfieldId, modelId, List.of(),
                                "unmanaged pilot creation remains denied"))))
                .andExpect(status().isForbidden());
        assertEquals(unmanagedPilotFlightsBeforeDeniedCreate, flightIds(admin, unrelatedPilot));
        assertEquals(auditIdsBeforeDeniedCreate,
                auditEntryRepository.findAll().stream().map(AuditEntry::getId).sorted().toList());
        List<Map<String, Object>> auditBeforeAdminCorrection = readFlightAuditEntries(admin, unmanagedFlight);
        String adminCorrected =
                mockMvc.perform(authenticated(put("/api/flights/{id}", unmanagedFlight), admin)
                        .content(json(flightBody(unrelatedPilot, airfieldId, modelId, List.of(),
                                "administrator corrects unmanaged flight"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(unmanagedFlight))
                .andReturn().getResponse().getContentAsString();
        recordCorrectionResponseTrigger("200.admin.unmanaged-flight", 200);
        assertEquals((Object) JsonPath.read(adminCorrected, "$"),
                (Object) JsonPath.read(readFlight(admin, unmanagedFlight), "$"));
        assertNewFlightCorrectionAudit(auditBeforeAdminCorrection, admin, unmanagedFlight, "test-admin");
        mockMvc.perform(authenticated(post("/api/flights"), managerA.token())
                        .content(json(flightBody(managedPilot, airfieldId, modelId, List.of(), "creation remains allowed"))))
                .andExpect(status().isCreated());
        mockMvc.perform(authenticated(get("/api/flights/{id}", managerCreatedFlight), managerA.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(managerCreatedFlight));
        mockMvc.perform(authenticated(put("/api/maintenance/{id}", 987654321L), managerA.token())
                        .content("{\"date\":\"2025-01-02\",\"testEntry\":true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void flightCorrectionReassignmentAndManagerRevocationUseCurrentAssignments() throws Exception {
        String admin = loginAdmin();
        TestUser bothManager = registerNamedPilot("both-manager");
        TestUser sourceManager = registerNamedPilot("source-manager");
        TestUser destinationManager = registerNamedPilot("destination-manager");
        long sourcePilot = createBoundaryResource("/api/pilots", admin, Map.of("name", "Correction Source"));
        long destinationPilot = createBoundaryResource("/api/pilots", admin, Map.of("name", "Correction Destination"));
        assignManager(admin, sourcePilot, bothManager.userId());
        assignManager(admin, destinationPilot, bothManager.userId());
        assignManager(admin, sourcePilot, sourceManager.userId());
        assignManager(admin, destinationPilot, destinationManager.userId());
        long modelId = createBoundaryResource("/api/models", admin, Map.of("pilotId", sourcePilot,
                "name", "Reassignment Model", "status", "READY", "type", "DRONE"));
        mockMvc.perform(authenticated(post("/api/models/{id}/pilots", modelId), admin)
                        .content("{\"pilotId\":" + destinationPilot + "}"))
                .andExpect(status().isOk());
        long airfieldId = createBoundaryResource("/api/airfields", admin,
                Map.of("name", "Reassignment Field", "latitude", 1, "longitude", 1));
        long sourceBattery = createBoundaryResource("/api/batteries", admin, Map.of("pilotId", sourcePilot,
                "name", "Source Pack", "cellCount", 2, "capacity", 1000, "cRating", 20,
                "purchaseDate", "2025-01-01"));
        long destinationBattery = createBoundaryResource("/api/batteries", admin, Map.of("pilotId", destinationPilot,
                "name", "Destination Pack", "cellCount", 2, "capacity", 1000, "cRating", 20,
                "purchaseDate", "2025-01-01"));
        long flightId = createFlight(admin, sourcePilot, airfieldId, modelId, sourceBattery, "Reassignment baseline");
        Map<String, Object> destinationCorrection = flightBody(destinationPilot, airfieldId, modelId,
                List.of(destinationBattery), "Reassigned by manager");

        assertRejectedCorrectionWithoutSideEffects("403.destination-only", destinationManager.token(), 403,
                flightId, admin,
                List.of(sourceBattery, destinationBattery),
                destinationCorrection);
        assertRejectedCorrectionWithoutSideEffects("403.source-only", sourceManager.token(), 403, flightId, admin,
                List.of(sourceBattery, destinationBattery), destinationCorrection);
        List<Map<String, Object>> reassignmentAuditBefore = readFlightAuditEntries(admin, flightId);
        String reassigned =
                mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), bothManager.token())
                        .content(json(destinationCorrection)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(flightId))
                .andExpect(jsonPath("$.pilotId").value(destinationPilot))
                .andExpect(jsonPath("$.batteryIds[0]").value(destinationBattery))
                .andExpect(jsonPath("$.event").value("Reassigned by manager"))
                .andReturn().getResponse().getContentAsString();
        recordCorrectionResponseTrigger("200.pilot.reassign-both-managed", 200);
        assertEquals((Object) JsonPath.read(reassigned, "$"), (Object) JsonPath.read(readFlight(admin, flightId), "$"));
        assertNewFlightCorrectionAudit(reassignmentAuditBefore, admin, flightId, bothManager.username());
        mockMvc.perform(authenticated(get("/api/batteries/{id}", sourceBattery), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(0));
        mockMvc.perform(authenticated(get("/api/batteries/{id}", destinationBattery), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(0));

        long revocationFlight = createFlight(admin, sourcePilot, airfieldId, modelId, sourceBattery,
                "Revocation baseline");
        Map<String, Object> valid = flightBody(sourcePilot, airfieldId, modelId, List.of(sourceBattery),
                "Before manager revocation");
        List<Map<String, Object>> revocationAuditBefore = readFlightAuditEntries(admin, revocationFlight);
        String preRevocationCorrection =
                mockMvc.perform(authenticated(put("/api/flights/{id}", revocationFlight), sourceManager.token())
                        .content(json(valid)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        recordCorrectionResponseTrigger("200.pilot.revocation-before", 200);
        assertEquals((Object) JsonPath.read(preRevocationCorrection, "$"),
                (Object) JsonPath.read(readFlight(admin, revocationFlight), "$"));
        assertNewFlightCorrectionAudit(revocationAuditBefore, admin, revocationFlight, sourceManager.username());
        mockMvc.perform(authenticated(delete("/api/pilots/{id}/managers/{userId}", sourcePilot,
                        sourceManager.userId()), admin))
                .andExpect(status().isOk());
        assertRejectedCorrectionWithoutSideEffects("403.revoked-manager", sourceManager.token(), 403,
                revocationFlight, admin,
                sourceBattery, flightBody(sourcePilot, airfieldId, modelId, List.of(sourceBattery),
                        "After manager revocation"));
    }

    @Test
    void flightCorrectionNeighborPreservesPopulatedFilteredReadsAndLaterPages() throws Exception {
        String admin = loginAdmin();
        TestUser manager = registerNamedPilot("read-neighbor-manager");
        long pilotId = createBoundaryResource("/api/pilots", admin, Map.of("name", "Filtered Read Pilot"));
        assignManager(admin, pilotId, manager.userId());
        long modelId = createBoundaryResource("/api/models", admin, Map.of("pilotId", pilotId,
                "name", "Filtered Read Model", "status", "READY", "type", "PLANE"));
        long airfieldId = createBoundaryResource("/api/airfields", admin,
                Map.of("name", "Filtered Read Field", "latitude", 5, "longitude", 5));
        long batteryId = createBoundaryResource("/api/batteries", admin, Map.of("pilotId", pilotId,
                "name", "Filtered Read Battery", "cellCount", 3, "capacity", 2200, "cRating", 40,
                "purchaseDate", "2025-01-01"));
        Set<Long> expectedFlightIds = new java.util.HashSet<>();
        Map<Long, String> expectedEvents = new java.util.HashMap<>();
        for (int index = 0; index < 21; index++) {
            String event = "Filtered read flight " + index;
            long flightId = createFlight(manager.token(), pilotId, airfieldId, modelId, batteryId, event);
            expectedFlightIds.add(flightId);
            expectedEvents.put(flightId, event);
        }

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String filteredFlights = "/api/flights?pilotId=" + pilotId + "&modelId=" + modelId + "&airfieldId="
                + airfieldId + "&fromDate=" + today.minusDays(1) + "&toDate=" + today.plusDays(1);
        String firstPage = mockMvc.perform(authenticated(get(filteredFlights).param("page", "0").param("size", "1"),
                        manager.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String laterPage = mockMvc.perform(authenticated(get(filteredFlights).param("page", "1").param("size", "1"),
                        manager.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (Map.Entry<String, String> page : Map.of("first", firstPage, "later", laterPage).entrySet()) {
            String response = page.getValue();
            for (String property : List.of("page", "size", "totalPages", "totalElements")) {
                Object value = JsonPath.read(response, "$." + property);
                assertTrue(value instanceof Number, "Filtered flight page " + property + " must be numeric");
            }
            assertEquals(1, ((Number) JsonPath.read(response, "$.size")).intValue());
            assertEquals(21, ((Number) JsonPath.read(response, "$.totalElements")).intValue());
            assertEquals(21, ((Number) JsonPath.read(response, "$.totalPages")).intValue());
            assertEquals(page.getKey().equals("first") ? 0 : 1,
                    ((Number) JsonPath.read(response, "$.page")).intValue());
            Object contentNode = JsonPath.read(response, "$.content");
            assertTrue(contentNode instanceof List<?> && ((List<?>) contentNode).size() == 1,
                    "Each filtered page must contain exactly one flight");
            Map<?, ?> flight = (Map<?, ?>) ((List<?>) contentNode).getFirst();
            for (String property : List.of(
                    "id", "pilotId", "airfieldId", "modelId", "durationSeconds", "takeoffLandingCount")) {
                assertTrue(flight.get(property) instanceof Number,
                        "Filtered flight " + property + " must be numeric before comparison");
            }
            long flightId = ((Number) flight.get("id")).longValue();
            assertTrue(expectedFlightIds.contains(flightId));
            assertEquals(pilotId, ((Number) flight.get("pilotId")).longValue());
            assertEquals(airfieldId, ((Number) flight.get("airfieldId")).longValue());
            assertEquals(modelId, ((Number) flight.get("modelId")).longValue());
            assertEquals(480, ((Number) flight.get("durationSeconds")).intValue());
            assertEquals(expectedEvents.get(flightId), flight.get("event"));
            assertTrue(flight.get("takeoffAt") instanceof String);
            Object batteriesNode = flight.get("batteryIds");
            assertTrue(batteriesNode instanceof List<?>);
            List<?> batteryIds = (List<?>) batteriesNode;
            assertTrue(batteryIds.stream().allMatch(Number.class::isInstance));
            assertEquals(List.of(batteryId),
                    batteryIds.stream().map(value -> ((Number) value).longValue()).toList());
        }
        long firstFlightId = ((Number) JsonPath.read(firstPage, "$.content[0].id")).longValue();
        long laterFlightId = ((Number) JsonPath.read(laterPage, "$.content[0].id")).longValue();
        assertNotEquals(firstFlightId, laterFlightId, "A later page must contain a distinct matching flight");
        String populatedRead = readFlight(manager.token(), laterFlightId);
        assertEquals(laterFlightId, ((Number) JsonPath.read(populatedRead, "$.id")).longValue());
        assertEquals(expectedEvents.get(laterFlightId), JsonPath.read(populatedRead, "$.event"));
        assertEquals(pilotId, ((Number) JsonPath.read(populatedRead, "$.pilotId")).longValue());
        assertEquals(modelId, ((Number) JsonPath.read(populatedRead, "$.modelId")).longValue());
        assertEquals(airfieldId, ((Number) JsonPath.read(populatedRead, "$.airfieldId")).longValue());
    }

    @Test
    void flightCorrectionValidationStatusesAndFailuresHaveNoSideEffects() throws Exception {
        String admin = loginAdmin();
        TestUser manager = registerNamedPilot("validation-manager");
        long pilotId = createBoundaryResource("/api/pilots", admin, Map.of("name", "Validation Pilot"));
        long otherPilotId = createBoundaryResource("/api/pilots", admin, Map.of("name", "Validation Other Pilot"));
        assignManager(admin, pilotId, manager.userId());
        long modelId = createBoundaryResource("/api/models", admin, Map.of("pilotId", pilotId,
                "name", "Validation Model", "status", "READY", "type", "PLANE"));
        long otherModelId = createBoundaryResource("/api/models", admin, Map.of("pilotId", otherPilotId,
                "name", "Validation Other Model", "status", "READY", "type", "PLANE"));
        long airfieldId = createBoundaryResource("/api/airfields", admin,
                Map.of("name", "Validation Field", "latitude", 0, "longitude", 0));
        long activeBattery = createBoundaryResource("/api/batteries", admin, Map.of("pilotId", pilotId,
                "name", "Validation Active Battery", "cellCount", 3, "capacity", 2200, "cRating", 40,
                "purchaseDate", "2025-01-01"));
        long foreignBattery = createBoundaryResource("/api/batteries", admin, Map.of("pilotId", otherPilotId,
                "name", "Validation Foreign Battery", "cellCount", 3, "capacity", 2200, "cRating", 40,
                "purchaseDate", "2025-01-01"));
        long secondActiveBattery = createBoundaryResource("/api/batteries", admin, Map.of("pilotId", pilotId,
                "name", "Validation Second Active Battery", "cellCount", 3, "capacity", 2200, "cRating", 40,
                "purchaseDate", "2025-01-01"));
        long retiredBattery = createBoundaryResource("/api/batteries", admin, Map.of("pilotId", pilotId,
                "name", "Validation Retired Battery", "cellCount", 3, "capacity", 2200, "cRating", 40,
                "purchaseDate", "2025-01-01"));
        List<Long> validationBatteryIds = List.of(activeBattery, secondActiveBattery, foreignBattery, retiredBattery);
        mockMvc.perform(authenticated(post("/api/batteries/{id}/retire", retiredBattery), admin))
                .andExpect(status().isNoContent());
        long flightId = createFlight(admin, pilotId, airfieldId, modelId, activeBattery, "Validation baseline");
        Map<String, Object> valid = flightBody(pilotId, airfieldId, modelId, List.of(activeBattery),
                "Valid correction");

        List<String> batteryStateBeforeValidCorrections = List.of(readBattery(admin, activeBattery),
                readBattery(admin, secondActiveBattery));
        List<ValidCorrection> validCorrections = List.of(
                new ValidCorrection(manager.token(), manager.username(), List.of(),
                        "2026-02-01T10:11:12Z", 311, "Valid empty-battery correction"),
                new ValidCorrection(admin, "test-admin", List.of(activeBattery),
                        "2026-02-02T10:12:13Z", 422, "Valid single-battery correction"),
                new ValidCorrection(manager.token(), manager.username(),
                        List.of(activeBattery, secondActiveBattery), "2026-02-03T10:13:14Z", 533,
                        "Valid multiple-battery correction"));
        int expectedCorrectionCount = 0;
        for (ValidCorrection correction : validCorrections) {
            List<Map<String, Object>> auditBefore = readFlightAuditEntries(admin, flightId);
            Map<String, Object> correctionBody = new LinkedHashMap<>(flightBody(pilotId, airfieldId, modelId,
                    correction.batteryIds(), correction.event()));
            correctionBody.put("takeoffAt", correction.takeoffAt());
            correctionBody.put("durationSeconds", correction.durationSeconds());
            String successTrigger = correction.batteryIds().isEmpty() ? "200.pilot.empty-battery"
                    : correction.batteryIds().size() == 1 ? "200.admin.single-battery"
                    : "200.pilot.multiple-batteries";
            String corrected = mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), correction.token())
                            .content(json(correctionBody)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(flightId))
                    .andExpect(jsonPath("$.pilotId").value(pilotId))
                    .andExpect(jsonPath("$.airfieldId").value(airfieldId))
                    .andExpect(jsonPath("$.modelId").value(modelId))
                    .andExpect(jsonPath("$.batteryIds").isArray())
                    .andExpect(jsonPath("$.batteryIds.length()").value(correction.batteryIds().size()))
                    .andExpect(jsonPath("$.takeoffAt").value(correction.takeoffAt()))
                    .andExpect(jsonPath("$.durationSeconds").value(correction.durationSeconds()))
                    .andExpect(jsonPath("$.event").value(correction.event()))
                    .andReturn().getResponse().getContentAsString();
            recordCorrectionResponseTrigger(successTrigger, 200);
            Object batteryIdsNode = JsonPath.read(corrected, "$.batteryIds");
            assertTrue(batteryIdsNode instanceof List<?>);
            List<?> returnedBatteryIds = (List<?>) batteryIdsNode;
            assertTrue(returnedBatteryIds.stream().allMatch(Number.class::isInstance));
            assertEquals(correction.batteryIds(),
                    returnedBatteryIds.stream().map(value -> ((Number) value).longValue()).toList());
            String persisted = readFlight(admin, flightId);
            assertEquals(correction.takeoffAt(), JsonPath.read(corrected, "$.takeoffAt"));
            assertEquals(correction.durationSeconds(),
                    ((Number) JsonPath.read(corrected, "$.durationSeconds")).intValue());
            assertEquals(correction.takeoffAt(), JsonPath.read(persisted, "$.takeoffAt"));
            assertEquals(correction.durationSeconds(),
                    ((Number) JsonPath.read(persisted, "$.durationSeconds")).intValue());
            assertEquals((Object) JsonPath.read(corrected, "$"), (Object) JsonPath.read(persisted, "$"),
                    "The successful correction response must be persisted for the detail read");
            assertEquals(batteryStateBeforeValidCorrections,
                    List.of(readBattery(admin, activeBattery), readBattery(admin, secondActiveBattery)),
                    "Correction with any valid battery count must preserve all cycle counts");
            List<Map<String, Object>> entries = readFlightAuditEntries(admin, flightId);
            List<Map<String, Object>> correctionEntries = entries.stream()
                    .filter(entry -> "FLIGHT_CORRECTED".equals(entry.get("action"))).toList();
            expectedCorrectionCount++;
            assertEquals(expectedCorrectionCount, correctionEntries.size());
            assertNewFlightCorrectionAudit(auditBefore, admin, flightId, correction.actor());
        }

        String missingRequiredFields = "{}";
        String missingFieldsResponse = mockMvc.perform(authenticated(
                        put("/api/flights/{id}", flightId), manager.token()).content(missingRequiredFields))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
                .andReturn().getResponse().getContentAsString();
        assertStandardCorrectionErrorShape(missingFieldsResponse, 400);
        for (String field : List.of("pilotId", "airfieldId", "modelId", "batteryIds", "takeoffAt",
                "durationSeconds")) {
            Object fieldError = JsonPath.read(missingFieldsResponse, "$.fieldErrors." + field);
            assertTrue(fieldError instanceof String && !((String) fieldError).isBlank(),
                    "Missing required " + field + " must have a string field error");
        }
        assertRejectedCorrectionRequestWithoutSideEffects("400.binding-missing-fields", manager.token(), 400,
                flightId, admin,
                validationBatteryIds, missingRequiredFields);

        Map<String, Object> malformedDuration = new LinkedHashMap<>(valid);
        malformedDuration.put("durationSeconds", "not-an-integer");
        assertRejectedCorrectionRequestWithoutSideEffects("400.binding-malformed-duration", manager.token(), 400,
                flightId, admin,
                validationBatteryIds, json(malformedDuration));

        Map<String, Object> invalidDuration = new LinkedHashMap<>(valid);
        invalidDuration.put("durationSeconds", 0);
        String invalidDurationResponse = mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), manager.token())
                        .content(json(invalidDuration)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
                .andReturn().getResponse().getContentAsString();
        assertStandardCorrectionErrorShape(invalidDurationResponse, 400);
        Object durationError = JsonPath.read(invalidDurationResponse, "$.fieldErrors.durationSeconds");
        assertTrue(durationError instanceof String && !((String) durationError).isBlank());
        assertRejectedCorrectionWithoutSideEffects("400.validation-invalid-duration", manager.token(), 400,
                flightId, admin, validationBatteryIds, invalidDuration);

        Map<String, Object> missingTakeoff = new LinkedHashMap<>(valid);
        missingTakeoff.remove("takeoffAt");
        String missingTakeoffResponse = mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), manager.token())
                        .content(json(missingTakeoff)))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertStandardCorrectionErrorShape(missingTakeoffResponse, 400);
        Object takeoffError = JsonPath.read(missingTakeoffResponse, "$.fieldErrors.takeoffAt");
        assertTrue(takeoffError instanceof String && !((String) takeoffError).isBlank());
        assertRejectedCorrectionWithoutSideEffects("400.binding-missing-takeoff", manager.token(), 400,
                flightId, admin, validationBatteryIds, missingTakeoff);

        Map<String, Object> oversizedEvent = new LinkedHashMap<>(valid);
        oversizedEvent.put("event", "x".repeat(2001));
        String oversizedEventResponse =
                mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), manager.token())
                        .content(json(oversizedEvent)))
                        .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertStandardCorrectionErrorShape(oversizedEventResponse, 400);
        Object eventError = JsonPath.read(oversizedEventResponse, "$.fieldErrors.event");
        assertTrue(eventError instanceof String && !((String) eventError).isBlank());
        assertRejectedCorrectionWithoutSideEffects("400.validation-event-limit", manager.token(), 400,
                flightId, admin, validationBatteryIds, oversizedEvent);

        assertRejectedCorrectionWithoutSideEffects("400.resource-model-pilot-mismatch", manager.token(), 400,
                flightId, admin, validationBatteryIds,
                flightBody(pilotId, airfieldId, otherModelId, List.of(activeBattery), "model mismatch"));
        assertRejectedCorrectionWithoutSideEffects("400.resource-wrong-pilot-battery", manager.token(), 400,
                flightId, admin,
                validationBatteryIds,
                flightBody(pilotId, airfieldId, modelId, List.of(foreignBattery), "wrong pilot battery"));
        assertRejectedCorrectionWithoutSideEffects("404.missing-pilot", admin, 404, flightId, admin,
                validationBatteryIds,
                flightBody(Long.MAX_VALUE, airfieldId, modelId, List.of(activeBattery), "missing pilot"));
        assertRejectedCorrectionWithoutSideEffects("404.missing-model", admin, 404, flightId, admin,
                validationBatteryIds,
                flightBody(pilotId, airfieldId, Long.MAX_VALUE, List.of(activeBattery), "missing model"));
        assertRejectedCorrectionWithoutSideEffects("404.missing-airfield", admin, 404, flightId, admin,
                validationBatteryIds,
                flightBody(pilotId, Long.MAX_VALUE, modelId, List.of(activeBattery), "missing airfield"));
        assertRejectedCorrectionWithoutSideEffects("404.missing-battery", admin, 404, flightId, admin,
                validationBatteryIds,
                flightBody(pilotId, airfieldId, modelId, List.of(Long.MAX_VALUE), "missing battery"));
        assertRejectedCorrectionWithoutSideEffects("409.retired-battery", admin, 409, flightId, admin,
                validationBatteryIds,
                flightBody(pilotId, airfieldId, modelId, List.of(retiredBattery), "retired battery"));

        String flightBeforeMissing = readFlight(admin, flightId);
        List<String> auditBeforeMissing = readFlightAudit(admin, flightId);
        List<AuditState> completeAuditBeforeMissing = auditState();
        List<String> batteryBeforeMissing = readBatteries(admin, validationBatteryIds);
        String missingFlightResponse = mockMvc.perform(authenticated(put("/api/flights/{id}", Long.MAX_VALUE), admin)
                        .content(json(valid)))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        recordCorrectionResponseTrigger("404.missing-flight", 404);
        assertStandardCorrectionErrorShape(missingFlightResponse, 404);
        assertEquals(flightBeforeMissing, readFlight(admin, flightId));
        assertEquals(auditBeforeMissing, readFlightAudit(admin, flightId));
        assertEquals(completeAuditBeforeMissing, auditState());
        assertEquals(batteryBeforeMissing, readBatteries(admin, validationBatteryIds));
    }

    @Test
    void flightsAcceptEmptyBatteryArraysAndRejectInvalidAssignmentsWithoutSideEffects() throws Exception {
        String pilotToken = registerPilot("PILOT");
        String adminToken = loginAdmin();
        long pilotId = createBoundaryResource("/api/pilots", pilotToken, Map.of("name", "Optional Battery Pilot"));
        long otherPilotId = createBoundaryResource("/api/pilots", pilotToken, Map.of("name", "Other Battery Pilot"));
        long modelId = createBoundaryResource("/api/models", pilotToken,
                Map.of("pilotId", pilotId, "name", "Optional Battery Model", "status", "READY", "type", "PLANE"));
        long airfieldId = createBoundaryResource("/api/airfields", adminToken,
                Map.of("name", "Optional Battery Field", "latitude", 0, "longitude", 0));
        long activeBatteryId = createBoundaryResource("/api/batteries", pilotToken,
                Map.of("pilotId", pilotId, "name", "Active Flight Pack", "cellCount", 3, "capacity", 2200,
                        "cRating", 45, "purchaseDate", "2025-01-01"));
        long retiredBatteryId = createBoundaryResource("/api/batteries", pilotToken,
                Map.of("pilotId", pilotId, "name", "Retired Flight Pack", "cellCount", 3, "capacity", 2200,
                        "cRating", 45, "purchaseDate", "2025-01-01"));
        long foreignBatteryId = createBoundaryResource("/api/batteries", pilotToken,
                Map.of("pilotId", otherPilotId, "name", "Foreign Flight Pack", "cellCount", 3, "capacity", 2200,
                        "cRating", 45, "purchaseDate", "2025-01-01"));
        mockMvc.perform(authenticated(post("/api/batteries/{id}/retire", retiredBatteryId), pilotToken))
                .andExpect(status().isNoContent());

        Map<String, Object> emptyFlight = new LinkedHashMap<>(Map.of("pilotId", pilotId, "airfieldId", airfieldId,
                "modelId", modelId, "batteryIds", List.of(), "takeoffAt", Instant.now().toString(),
                "durationSeconds", 480));
        String emptyCreated = mockMvc.perform(authenticated(post("/api/flights"), pilotToken).content(json(emptyFlight)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.batteryIds").isArray())
                .andExpect(jsonPath("$.batteryIds").isEmpty())
                .andReturn().getResponse().getContentAsString();
        long emptyFlightId = id(emptyCreated);
        assertEmptyFlightReads(pilotToken, pilotId, emptyFlightId);

        Map<String, Object> assignedFlight = new LinkedHashMap<>(emptyFlight);
        assignedFlight.put("batteryIds", List.of(activeBatteryId));
        assignedFlight.put("takeoffAt", Instant.parse((String) emptyFlight.get("takeoffAt")).plusSeconds(480).toString());
        String assignedCreated = mockMvc.perform(authenticated(post("/api/flights"), pilotToken)
                        .content(json(assignedFlight)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.batteryIds").isArray())
                .andExpect(jsonPath("$.batteryIds[0]").value(activeBatteryId))
                .andReturn().getResponse().getContentAsString();
        long assignedFlightId = id(assignedCreated);

        Map<String, Object> correctedWithoutBatteries = new LinkedHashMap<>(assignedFlight);
        correctedWithoutBatteries.put("batteryIds", List.of());
        String correctedFlight = mockMvc.perform(authenticated(put("/api/flights/{id}", assignedFlightId), adminToken)
                        .content(json(correctedWithoutBatteries)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(assignedFlightId))
                .andExpect(jsonPath("$.batteryIds").isArray())
                .andExpect(jsonPath("$.batteryIds").isEmpty())
                .andReturn().getResponse().getContentAsString();
        assertEquals(assignedFlightId, id(correctedFlight));
        assertEmptyFlightReads(pilotToken, pilotId, assignedFlightId);
        String correctedAudit = mockMvc.perform(authenticated(get("/api/flights/{id}/audit", assignedFlightId),
                        pilotToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> correctionEntries = JsonPath.read(correctedAudit, "$.content");
        assertEquals(1, correctionEntries.stream().filter(entry -> "FLIGHT_RECORDED".equals(entry.get("action"))).count());
        assertEquals(1, correctionEntries.stream().filter(entry -> "FLIGHT_CORRECTED".equals(entry.get("action"))).count());
        Map<String, Object> correctionEntry = correctionEntries.stream()
                .filter(entry -> "FLIGHT_CORRECTED".equals(entry.get("action"))).findFirst().orElseThrow();
        assertEquals("test-admin", correctionEntry.get("actorUsername"));
        List<AuditEntry> correctionRecords = auditEntryRepository.findAll().stream()
                .filter(entry -> entry.getEntityId().equals(assignedFlightId))
                .filter(entry -> "FLIGHT_CORRECTED".equals(entry.getAction()))
                .toList();
        assertEquals(1, correctionRecords.size());
        assertEquals(EntityType.FLIGHT, correctionRecords.getFirst().getEntityType());
        assertEquals("test-admin", correctionRecords.getFirst().getActorUsername());

        Map<String, Object> validCorrection = new LinkedHashMap<>(assignedFlight);
        String flightBeforeRejectedCorrections = mockMvc.perform(authenticated(get("/api/flights/{id}", assignedFlightId),
                        adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String auditBeforeRejectedCorrections = mockMvc.perform(authenticated(
                        get("/api/flights/{id}/audit", assignedFlightId), adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Long> auditIdsBeforeRejectedCreates = auditEntryRepository.findAll().stream()
                .map(entry -> entry.getId()).sorted().toList();
        List<Long> flightIdsBeforeRejectedCreates = flightIds(pilotToken, pilotId);

        Map<String, Object> missingBatteries = new LinkedHashMap<>(validCorrection);
        missingBatteries.remove("batteryIds");
        assertRejectedFlightBody(post("/api/flights"), pilotToken, missingBatteries, 400,
                flightIdsBeforeRejectedCreates, auditIdsBeforeRejectedCreates, pilotId);
        assertRejectedFlightBody(post("/api/flights"), pilotToken,
                flightBodyWith(validCorrection, "batteryIds", null), 400,
                flightIdsBeforeRejectedCreates, auditIdsBeforeRejectedCreates, pilotId);
        assertRejectedFlightBody(post("/api/flights"), pilotToken,
                flightBodyWith(validCorrection, "batteryIds", java.util.Collections.singletonList(null)), 400,
                flightIdsBeforeRejectedCreates, auditIdsBeforeRejectedCreates, pilotId);
        assertRejectedFlightBody(post("/api/flights"), pilotToken,
                flightBodyWith(validCorrection, "batteryIds", List.of(Long.MAX_VALUE)), 404,
                flightIdsBeforeRejectedCreates, auditIdsBeforeRejectedCreates, pilotId);
        assertRejectedFlightBody(post("/api/flights"), pilotToken,
                flightBodyWith(validCorrection, "batteryIds", List.of(foreignBatteryId)), 400,
                flightIdsBeforeRejectedCreates, auditIdsBeforeRejectedCreates, pilotId);
        assertRejectedFlightBody(post("/api/flights"), pilotToken,
                flightBodyWith(validCorrection, "batteryIds", List.of(retiredBatteryId)), 409,
                flightIdsBeforeRejectedCreates, auditIdsBeforeRejectedCreates, pilotId);

        assertRejectedFlightCorrection(validCorrection, assignedFlightId, adminToken, "batteryIds", null, 400,
                pilotToken, pilotId, flightBeforeRejectedCorrections, auditBeforeRejectedCorrections);
        Map<String, Object> missingCorrectionBatteries = new LinkedHashMap<>(validCorrection);
        missingCorrectionBatteries.remove("batteryIds");
        assertRejectedFlightCorrectionBody(missingCorrectionBatteries, assignedFlightId, adminToken, 400,
                pilotToken, pilotId, flightBeforeRejectedCorrections, auditBeforeRejectedCorrections);
        assertRejectedFlightCorrectionBody(flightBodyWith(validCorrection, "batteryIds", null), assignedFlightId,
                adminToken, 400, pilotToken, pilotId, flightBeforeRejectedCorrections, auditBeforeRejectedCorrections);
        assertRejectedFlightCorrectionBody(flightBodyWith(validCorrection, "batteryIds",
                java.util.Collections.singletonList(null)), assignedFlightId, adminToken, 400,
                pilotToken, pilotId, flightBeforeRejectedCorrections, auditBeforeRejectedCorrections);
        assertRejectedFlightCorrectionBody(flightBodyWith(validCorrection, "batteryIds", List.of(Long.MAX_VALUE)),
                assignedFlightId, adminToken, 404, pilotToken, pilotId, flightBeforeRejectedCorrections,
                auditBeforeRejectedCorrections);
        assertRejectedFlightCorrectionBody(flightBodyWith(validCorrection, "batteryIds", List.of(foreignBatteryId)),
                assignedFlightId, adminToken, 400, pilotToken, pilotId, flightBeforeRejectedCorrections,
                auditBeforeRejectedCorrections);
        assertRejectedFlightCorrectionBody(flightBodyWith(validCorrection, "batteryIds", List.of(retiredBatteryId)),
                assignedFlightId, adminToken, 409, pilotToken, pilotId, flightBeforeRejectedCorrections,
                auditBeforeRejectedCorrections);
    }

    private void assertEmptyFlightReads(String token, long pilotId, long flightId) throws Exception {
        mockMvc.perform(authenticated(get("/api/flights/{id}", flightId), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(flightId))
                .andExpect(jsonPath("$.batteryIds").isArray())
                .andExpect(jsonPath("$.batteryIds").isEmpty());
        String listJson = mockMvc.perform(authenticated(get("/api/flights").param("pilotId", "" + pilotId)
                        .param("size", "100"), token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> flights = JsonPath.read(listJson, "$.content");
        Map<String, Object> listed = flights.stream()
                .filter(flight -> ((Number) flight.get("id")).longValue() == flightId)
                .findFirst().orElseThrow();
        assertTrue(listed.containsKey("batteryIds"));
        assertEquals(List.of(), listed.get("batteryIds"));
    }

    private List<Long> flightIds(String token, long pilotId) throws Exception {
        String listJson = mockMvc.perform(authenticated(get("/api/flights").param("pilotId", "" + pilotId)
                        .param("size", "100"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> flights = JsonPath.read(listJson, "$.content");
        return flights.stream().map(flight -> ((Number) flight.get("id")).longValue()).sorted().toList();
    }

    private Map<String, Object> flightBodyWith(Map<String, Object> body, String property, Object value) {
        Map<String, Object> changed = new LinkedHashMap<>(body);
        changed.put(property, value);
        return changed;
    }

    private void assertRejectedFlightBody(MockHttpServletRequestBuilder request, String token,
            Map<String, Object> body, int expectedStatus, List<Long> expectedFlightIds,
            List<Long> expectedAuditIds, long pilotId) throws Exception {
        mockMvc.perform(authenticated(request, token).content(json(body))).andExpect(status().is(expectedStatus));
        assertEquals(expectedFlightIds, flightIds(token, pilotId), "Rejected create must not alter flights");
        assertEquals(expectedAuditIds, auditEntryRepository.findAll().stream()
                .map(entry -> entry.getId()).sorted().toList(), "Rejected create must not alter audit history");
    }

    private void assertRejectedFlightCorrection(Map<String, Object> body, long flightId, String token,
            String property, Object value, int expectedStatus, String readerToken, long pilotId,
            String expectedFlight, String expectedAudit) throws Exception {
        assertRejectedFlightCorrectionBody(flightBodyWith(body, property, value), flightId, token, expectedStatus,
                readerToken, pilotId, expectedFlight, expectedAudit);
    }

    private void assertRejectedFlightCorrectionBody(Map<String, Object> body, long flightId, String token,
            int expectedStatus, String readerToken, long pilotId, String expectedFlight, String expectedAudit)
            throws Exception {
        mockMvc.perform(authenticated(put("/api/flights/{id}", flightId), token).content(json(body)))
                .andExpect(status().is(expectedStatus));
        String currentFlight = mockMvc.perform(authenticated(get("/api/flights/{id}", flightId), readerToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String currentAudit = mockMvc.perform(authenticated(get("/api/flights/{id}/audit", flightId), readerToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(expectedFlight, currentFlight, "Rejected correction must preserve the flight");
        assertEquals(expectedAudit, currentAudit, "Rejected correction must preserve audit history");
        assertEmptyFlightReads(readerToken, pilotId, flightId);
    }

    @Test
    void airfieldCoordinatesAreRequiredBoundedAndReturnedAcrossApi() throws Exception {
        String adminToken = loginAdmin();
        String createdJson = mockMvc.perform(authenticated(post("/api/airfields"), adminToken)
                        .content("""
                                {"name":"Coordinate Field","latitude":-90,"longitude":180}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.latitude").value(-90.0))
                .andExpect(jsonPath("$.longitude").value(180.0))
                .andReturn().getResponse().getContentAsString();
        long airfieldId = id(createdJson);

        mockMvc.perform(authenticated(put("/api/airfields/{id}", airfieldId), adminToken)
                        .content("""
                                {"name":"Coordinate Field Updated","latitude":90,"longitude":-180}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(90.0))
                .andExpect(jsonPath("$.longitude").value(-180.0));
        mockMvc.perform(authenticated(get("/api/airfields/{id}", airfieldId), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(90.0))
                .andExpect(jsonPath("$.longitude").value(-180.0));

        String listJson = mockMvc.perform(authenticated(get("/api/airfields?size=100"), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> airfields = JsonPath.read(listJson, "$.content");
        assertTrue(airfields.stream().anyMatch(airfield -> ((Number) airfield.get("id")).longValue() == airfieldId
                && ((Number) airfield.get("latitude")).doubleValue() == 90.0
                && ((Number) airfield.get("longitude")).doubleValue() == -180.0));

        assertAirfieldValidationError(adminToken, "{\"name\":\"Missing Latitude\",\"longitude\":0}",
                "latitude");
        assertAirfieldValidationError(adminToken, "{\"name\":\"Missing Longitude\",\"latitude\":0}",
                "longitude");
        assertAirfieldValidationError(adminToken,
                "{\"name\":\"Low Latitude\",\"latitude\":-90.01,\"longitude\":0}",
                "latitude");
        assertAirfieldValidationError(adminToken,
                "{\"name\":\"High Latitude\",\"latitude\":90.01,\"longitude\":0}",
                "latitude");
        assertAirfieldValidationError(adminToken,
                "{\"name\":\"Low Longitude\",\"latitude\":0,\"longitude\":-180.01}",
                "longitude");
        assertAirfieldValidationError(adminToken,
                "{\"name\":\"High Longitude\",\"latitude\":0,\"longitude\":180.01}",
                "longitude");
    }

    @Test
    void airfieldMetadataIsPersistedPreservedClearedAndSharedWithAuthenticatedReaders() throws Exception {
        String admin = loginAdmin();
        long pilotId = createBoundaryResource("/api/pilots", admin, Map.of("name", "Metadata Test Pilot"));
        long modelId = createBoundaryResource("/api/models", admin,
                Map.of("pilotId", pilotId, "name", "Metadata Test Model", "status", "READY", "type", "PLANE"));
        String created = mockMvc.perform(authenticated(post("/api/airfields"), admin)
                        .content("""
                                {"name":"Metadata Field","latitude":47.5,"longitude":-123.25,
                                 "elevationMeters":-12.5,"types":["WATER_FLYING","CONVENTIONAL","WATER_FLYING"],
                                 "websiteUrl":"  https://example.test/field  ","madbId":"  AT4238  "}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.elevationMeters").value(-12.5))
                .andExpect(jsonPath("$.types").isArray())
                .andExpect(jsonPath("$.types.length()").value(2))
                .andExpect(jsonPath("$.websiteUrl").value("https://example.test/field"))
                .andExpect(jsonPath("$.madbId").value("AT4238"))
                .andReturn().getResponse().getContentAsString();
        long airfieldId = id(created);
        long flightId = createFlight(admin, pilotId, airfieldId, modelId, null, "metadata linked flight");
        List<String> acceptedMadbForms = List.of(
                "DE4238", "4238", "https://ma-db.com/airfield/4238");
        int createdForm = 0;
        for (String madbId : acceptedMadbForms) {
            String createdFormJson = mockMvc.perform(authenticated(post("/api/airfields"), admin)
                            .content("""
                                    {"name":"Metadata Form %s","latitude":47.5,"longitude":-123.25,
                                     "madbId":"  %s  "}
                                    """.formatted(createdForm++, madbId)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.madbId").value(madbId))
                    .andReturn().getResponse().getContentAsString();
            assertTrue(id(createdFormJson) > 0);
        }

        mockMvc.perform(authenticated(put("/api/airfields/{id}", airfieldId), admin)
                        .content("""
                                {"name":"Metadata Field Updated","latitude":47.5,"longitude":-123.25}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(airfieldId))
                .andExpect(jsonPath("$.elevationMeters").value(-12.5))
                .andExpect(jsonPath("$.types.length()").value(2))
                .andExpect(jsonPath("$.websiteUrl").value("https://example.test/field"))
                .andExpect(jsonPath("$.madbId").value("AT4238"));
        mockMvc.perform(authenticated(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.airfieldId").value(airfieldId));

        List<String> readers = authenticatedReaderTokens(admin);
        for (String token : readers) {
            mockMvc.perform(authenticated(get("/api/airfields/{id}", airfieldId), token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.elevationMeters").value(-12.5))
                    .andExpect(jsonPath("$.types.length()").value(2));
            mockMvc.perform(authenticated(get("/api/airfields?size=100"), token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[?(@.id == " + airfieldId + ")].madbId")
                            .value(org.hamcrest.Matchers.hasItem("AT4238")));
        }
        for (String token : readers.subList(1, readers.size())) {
            mockMvc.perform(authenticated(put("/api/airfields/{id}", airfieldId), token)
                            .content("""
                                    {"name":"Forbidden Change","latitude":0,"longitude":0}
                                    """))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(authenticated(put("/api/airfields/{id}", airfieldId), admin)
                        .content("""
                                {"name":"Metadata Field Updated","latitude":47.5,"longitude":-123.25,"types":[]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.types").isArray())
                .andExpect(jsonPath("$.types").isEmpty())
                .andExpect(jsonPath("$.elevationMeters").value(-12.5))
                .andExpect(jsonPath("$.websiteUrl").value("https://example.test/field"))
                .andExpect(jsonPath("$.madbId").value("AT4238"));
        mockMvc.perform(authenticated(get("/api/airfields/{id}", airfieldId), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.types").isArray())
                .andExpect(jsonPath("$.types").isEmpty())
                .andExpect(jsonPath("$.elevationMeters").value(-12.5))
                .andExpect(jsonPath("$.websiteUrl").value("https://example.test/field"))
                .andExpect(jsonPath("$.madbId").value("AT4238"));
        String restoredTypes = mockMvc.perform(authenticated(put("/api/airfields/{id}", airfieldId), admin)
                        .content("""
                                {"name":"Metadata Field Updated","latitude":47.5,"longitude":-123.25,
                                 "types":["WATER_FLYING"]}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Object restoredTypesResponse = JsonPath.read(restoredTypes, "$.types");
        assertTrue(restoredTypesResponse instanceof List<?>, restoredTypes);
        assertEquals(List.of("WATER_FLYING"), restoredTypesResponse, restoredTypes);

        for (String madbId : List.of("AT4238", "DE4238", "4238",
                "https://ma-db.com/airfield/4238")) {
            mockMvc.perform(authenticated(put("/api/airfields/{id}", airfieldId), admin)
                            .content("""
                                    {"name":"Metadata Field Updated","latitude":47.5,"longitude":-123.25,
                                     "madbId":"  %s  "}
                                    """.formatted(madbId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.madbId").value(madbId));
        }

        // Match the independently enumerated ECMAScript whitespace cases in schema.test.ts.
        for (String whitespace : List.of("\t", "\n", "\u000b", "\f", "\r", " ", "\u00a0", "\u1680",
                "\u2000", "\u2001", "\u2002", "\u2003", "\u2004", "\u2005", "\u2006",
                "\u2007", "\u2008", "\u2009", "\u200a", "\u2028", "\u2029", "\u202f",
                "\u205f", "\u3000", "\ufeff")) {
            for (String value : List.of(whitespace + "AT4238" + whitespace, whitespace)) {
                mockMvc.perform(authenticated(put("/api/airfields/{id}", airfieldId), admin)
                                .content(json(Map.of("name", "Metadata Field Updated", "latitude", 47.5,
                                        "longitude", -123.25, "madbId", value))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.madbId").value(value.equals(whitespace)
                                ? org.hamcrest.Matchers.nullValue() : org.hamcrest.Matchers.is("AT4238")));
                mockMvc.perform(authenticated(get("/api/airfields/{id}", airfieldId), admin))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.madbId").value(value.equals(whitespace)
                                ? org.hamcrest.Matchers.nullValue() : org.hamcrest.Matchers.is("AT4238")));
            }
        }
        for (String nonWhitespace : List.of(String.valueOf((char) 0), "\u001c", "\u0085", "\u180e", "\u200b")) {
            for (String value : List.of(nonWhitespace, nonWhitespace + "4238" + nonWhitespace)) {
                mockMvc.perform(authenticated(put("/api/airfields/{id}", airfieldId), admin)
                                .content(json(Map.of("name", "Metadata Field Updated", "latitude", 47.5,
                                        "longitude", -123.25, "madbId", value))))
                        .andExpect(status().isBadRequest());
            }
        }

        mockMvc.perform(authenticated(put("/api/airfields/{id}", airfieldId), admin)
                        .content("""
                                {"name":"Metadata Field Updated","latitude":47.5,"longitude":-123.25,
                                 "elevationMeters":null,"types":null,"websiteUrl":"  ","madbId":null}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elevationMeters").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.types").isArray())
                .andExpect(jsonPath("$.types").isEmpty())
                .andExpect(jsonPath("$.websiteUrl").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.madbId").value(org.hamcrest.Matchers.nullValue()));

        String beforeRejectedUpdate = mockMvc.perform(authenticated(get("/api/airfields/{id}", airfieldId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (String invalid : List.of(
                """
                {"name":"Should Not Persist","latitude":47.5,"longitude":-123.25,"websiteUrl":"javascript:alert(1)"}
                """,
                """
                {"name":"Should Not Persist","latitude":47.5,"longitude":-123.25,"websiteUrl":"https://user:pass@example.test"}
                """,
                """
                {"name":"Should Not Persist","latitude":47.5,"longitude":-123.25,"types":["NOT_A_TYPE"]}
                """,
                """
                {"name":"Should Not Persist","latitude":47.5,"longitude":-123.25,"elevationMeters":100000.01}
                """,
                """
                {"name":"Should Not Persist","latitude":47.5,"longitude":-123.25,"madbId":"%s"}
                """.formatted("x".repeat(201)),
                """
                {"name":"Should Not Persist","latitude":47.5,"longitude":-123.25,"madbId":"arbitrary text"}
                """,
                """
                {"name":"Should Not Persist","latitude":47.5,"longitude":-123.25,"madbId":"."}
                """,
                """
                {"name":"Should Not Persist","latitude":47.5,"longitude":-123.25,"madbId":".."}
                """,
                """
                {"name":"Should Not Persist","latitude":47.5,"longitude":-123.25,
                 "madbId":"https://example.test/airfield/4238"}
                """,
                """
                {"name":"Should Not Persist","latitude":47.5,"longitude":-123.25,"websiteUrl":"https://example.test/%s"}
                """.formatted("x".repeat(2050)))) {
            mockMvc.perform(authenticated(put("/api/airfields/{id}", airfieldId), admin).content(invalid))
                    .andExpect(status().isBadRequest());
            assertEquals(beforeRejectedUpdate,
                    mockMvc.perform(authenticated(get("/api/airfields/{id}", airfieldId), admin))
                            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        }
    }

    private List<String> authenticatedReaderTokens(String admin) throws Exception {
        TestUser pilot = registerNamedPilot("airfield-metadata-pilot");
        TestUser viewerRegistration = registerNamedPilot("airfield-metadata-viewer");
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", viewerRegistration.userId()), admin)
                        .content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isOk());
        TestUser viewer = loginNamedUser(viewerRegistration.username(), viewerRegistration.userId());
        return List.of(admin, pilot.token(), viewer.token());
    }

    private void assertAirfieldValidationError(String token, String body, String field) throws Exception {
        mockMvc.perform(authenticated(post("/api/airfields"), token).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Request validation failed"))
                .andExpect(jsonPath("$.fieldErrors." + field).exists());
    }

    @Test
    void registrationIgnoresSuppliedRoleAndPaginationIsBounded() throws Exception {
        String token = registerPilot("ADMIN");
        mockMvc.perform(authenticated(get("/api/pilots?size=101"), token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors").isMap());
        mockMvc.perform(authenticated(get("/api/pilots?page=invalid"), token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request could not be parsed"));
    }

    @Test
    void pilotCannotEditAnotherPilotsProfileAndLastAdminCannotDemoteThemselves() throws Exception {
        String ownerToken = registerPilot(null);
        String otherToken = registerPilot(null);
        String pilotJson = mockMvc.perform(authenticated(post("/api/pilots"), ownerToken)
                        .content("""
                                {"name":"Owned Profile","description":"","registration":null}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long pilotId = id(pilotJson);

        mockMvc.perform(authenticated(put("/api/pilots/{id}", pilotId), otherToken)
                        .content("""
                                {"name":"Unauthorized edit","description":"","registration":null}
                                """))
                .andExpect(status().isForbidden());

        String adminToken = loginAdmin();
        mockMvc.perform(authenticated(patch("/api/users/1/role"), adminToken)
                        .content("""
                                {"role":"PILOT"}
                                """))
                .andExpect(MockMvcResultMatchers.status().isConflict());
    }

    @Test
    void modelStatusesMaintenanceCorrectionAndCommentsRemainAuditable() throws Exception {
        String pilotToken = registerPilot(null);
        String adminToken = loginAdmin();
        String pilotJson = mockMvc.perform(authenticated(post("/api/pilots"), pilotToken)
                        .content("""
                                {"name":"History Pilot","description":"","registration":null}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferKey").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long pilotId = id(pilotJson);
        String modelJson = mockMvc.perform(authenticated(post("/api/models"), pilotToken)
                        .content("""
                                {"pilotId":%d,"name":"History Model","buildDate":"2024-01-01","status":"BUILDING","type":"DRONE"}
                                """.formatted(pilotId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferKey").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long modelId = id(modelJson);
        assertStoredTransferKey("models", modelId);

        for (String modelStatus : new String[] {"BUILDING", "READY", "MAINTENANCE_NEEDED", "CRASHED", "RETIRED",
                "BUILDING", "READY", "MAINTENANCE_NEEDED", "CRASHED"}) {
            mockMvc.perform(authenticated(patch("/api/models/{id}/status", modelId), pilotToken)
                            .content("{\"status\":\"" + modelStatus + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(modelStatus));
        }

        String maintenanceJson = mockMvc.perform(authenticated(post("/api/models/{id}/maintenance", modelId), pilotToken)
                        .content("""
                                {"date":"2025-03-01","testEntry":false}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferKey").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long maintenanceId = id(maintenanceJson);
        assertStoredTransferKey("maintenance_entries", maintenanceId);
        mockMvc.perform(authenticated(put("/api/maintenance/{id}", maintenanceId), pilotToken)
                        .content("""
                                {"date":"2025-03-02","testEntry":true}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(authenticated(put("/api/maintenance/{id}", maintenanceId), adminToken)
                        .content("""
                                {"date":"2025-03-02","testEntry":true}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.testEntry").value(true));
        mockMvc.perform(authenticated(get("/api/maintenance/{id}/audit", maintenanceId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));

        String commentJson = mockMvc.perform(authenticated(post("/api/models/{id}/comments", modelId), pilotToken)
                        .content("""
                                {"text":"Inspection complete"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferKey").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertStoredTransferKey("comments", id(commentJson));
        List<String> maintenanceAuditKeys = jdbcTemplate.queryForList(
                "select transfer_key from audit_entries where entity_type = 'MAINTENANCE' and entity_id = ?",
                String.class, maintenanceId);
        assertEquals(2, maintenanceAuditKeys.size());
        assertFalse(maintenanceAuditKeys.stream().anyMatch(key -> key == null || key.isBlank()));
        assertEquals(maintenanceAuditKeys.size(), maintenanceAuditKeys.stream().distinct().count());
        mockMvc.perform(authenticated(get("/api/models/{id}/comments", modelId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].text").value("Inspection complete"));
        mockMvc.perform(authenticated(get("/api/models/{id}/audit", modelId), pilotToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(11));
    }

    @Test
    void missingEngagementTargetsReturnNotFoundWithoutWrites() throws Exception {
        String token = loginAdmin();
        long commentsBefore = jdbcTemplate.queryForObject("select count(*) from comments", Long.class);
        long auditsBefore = jdbcTemplate.queryForObject("select count(*) from audit_entries", Long.class);

        for (String target : List.of("pilots", "models", "airfields", "flights", "batteries", "maintenance")) {
            String targetPath = "/api/" + target + "/" + Long.MAX_VALUE;
            mockMvc.perform(authenticated(post(targetPath + "/comments"), token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"text\":\"must not be stored\"}"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Target entity not found"));
            mockMvc.perform(authenticated(get(targetPath + "/comments"), token))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Target entity not found"));
            mockMvc.perform(authenticated(get(targetPath + "/audit"), token))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Target entity not found"));
        }

        assertEquals(commentsBefore, jdbcTemplate.queryForObject("select count(*) from comments", Long.class));
        assertEquals(auditsBefore, jdbcTemplate.queryForObject("select count(*) from audit_entries", Long.class));
    }

    private String registerPilot(String role) throws Exception {
        String username = "pilot" + UUID.randomUUID().toString().replace("-", "");
        String roleProperty = role == null ? "" : ",\"role\":\"" + role + "\"";
        String body = "{\"name\":\"" + username + "\",\"username\":\"" + username
                + "\",\"email\":\"synthetic-" + username + "@example.org\",\"password\":\"PilotPassword123!\""
                + roleProperty + "}";
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("PILOT"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private String loginAdmin() throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"test-admin","password":"StrongTestPassword123!"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON);
    }

    private long id(String json) {
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private void assertStoredTransferKey(String table, long id) {
        String key = jdbcTemplate.queryForObject("select transfer_key from " + table + " where id = ?",
                String.class, id);
        assertNotNull(key);
        assertFalse(key.isBlank());
        assertTrue(key.length() <= 80);
    }
}