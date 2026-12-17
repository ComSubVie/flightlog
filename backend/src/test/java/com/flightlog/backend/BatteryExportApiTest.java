package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.battery.BatteryTransferService;
import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.battery.ChargeRepository;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=battery-admin",
        "flightlog.bootstrap-admin.password=SyntheticBatteryAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:battery-export-tests;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class BatteryExportApiTest {
    private static final String ADMIN_USERNAME = "battery-admin";
    private static final String ADMIN_PASSWORD = "SyntheticBatteryAdmin2026!";
    private static final String USER_PASSWORD = "SyntheticBatteryUser2026!";
    private static final String JSON_MEDIA = "application/json";
    private static final String SQLITE_MEDIA = "application/vnd.sqlite3";
    private static final String CSV_MEDIA = "text/csv; charset=UTF-8";
    private static final String XLSX_MEDIA =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final List<String> TABULAR_HEADERS = List.of(
            "batteryKey", "pilotKeys", "batteryName", "cellCount", "capacity", "cRating",
            "chargeCRating", "maxDischargeCRating", "manufacturer", "batteryType", "weightGrams",
            "cycles", "purchaseDate", "status", "chargeKey", "chargedAt", "capacityCharged",
            "cellVoltages", "cellResistances");
    private static final List<String> BATTERY_COLUMNS = List.of(
            "key", "name", "cell_count", "capacity", "c_rating", "charge_c_rating",
            "max_discharge_c_rating", "manufacturer", "battery_type", "weight_grams", "cycles",
            "purchase_date", "status");
    private static final List<String> CHARGE_COLUMNS = List.of(
            "key", "battery_key", "charged_at", "capacity_charged", "cell_voltages", "cell_resistances");
    private static final List<String> DECIMAL_BATTERY_COLUMNS = List.of(
            "capacity", "c_rating", "charge_c_rating", "max_discharge_c_rating", "weight_grams");
    private static final Set<String> NUMERIC_TABULAR_COLUMNS = Set.of(
            "cellCount", "capacity", "cRating", "chargeCRating", "maxDischargeCRating", "weightGrams",
            "cycles", "capacityCharged");
    private static final Set<String> FORBIDDEN_PROPERTIES = Set.of(
            "id", "version", "pilotId", "batteryId", "username", "password", "passwordHash", "email",
            "role", "token", "jwt", "secret");
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BatteryRepository batteryRepository;

    @Autowired
    private ChargeRepository chargeRepository;

    @Autowired
    private PilotRepository pilotRepository;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void clearData() {
        jdbcTemplate.update("delete from charge_cell_voltages");
        jdbcTemplate.update("delete from charge_cell_resistances");
        jdbcTemplate.update("delete from charges");
        jdbcTemplate.update("delete from flight_batteries");
        jdbcTemplate.update("delete from battery_pilots");
        jdbcTemplate.update("delete from batteries");
        jdbcTemplate.update("delete from pilot_managers");
        jdbcTemplate.update("delete from pilots");
    }

    @Test
    void jsonAndSqliteExportsContainCompleteStructuredInventoryForEveryReaderRole() throws Exception {
        Fixture fixture = seedFixture(true);
        assertTrue(fixture.batteries().size() > 100, "Battery fixture spans more than one server page");
        assertTrue(fixture.charges().size() > 100, "Charge fixture spans more than one server page");
        assertTrue(fixture.batteryKeys().contains("battery-page-100"));
        assertTrue(fixture.chargeKeys().contains("charge-bulk-100"));
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        String pilot = createRoleUser("battery-structured-pilot", UserRole.PILOT);
        String viewer = createRoleUser("battery-structured-viewer", UserRole.VIEWER);
        for (String token : List.of(admin, pilot, viewer)) {
            byte[] json = mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                            .param("format", "json"), token).header(HttpHeaders.ACCEPT, JSON_MEDIA))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsByteArray();
            assertJsonDocument(json, fixture);
            byte[] sqlite = mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                            .param("format", "sqlite"), token).header(HttpHeaders.ACCEPT, SQLITE_MEDIA))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsByteArray();
            assertSqliteDocument(sqlite, fixture);
        }
    }

    @Test
    void emptyDatasetProducesValidEmptyJsonAndSqliteFiles() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        byte[] json = mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "json"), admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertJsonDocument(json, new Fixture(List.of(), List.of()));
        byte[] sqlite = mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "sqlite"), admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertSqliteDocument(sqlite, new Fixture(List.of(), List.of()));
    }

    @Test
    void jsonAndSqliteLimitsAreInclusiveAndFailureReturnsNoArtifact() throws Exception {
        Fixture fixture = seedFixture(false);
        BatteryTransferService production = serviceWith(BatteryTransferService.PRODUCTION);
        byte[] json = production.export("json", false).content();
        BatteryTransferService.Limits exactJson = limits(json.length, BatteryTransferService.MAX_EXPANDED_BYTES,
                BatteryTransferService.MAX_ZIP_ENTRIES, BatteryTransferService.MAX_WORKSHEET_ROWS);
        assertEquals(json.length, serviceWith(exactJson).export("json", false).content().length);
        assertLimitFailure(serviceWith(limits(json.length - 1, BatteryTransferService.MAX_EXPANDED_BYTES,
                BatteryTransferService.MAX_ZIP_ENTRIES, BatteryTransferService.MAX_WORKSHEET_ROWS)),
                "json", false, "file size");
        byte[] sqlite = production.export("sqlite", false).content();
        assertEquals(sqlite.length, serviceWith(limits(sqlite.length, BatteryTransferService.MAX_EXPANDED_BYTES,
                BatteryTransferService.MAX_ZIP_ENTRIES, BatteryTransferService.MAX_WORKSHEET_ROWS))
                .export("sqlite", false).content().length);
        assertLimitFailure(serviceWith(limits(sqlite.length - 1, BatteryTransferService.MAX_EXPANDED_BYTES,
                BatteryTransferService.MAX_ZIP_ENTRIES, BatteryTransferService.MAX_WORKSHEET_ROWS)),
                "sqlite", false, "file size");
        assertNotNull(fixture);
    }

    @Test
    void tabularCsvAndXlsxFlattenEveryBatteryAndEnforceEachInclusiveLimit() throws Exception {
        Fixture fixture = seedFixture(false);
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        byte[] csv = mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "csv"), admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        byte[] bomCsv = mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "csv").param("bom", "true"), admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertFalse(startsWithBom(csv));
        assertTrue(startsWithBom(bomCsv));
        List<List<String>> expectedCsvRows = expectedTabularRows(fixture, true);
        assertCsvDocument(csv, false, expectedCsvRows);
        assertCsvDocument(bomCsv, true, expectedCsvRows);

        byte[] xlsx = mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "xlsx"), admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertXlsxDocument(xlsx, expectedTabularRows(fixture, false));
        assertTabularLimits(fixture);
    }

    @Test
    void httpContractEnforcesRolesValidationAcceptNegotiationHeadersAndOpenApi() throws Exception {
        Fixture fixture = seedFixture(false);
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        String pilot = createRoleUser("battery-contract-pilot", UserRole.PILOT);
        String viewer = createRoleUser("battery-contract-viewer", UserRole.VIEWER);
        Map<String, String> mediaByFormat = Map.of(
                "json", JSON_MEDIA, "sqlite", SQLITE_MEDIA, "csv", CSV_MEDIA, "xlsx", XLSX_MEDIA);
        for (String token : List.of(admin, pilot, viewer)) {
            for (Map.Entry<String, String> entry : mediaByFormat.entrySet()) {
                assertSuccessfulDownload(exportRequest(token, entry.getKey()), entry.getKey(),
                        entry.getValue(), fixture);
            }
        }
        assertUnauthorized(exportRequest(null, "json"));
        assertUnauthorized(exportRequest(null, "invalid"));
        mockMvc.perform(get("/api/battery-transfers/export").param("format", "json")
                        .header(HttpHeaders.ACCEPT, "text/plain"))
                .andExpect(status().isUnauthorized());

        assertBadRequest(mockMvc.perform(authenticated(get("/api/battery-transfers/export"), admin))
                .andReturn());
        assertBadRequest(mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "pdf"), admin)).andReturn());
        assertBadRequest(mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "JSON"), admin)).andReturn());
        assertBadRequest(mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", ""), admin)).andReturn());
        assertBadRequest(mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "json").param("bom", "true"), admin)).andReturn());
        assertBadRequest(mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "sqlite").param("bom", "true"), admin)).andReturn());
        assertBadRequest(mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "xlsx").param("bom", "true"), admin)).andReturn());
        assertBadRequest(mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "csv").param("bom", "not-a-boolean"), admin)).andReturn());
        assertBadRequest(mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "invalid"), admin).header(HttpHeaders.ACCEPT, "text/plain"))
                .andReturn());
        mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "csv").param("bom", "true"), admin))
                .andExpect(status().isOk());
        mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "json").param("bom", "false"), admin))
                .andExpect(status().isOk());

        assertAcceptMatrix(admin);
        assertOpenApiContract();
    }

    private void assertAcceptMatrix(String admin) throws Exception {
        List<AcceptCase> common = List.of(
                new AcceptCase("absent", null, 200),
                new AcceptCase("blank", "   ", 200),
                new AcceptCase("wildcard", "*/*", 200),
                new AcceptCase("quality zero with wildcard positive", "PLACEHOLDER;q=0, */*;q=1", 406),
                new AcceptCase("unmatched profile", "PLACEHOLDER;profile=\"https://example.test/other\"", 406),
                new AcceptCase("unmatched profile cannot override matching zero",
                        "PLACEHOLDER;profile=\"https://example.test/other\";q=1, PLACEHOLDER;q=0", 406),
                new AcceptCase("wrong media type", "text/plain", 406),
                new AcceptCase("malformed", "not a valid media type", 406),
                new AcceptCase("q above one", "PLACEHOLDER;q=1.5", 406),
                new AcceptCase("nonnumeric q", "PLACEHOLDER;q=not-a-number", 406));
        Map<String, List<AcceptCase>> formatCases = new LinkedHashMap<>();
        formatCases.put("json", concat(common,
                new AcceptCase("exact", "application/json", 200),
                new AcceptCase("quality", "application/json;q=0.7", 200),
                new AcceptCase("type wildcard", "application/*", 200),
                new AcceptCase("specific positive beats wildcard zero",
                        "application/json;q=0.7, */*;q=0", 200)));
        formatCases.put("sqlite", concat(common,
                new AcceptCase("exact", "application/vnd.sqlite3", 200),
                new AcceptCase("type wildcard", "application/*", 200)));
        formatCases.put("csv", concat(common,
                new AcceptCase("exact", "text/csv; charset=UTF-8", 200),
                new AcceptCase("without charset", "text/csv", 200),
                new AcceptCase("text wildcard", "text/*", 200),
                new AcceptCase("unmatched charset", "text/csv; charset=ISO-8859-1", 406),
                new AcceptCase("matched charset with extra profile",
                        "text/csv; charset=UTF-8; profile=unmatched", 406)));
        formatCases.put("xlsx", concat(common,
                new AcceptCase("exact", XLSX_MEDIA, 200),
                new AcceptCase("type wildcard", "application/*", 200)));
        for (Map.Entry<String, List<AcceptCase>> entry : formatCases.entrySet()) {
            String representation = mediaByFormat(entry.getKey());
            for (AcceptCase acceptCase : entry.getValue()) {
                String accept = acceptCase.value() == null ? null
                        : acceptCase.value().replace("PLACEHOLDER", representation);
                MockHttpServletRequestBuilder request = authenticated(get("/api/battery-transfers/export")
                        .param("format", entry.getKey()), admin);
                if (accept != null) {
                    request.header(HttpHeaders.ACCEPT, accept);
                }
                MvcResult result = mockMvc.perform(request).andExpect(
                        status().is(acceptCase.expectedStatus())).andReturn();
                if (acceptCase.expectedStatus() == 406) {
                    assertBodylessNotAcceptable(result);
                } else {
                    assertTrue(result.getResponse().getContentAsByteArray().length > 0,
                            entry.getKey() + " " + acceptCase.name());
                }
            }
        }
        MvcResult wrongSelected = mockMvc.perform(authenticated(get("/api/battery-transfers/export")
                        .param("format", "csv"), admin).header(HttpHeaders.ACCEPT, JSON_MEDIA))
                .andExpect(status().isNotAcceptable()).andReturn();
        assertBodylessNotAcceptable(wrongSelected);
    }

    private void assertOpenApiContract() throws Exception {
        JsonNode root = MAPPER.readTree(mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode operation = root.at("/paths/~1api~1battery-transfers~1export/get");
        assertFalse(operation.isMissingNode());
        assertEquals("exportBatteryData", operation.path("operationId").asText());
        assertTrue(operation.path("summary").asText().contains("Export all battery data"));
        JsonNode parameters = operation.path("parameters");
        JsonNode format = null;
        JsonNode bom = null;
        JsonNode accept = null;
        for (JsonNode parameter : parameters) {
            String name = parameter.path("name").asText();
            if ("format".equals(name)) {
                format = parameter;
            } else if ("bom".equals(name)) {
                bom = parameter;
            } else if ("Accept".equals(name)) {
                accept = parameter;
            }
        }
        assertNotNull(format);
        assertEquals("query", format.path("in").asText());
        assertTrue(format.path("required").isBoolean());
        assertTrue(format.path("required").booleanValue());
        assertEquals("string", format.at("/schema/type").asText());
        assertEquals(Set.of("json", "sqlite", "csv", "xlsx"), textSet(format.at("/schema/enum")));
        assertNotNull(bom);
        assertEquals("query", bom.path("in").asText());
        assertTrue(bom.path("required").isBoolean());
        assertFalse(bom.path("required").booleanValue());
        assertEquals("boolean", bom.at("/schema/type").asText());
        assertTrue(bom.at("/schema/default").isBoolean());
        assertFalse(bom.at("/schema/default").booleanValue());
        assertNotNull(accept);
        assertEquals("header", accept.path("in").asText());
        assertTrue(accept.has("required"));
        assertFalse(accept.path("required").booleanValue());
        assertEquals("string", accept.at("/schema/type").asText());
        JsonNode responses = operation.path("responses");
        assertEquals(Set.of("200", "400", "401", "406"), fieldNames(responses));
        JsonNode content = responses.at("/200/content");
        assertEquals(Set.of(JSON_MEDIA, SQLITE_MEDIA, CSV_MEDIA, XLSX_MEDIA), fieldNames(content));
        assertEquals("#/components/schemas/BatteryTransferDocument",
                content.at("/application~1json/schema/$ref").asText());
        for (String media : List.of(SQLITE_MEDIA, CSV_MEDIA, XLSX_MEDIA)) {
            JsonNode schema = content.get(media).path("schema");
            assertEquals("string", schema.path("type").asText(), media);
            assertEquals("binary", schema.path("format").asText(), media);
        }
        for (String errorStatus : List.of("400", "401")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    responses.at("/" + errorStatus + "/content/application~1json/schema/$ref").asText());
        }
        assertFalse(responses.path("406").has("content"));
        JsonNode document = root.at("/components/schemas/BatteryTransferDocument");
        assertEquals(Set.of("formatVersion", "batteries", "charges"), textSet(document.path("required")));
    }

    private byte[] exportCsvFromService(BatteryTransferService service, boolean bom) {
        return service.export("csv", bom).content();
    }

    private void assertTabularLimits(Fixture fixture) throws Exception {
        BatteryTransferService production = serviceWith(BatteryTransferService.PRODUCTION);
        byte[] csv = exportCsvFromService(production, true);
        assertEquals(csv.length, exportCsvFromService(serviceWith(limits(csv.length,
                BatteryTransferService.MAX_EXPANDED_BYTES, BatteryTransferService.MAX_ZIP_ENTRIES,
                BatteryTransferService.MAX_WORKSHEET_ROWS)), true).length);
        assertLimitFailure(serviceWith(limits(csv.length - 1, BatteryTransferService.MAX_EXPANDED_BYTES,
                BatteryTransferService.MAX_ZIP_ENTRIES, BatteryTransferService.MAX_WORKSHEET_ROWS)),
                "csv", true, "file size");
        long csvRows = expectedTabularRows(fixture, false).size() + 1L;
        assertEquals(csv.length, exportCsvFromService(serviceWith(limits(BatteryTransferService.MAX_FILE_BYTES,
                BatteryTransferService.MAX_EXPANDED_BYTES, BatteryTransferService.MAX_ZIP_ENTRIES, csvRows)),
                true).length);
        assertLimitFailure(serviceWith(limits(BatteryTransferService.MAX_FILE_BYTES,
                BatteryTransferService.MAX_EXPANDED_BYTES, BatteryTransferService.MAX_ZIP_ENTRIES, csvRows - 1)),
                "csv", true, "worksheet row");

        byte[] xlsx = production.export("xlsx", false).content();
        Map<String, byte[]> parts = unzipWorkbook(xlsx);
        long expandedBytes = parts.values().stream().mapToLong(bytes -> bytes.length).sum();
        long entries = parts.size();
        long rows = expectedTabularRows(fixture, false).size() + 1L;
        assertEquals(entries, 5L);
        assertEquals(xlsx.length, serviceWith(limits(xlsx.length, expandedBytes, entries, rows))
                .export("xlsx", false).content().length);
        assertLimitFailure(serviceWith(limits(xlsx.length - 1, expandedBytes, entries, rows)),
                "xlsx", false, "file size");
        assertEquals(xlsx.length, serviceWith(limits(BatteryTransferService.MAX_FILE_BYTES, expandedBytes,
                entries, rows)).export("xlsx", false).content().length);
        assertLimitFailure(serviceWith(limits(BatteryTransferService.MAX_FILE_BYTES, expandedBytes - 1,
                entries, rows)), "xlsx", false, "expanded workbook");
        assertEquals(xlsx.length, serviceWith(limits(BatteryTransferService.MAX_FILE_BYTES,
                BatteryTransferService.MAX_EXPANDED_BYTES, entries, rows)).export("xlsx", false).content().length);
        assertLimitFailure(serviceWith(limits(BatteryTransferService.MAX_FILE_BYTES,
                BatteryTransferService.MAX_EXPANDED_BYTES, entries - 1, rows)),
                "xlsx", false, "ZIP entry");
        assertEquals(xlsx.length, serviceWith(limits(BatteryTransferService.MAX_FILE_BYTES,
                BatteryTransferService.MAX_EXPANDED_BYTES, BatteryTransferService.MAX_ZIP_ENTRIES, rows))
                .export("xlsx", false).content().length);
        assertLimitFailure(serviceWith(limits(BatteryTransferService.MAX_FILE_BYTES,
                BatteryTransferService.MAX_EXPANDED_BYTES, BatteryTransferService.MAX_ZIP_ENTRIES, rows - 1)),
                "xlsx", false, "worksheet row");
    }

    private void assertLimitFailure(BatteryTransferService service, String format, boolean bom,
            String description) {
        ApiException failure = assertThrows(ApiException.class, () -> service.export(format, bom));
        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatus());
        assertTrue(failure.getMessage().contains(description),
                "Expected limit description '" + description + "' but was: " + failure.getMessage());
    }

    private void assertSuccessfulDownload(MockHttpServletRequestBuilder request, String format,
            String expectedMediaType, Fixture fixture) throws Exception {
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        var response = result.getResponse();
        byte[] bytes = response.getContentAsByteArray();
        MediaType expected = MediaType.parseMediaType(expectedMediaType);
        assertEquals(expected, MediaType.parseMediaType(response.getContentType()), format + " media type");
        assertEquals(bytes.length, response.getContentLength(), format + " content length");
        assertEquals(String.valueOf(bytes.length), response.getHeader(HttpHeaders.CONTENT_LENGTH));
        assertEquals("no-store", response.getHeader(HttpHeaders.CACHE_CONTROL));
        String disposition = response.getHeader(HttpHeaders.CONTENT_DISPOSITION);
        assertNotNull(disposition);
        assertTrue(disposition.startsWith("attachment;"), disposition);
        assertTrue(disposition.contains("filename=\"battery-data." + format + "\""), disposition);
        assertTrue(bytes.length > 0);
        assertNotNull(fixture);
    }

    private void assertUnauthorized(MockHttpServletRequestBuilder request) throws Exception {
        MvcResult result = mockMvc.perform(request).andExpect(status().isUnauthorized()).andReturn();
        assertApiError(result, 401);
    }

    private void assertBadRequest(MvcResult result) throws Exception {
        assertEquals(400, result.getResponse().getStatus());
        assertApiError(result, 400);
    }

    private void assertBodylessNotAcceptable(MvcResult result) throws Exception {
        var response = result.getResponse();
        assertEquals(406, response.getStatus());
        assertEquals(0, response.getContentAsByteArray().length);
        assertNull(response.getHeader(HttpHeaders.CONTENT_DISPOSITION));
    }

    private void assertApiError(MvcResult result, int expectedStatus) throws Exception {
        var response = result.getResponse();
        assertTrue(response.getContentType() != null
                && response.getContentType().startsWith("application/json"), response.getContentType());
        JsonNode body = MAPPER.readTree(response.getContentAsByteArray());
        assertEquals(Set.of("timestamp", "status", "error", "message", "fieldErrors"), fieldNames(body));
        assertTrue(body.path("timestamp").isTextual());
        assertTrue(body.path("status").isIntegralNumber());
        assertEquals(expectedStatus, body.path("status").intValue());
        assertTrue(body.path("error").isTextual());
        assertTrue(body.path("message").isTextual() && !body.path("message").asText().isBlank());
        assertTrue(body.path("fieldErrors").isObject());
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private MockHttpServletRequestBuilder exportRequest(String token, String format) {
        MockHttpServletRequestBuilder request = get("/api/battery-transfers/export").param("format", format);
        return token == null ? request : authenticated(request, token);
    }

    private BatteryTransferService serviceWith(BatteryTransferService.Limits limits) {
        return new BatteryTransferService(batteryRepository, chargeRepository, limits);
    }

    private BatteryTransferService.Limits limits(long file, long expanded, long entries, long rows) {
        return new BatteryTransferService.Limits(file, expanded, entries, rows);
    }

    private Fixture seedFixture(boolean bulkPages) {
        Pilot pilotA = new Pilot("Pilot Ω A", "Synthetic description", "REG-A-" + shortId());
        pilotA.setTransferKey("pilot-a");
        pilotA = pilotRepository.saveAndFlush(pilotA);
        Pilot pilotB = new Pilot("Pilot B", null, "REG-B-" + shortId());
        pilotB.setTransferKey("pilot-b");
        pilotB = pilotRepository.saveAndFlush(pilotB);

        Battery shared = new Battery(pilotA, "Pack Ω \"quoted\",\nline =1+1", 3,
                new BigDecimal("2200.00"), new BigDecimal("45.00"));
        shared.setTransferKey("battery-a-shared");
        shared.addPilot(pilotB);
        shared.setPurchaseDate(LocalDate.of(2023, 4, 5));
        shared.setWeightGrams(new BigDecimal("123.45"));
        shared.setMetadata("=Mfr Ω", "'=LiPo", new BigDecimal("10.50"), new BigDecimal("80.25"));
        shared.initializeDevelopmentState(17, BatteryStatus.ACTIVE);
        shared = batteryRepository.saveAndFlush(shared);

        Battery retired = new Battery(pilotA, "Retired pack", 4,
                new BigDecimal("3000.00"), null);
        retired.setTransferKey("battery-m-retired");
        retired.initializeDevelopmentState(null, BatteryStatus.RETIRED);
        retired = batteryRepository.saveAndFlush(retired);

        Battery empty = new Battery(pilotB, "No charge pack", 2,
                new BigDecimal("1500.00"), null);
        empty.setTransferKey("battery-b-empty");
        empty.setMetadata("Maker B", null, null, null);
        empty = batteryRepository.saveAndFlush(empty);

        Battery bulk = new Battery(pilotA, "Bulk charge pack", 3,
                new BigDecimal("5000.00"), new BigDecimal("20.00"));
        bulk.setTransferKey("battery-z-bulk");
        bulk.setMetadata("Bulk Maker", "LiIon", new BigDecimal("5.00"), null);
        bulk.initializeDevelopmentState(bulkPages ? 101 : 2, BatteryStatus.ACTIVE);
        bulk = batteryRepository.saveAndFlush(bulk);

        List<Battery> pageBatteries = new ArrayList<>();
        if (bulkPages) {
            for (int index = 0; index <= 100; index++) {
                Battery pageBattery = new Battery(pilotA, "Page pack " + index, 1,
                        new BigDecimal("1000.00"), null);
                pageBattery.setTransferKey("battery-page-" + String.format("%03d", index));
                pageBatteries.add(pageBattery);
            }
            batteryRepository.saveAll(pageBatteries);
            batteryRepository.flush();
        }

        List<Charge> charges = new ArrayList<>();
        charges.add(new Charge(shared.getId(), Instant.parse("2025-02-04T05:06:07Z"),
                new BigDecimal("1800.25"),
                List.of(new BigDecimal("3.720"), new BigDecimal("3.710"), new BigDecimal("3.730")),
                List.of(new BigDecimal("0.001000000"), new BigDecimal("0.002000000"), new BigDecimal("0.003000000"))));
        charges.getLast().setTransferKey("charge-c2");
        charges.add(new Charge(shared.getId(), Instant.parse("2025-02-03T04:05:06.789Z"),
                new BigDecimal("1500.00"),
                List.of(new BigDecimal("3.650"), new BigDecimal("3.660"), new BigDecimal("3.670")), null));
        charges.getLast().setTransferKey("charge-a1");
        charges.add(new Charge(shared.getId(), Instant.parse("2025-02-05T06:07:08Z"),
                new BigDecimal("1900.50"),
                List.of(new BigDecimal("3.800"), new BigDecimal("3.810"), new BigDecimal("3.820")),
                List.of(new BigDecimal("0.002500000"), new BigDecimal("0.002600000"), new BigDecimal("0.002700000"))));
        charges.getLast().setTransferKey("charge-b3");
        Charge retiredCharge = new Charge(retired.getId(), Instant.parse("2025-02-06T07:08:09Z"),
                new BigDecimal("2000.00"),
                List.of(new BigDecimal("4.100"), new BigDecimal("4.110"), new BigDecimal("4.120"),
                        new BigDecimal("4.130")), null);
        retiredCharge.setTransferKey("charge-retired");
        charges.add(retiredCharge);
        int bulkChargeCount = bulkPages ? 101 : 2;
        for (int index = 0; index < bulkChargeCount; index++) {
            Charge charge = new Charge(bulk.getId(),
                    Instant.parse("2025-03-01T00:00:00Z").plusSeconds(index * 60L),
                    new BigDecimal("1000.00").add(BigDecimal.valueOf(index)),
                    List.of(new BigDecimal("3.700"), new BigDecimal("3.701"), new BigDecimal("3.702")),
                    index % 2 == 0 ? null
                            : List.of(new BigDecimal("0.001000000"), new BigDecimal("0.002000000"), new BigDecimal("0.003000000")));
            charge.setTransferKey("charge-bulk-" + String.format("%03d", index));
            charges.add(charge);
        }
        chargeRepository.saveAll(charges);
        chargeRepository.flush();

        List<ExpectedBattery> expectedBatteries = new ArrayList<>();
        expectedBatteries.add(new ExpectedBattery("battery-a-shared", List.of("pilot-a", "pilot-b"),
                "Pack Ω \"quoted\",\nline =1+1", 3, new BigDecimal("2200.00"), new BigDecimal("45.00"),
                new BigDecimal("10.50"), new BigDecimal("80.25"), "=Mfr Ω", "'=LiPo",
                new BigDecimal("123.45"), 17, LocalDate.of(2023, 4, 5), "ACTIVE"));
        expectedBatteries.add(new ExpectedBattery("battery-b-empty", List.of("pilot-b"),
                "No charge pack", 2, new BigDecimal("1500.00"), null, null, null, "Maker B", null,
                null, 0, null, "ACTIVE"));
        expectedBatteries.add(new ExpectedBattery("battery-m-retired", List.of("pilot-a"),
                "Retired pack", 4, new BigDecimal("3000.00"), null, null, null, null, null,
                null, null, null, "RETIRED"));
        expectedBatteries.add(new ExpectedBattery("battery-z-bulk", List.of("pilot-a"),
                "Bulk charge pack", 3, new BigDecimal("5000.00"), new BigDecimal("20.00"),
                new BigDecimal("5.00"), null, "Bulk Maker", "LiIon", null, bulkChargeCount,
                null, "ACTIVE"));
        for (int index = 0; index <= 100 && bulkPages; index++) {
            expectedBatteries.add(new ExpectedBattery("battery-page-" + String.format("%03d", index),
                    List.of("pilot-a"), "Page pack " + index, 1, new BigDecimal("1000.00"), null,
                    null, null, null, null, null, 0, null, "ACTIVE"));
        }
        expectedBatteries.sort(Comparator.comparing(ExpectedBattery::key));

        List<ExpectedCharge> expectedCharges = new ArrayList<>();
        expectedCharges.add(new ExpectedCharge("charge-a1", "battery-a-shared",
                Instant.parse("2025-02-03T04:05:06.789Z"), new BigDecimal("1500.00"),
                List.of(new BigDecimal("3.650"), new BigDecimal("3.660"), new BigDecimal("3.670")), null));
        expectedCharges.add(new ExpectedCharge("charge-b3", "battery-a-shared",
                Instant.parse("2025-02-05T06:07:08Z"), new BigDecimal("1900.50"),
                List.of(new BigDecimal("3.800"), new BigDecimal("3.810"), new BigDecimal("3.820")),
                List.of(new BigDecimal("0.002500000"), new BigDecimal("0.002600000"), new BigDecimal("0.002700000"))));
        expectedCharges.add(new ExpectedCharge("charge-c2", "battery-a-shared",
                Instant.parse("2025-02-04T05:06:07Z"), new BigDecimal("1800.25"),
                List.of(new BigDecimal("3.720"), new BigDecimal("3.710"), new BigDecimal("3.730")),
                List.of(new BigDecimal("0.001000000"), new BigDecimal("0.002000000"), new BigDecimal("0.003000000"))));
        expectedCharges.add(new ExpectedCharge("charge-retired", "battery-m-retired",
                Instant.parse("2025-02-06T07:08:09Z"), new BigDecimal("2000.00"),
                List.of(new BigDecimal("4.100"), new BigDecimal("4.110"), new BigDecimal("4.120"),
                        new BigDecimal("4.130")), null));
        for (int index = 0; index < bulkChargeCount; index++) {
            expectedCharges.add(new ExpectedCharge("charge-bulk-" + String.format("%03d", index),
                    "battery-z-bulk", Instant.parse("2025-03-01T00:00:00Z").plusSeconds(index * 60L),
                    new BigDecimal("1000.00").add(BigDecimal.valueOf(index)),
                    List.of(new BigDecimal("3.700"), new BigDecimal("3.701"), new BigDecimal("3.702")),
                    index % 2 == 0 ? null
                            : List.of(new BigDecimal("0.001000000"), new BigDecimal("0.002000000"), new BigDecimal("0.003000000"))));
        }
        expectedCharges.sort(Comparator.comparing(ExpectedCharge::key));
        assertNotNull(empty);
        return new Fixture(expectedBatteries, expectedCharges);
    }

    private void assertJsonDocument(byte[] bytes, Fixture fixture) throws Exception {
        String text = decodeUtf8(bytes);
        JsonNode root = MAPPER.readTree(text);
        assertTrue(root.isObject());
        assertEquals(Set.of("formatVersion", "batteries", "charges"), fieldNames(root));
        assertTrue(root.path("formatVersion").isIntegralNumber());
        assertEquals(1, root.path("formatVersion").intValue());
        assertNoForbiddenProperties(root);
        JsonNode batteries = root.path("batteries");
        JsonNode charges = root.path("charges");
        assertTrue(batteries.isArray());
        assertTrue(charges.isArray());
        assertEquals(fixture.batteries().size(), batteries.size());
        assertEquals(fixture.charges().size(), charges.size());
        List<String> batteryKeys = new ArrayList<>();
        for (int index = 0; index < fixture.batteries().size(); index++) {
            ExpectedBattery expected = fixture.batteries().get(index);
            JsonNode actual = batteries.get(index);
            batteryKeys.add(actual.path("key").asText());
            assertEquals(Set.of("key", "pilotKeys", "name", "cellCount", "capacity", "cRating",
                    "chargeCRating", "maxDischargeCRating", "manufacturer", "batteryType", "weightGrams",
                    "cycles", "purchaseDate", "status"), fieldNames(actual));
            assertEquals(expected.key(), actual.path("key").asText());
            assertEquals(expected.pilotKeys(), stringList(actual.path("pilotKeys")));
            assertEquals(expected.name(), actual.path("name").asText());
            assertIntField(actual, "cellCount", expected.cellCount());
            assertDecimalField(actual, "capacity", expected.capacity());
            assertDecimalField(actual, "cRating", expected.cRating());
            assertDecimalField(actual, "chargeCRating", expected.chargeCRating());
            assertDecimalField(actual, "maxDischargeCRating", expected.maxDischargeCRating());
            assertTextField(actual, "manufacturer", expected.manufacturer());
            assertTextField(actual, "batteryType", expected.batteryType());
            assertDecimalField(actual, "weightGrams", expected.weightGrams());
            assertIntField(actual, "cycles", expected.cycles());
            assertTextField(actual, "purchaseDate", expected.purchaseDate() == null
                    ? null : expected.purchaseDate().toString());
            assertEquals(expected.status(), actual.path("status").asText());
        }
        assertEquals(fixture.batteryKeys(), batteryKeys);
        List<String> chargeKeys = new ArrayList<>();
        for (int index = 0; index < fixture.charges().size(); index++) {
            ExpectedCharge expected = fixture.charges().get(index);
            JsonNode actual = charges.get(index);
            chargeKeys.add(actual.path("key").asText());
            assertEquals(Set.of("key", "batteryKey", "chargedAt", "capacityCharged", "cellVoltages",
                    "cellResistances"), fieldNames(actual));
            assertEquals(expected.key(), actual.path("key").asText());
            assertEquals(expected.batteryKey(), actual.path("batteryKey").asText());
            assertEquals(expected.chargedAt().toString(), actual.path("chargedAt").asText());
            assertDecimalField(actual, "capacityCharged", expected.capacityCharged());
            assertDecimalArray(actual.path("cellVoltages"), expected.cellVoltages());
            assertDecimalArrayOrNull(actual.path("cellResistances"), expected.cellResistances());
        }
        assertEquals(fixture.chargeKeys(), chargeKeys);
    }

    private void assertSqliteDocument(byte[] bytes, Fixture fixture) throws Exception {
        Path file = Files.createTempFile("battery-export-sqlite-", ".sqlite");
        try {
            Files.write(file, bytes);
            try (Connection connection = DriverManager.getConnection(
                    "jdbc:sqlite:" + file.toAbsolutePath())) {
                assertEquals("ok", singleString(connection, "pragma integrity_check"));
                assertEquals(0, countRows(connection, "pragma foreign_key_check"));
                try (Statement statement = connection.createStatement();
                        ResultSet result = statement.executeQuery(
                                "select name from sqlite_master where type = 'table' order by name")) {
                    Set<String> tables = new LinkedHashSet<>();
                    while (result.next()) {
                        tables.add(result.getString(1));
                    }
                    assertEquals(Set.of("battery_transfer_meta", "batteries", "battery_pilots", "charges"),
                            tables);
                }
                assertEquals(List.of("format_version"), columnNames(connection, "battery_transfer_meta"));
                assertEquals(BATTERY_COLUMNS, columnNames(connection, "batteries"));
                assertEquals(List.of("battery_key", "pilot_key"), columnNames(connection, "battery_pilots"));
                assertEquals(CHARGE_COLUMNS, columnNames(connection, "charges"));
                for (String column : List.of("capacity_charged", "cell_voltages", "cell_resistances")) {
                    assertEquals("TEXT", columnType(connection, "charges", column).toUpperCase());
                }
                for (String column : DECIMAL_BATTERY_COLUMNS) {
                    assertEquals("TEXT", columnType(connection, "batteries", column).toUpperCase());
                }
                try (Statement statement = connection.createStatement();
                        ResultSet result = statement.executeQuery(
                                "select format_version from battery_transfer_meta")) {
                    assertTrue(result.next());
                    assertEquals(1, result.getInt(1));
                    assertFalse(result.next());
                }
                assertSqliteBatteries(connection, fixture);
                assertSqlitePilots(connection, fixture);
                assertSqliteCharges(connection, fixture);
            }
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private void assertSqliteBatteries(Connection connection, Fixture fixture) throws Exception {
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("select " + String.join(", ", BATTERY_COLUMNS)
                        + " from batteries order by key")) {
            int index = 0;
            while (result.next()) {
                ExpectedBattery expected = fixture.batteries().get(index++);
                assertEquals(expected.key(), result.getString("key"));
                assertEquals(expected.name(), result.getString("name"));
                assertEquals(expected.cellCount(), result.getInt("cell_count"));
                assertSqliteDecimal(result.getString("capacity"), expected.capacity(), "capacity");
                assertSqliteDecimal(result.getString("c_rating"), expected.cRating(), "c_rating");
                assertSqliteDecimal(result.getString("charge_c_rating"), expected.chargeCRating(), "charge_c_rating");
                assertSqliteDecimal(result.getString("max_discharge_c_rating"), expected.maxDischargeCRating(),
                        "max_discharge_c_rating");
                assertEquals(expected.manufacturer(), result.getString("manufacturer"));
                assertEquals(expected.batteryType(), result.getString("battery_type"));
                assertSqliteDecimal(result.getString("weight_grams"), expected.weightGrams(), "weight_grams");
                assertSqliteInteger(result.getObject("cycles"), expected.cycles(), "cycles");
                assertEquals(expected.purchaseDate() == null ? null : expected.purchaseDate().toString(),
                        result.getString("purchase_date"));
                assertEquals(expected.status(), result.getString("status"));
            }
            assertEquals(fixture.batteries().size(), index);
        }
    }

    private void assertSqlitePilots(Connection connection, Fixture fixture) throws Exception {
        Map<String, List<String>> actual = new LinkedHashMap<>();
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(
                        "select battery_key, pilot_key from battery_pilots order by battery_key, pilot_key")) {
            while (result.next()) {
                actual.computeIfAbsent(result.getString(1), key -> new ArrayList<>()).add(result.getString(2));
            }
        }
        Map<String, List<String>> expected = new LinkedHashMap<>();
        for (ExpectedBattery battery : fixture.batteries()) {
            List<String> keys = new ArrayList<>(battery.pilotKeys());
            keys.sort(Comparator.naturalOrder());
            expected.put(battery.key(), keys);
        }
        assertEquals(expected, actual);
    }

    private void assertSqliteCharges(Connection connection, Fixture fixture) throws Exception {
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("select " + String.join(", ", CHARGE_COLUMNS)
                        + " from charges order by key")) {
            int index = 0;
            while (result.next()) {
                ExpectedCharge expected = fixture.charges().get(index++);
                assertEquals(expected.key(), result.getString("key"));
                assertEquals(expected.batteryKey(), result.getString("battery_key"));
                assertEquals(expected.chargedAt(), Instant.parse(result.getString("charged_at")));
                assertEquals(expected.chargedAt().toString(), result.getString("charged_at"));
                assertSqliteDecimal(result.getString("capacity_charged"), expected.capacityCharged(),
                        "capacity_charged");
                assertDecimalJsonArray(result.getString("cell_voltages"), expected.cellVoltages());
                String resistances = result.getString("cell_resistances");
                if (expected.cellResistances() == null) {
                    assertNull(resistances);
                } else {
                    assertDecimalJsonArray(resistances, expected.cellResistances());
                }
            }
            assertEquals(fixture.charges().size(), index);
        }
    }

    private void assertCsvDocument(byte[] bytes, boolean expectedBom, List<List<String>> expectedRows) {
        assertTrue(startsWithBom(bytes) == expectedBom);
        List<List<String>> rows = parseCsv(bytes);
        assertEquals(TABULAR_HEADERS, rows.getFirst());
        assertEquals(expectedRows, rows.subList(1, rows.size()));
    }

    private void assertXlsxDocument(byte[] bytes, List<List<String>> expectedRows) throws Exception {
        Map<String, byte[]> parts = unzipWorkbook(bytes);
        List<String> expectedEntries = List.of("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml",
                "xl/_rels/workbook.xml.rels", "xl/worksheets/sheet1.xml");
        assertEquals(expectedEntries, new ArrayList<>(parts.keySet()));
        assertFalse(parts.keySet().stream().anyMatch(name -> name.endsWith("vbaProject.bin")));
        assertTrue(new String(parts.get("[Content_Types].xml"), StandardCharsets.UTF_8)
                .contains("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"));
        assertTrue(new String(parts.get("_rels/.rels"), StandardCharsets.UTF_8)
                .contains("Target=\"xl/workbook.xml\""));
        assertTrue(new String(parts.get("xl/_rels/workbook.xml.rels"), StandardCharsets.UTF_8)
                .contains("Target=\"worksheets/sheet1.xml\""));
        Document workbook = parseXml(parts.get("xl/workbook.xml"));
        Element sheet = (Element) workbook.getElementsByTagNameNS("*", "sheet").item(0);
        assertEquals("Battery data", sheet.getAttribute("name"));
        Document worksheet = parseXml(parts.get("xl/worksheets/sheet1.xml"));
        assertEquals(0, worksheet.getElementsByTagNameNS("*", "f").getLength(),
                "XLSX battery exports must not contain formulas");
        Map<String, Cell> cells = new HashMap<>();
        Map<Integer, Map<Integer, Cell>> rowCells = new LinkedHashMap<>();
        for (Element rowElement : elements(worksheet, "row")) {
            int rowNumber = Integer.parseInt(rowElement.getAttribute("r"));
            Map<Integer, Cell> byColumn = new LinkedHashMap<>();
            for (Element cellElement : elements(rowElement, "c")) {
                String reference = cellElement.getAttribute("r");
                int column = columnIndex(reference);
                String type = cellElement.hasAttribute("t") ? cellElement.getAttribute("t") : "";
                String value = cellText(cellElement, type);
                Cell cell = new Cell(value, type);
                cells.put(reference, cell);
                byColumn.put(column, cell);
            }
            rowCells.put(rowNumber, byColumn);
        }
        assertEquals(expectedRows.size() + 1, rowCells.size());
        Map<Integer, Cell> headerRow = rowCells.get(1);
        for (int column = 0; column < TABULAR_HEADERS.size(); column++) {
            Cell cell = headerRow.get(column);
            assertNotNull(cell, "Header column " + column);
            assertEquals("inlineStr", cell.type());
            assertEquals(TABULAR_HEADERS.get(column), cell.value());
        }
        for (int rowIndex = 0; rowIndex < expectedRows.size(); rowIndex++) {
            List<String> expected = expectedRows.get(rowIndex);
            Map<Integer, Cell> actual = rowCells.get(rowIndex + 2);
            assertNotNull(actual, "Row " + (rowIndex + 2));
            assertEquals(TABULAR_HEADERS.size(), actual.size());
            for (int column = 0; column < expected.size(); column++) {
                String expectedValue = expected.get(column);
                Cell cell = actual.get(column);
                assertNotNull(cell, "Cell row " + (rowIndex + 2) + " column " + column);
                assertEquals(expectedValue, cell.value(), "Row " + (rowIndex + 2) + " column " + column);
                if (expectedValue.isEmpty()) {
                    assertEquals("", cell.type());
                } else if (NUMERIC_TABULAR_COLUMNS.contains(TABULAR_HEADERS.get(column))) {
                    assertEquals("", cell.type(), "Numeric cell type at row " + (rowIndex + 2)
                            + " column " + column);
                } else {
                    assertEquals("inlineStr", cell.type(), "Text cell type at row " + (rowIndex + 2)
                            + " column " + column);
                }
            }
        }
        assertNotNull(cells);
    }

    private List<List<String>> expectedTabularRows(Fixture fixture, boolean protectFormula) {
        Map<String, List<ExpectedCharge>> chargesByBattery = new HashMap<>();
        for (ExpectedCharge charge : fixture.charges()) {
            chargesByBattery.computeIfAbsent(charge.batteryKey(), key -> new ArrayList<>()).add(charge);
        }
        List<List<String>> rows = new ArrayList<>();
        for (ExpectedBattery battery : fixture.batteries()) {
            List<ExpectedCharge> charges = new ArrayList<>(
                    chargesByBattery.getOrDefault(battery.key(), List.of()));
            charges.sort(Comparator.comparing(ExpectedCharge::key));
            if (charges.isEmpty()) {
                rows.add(tabularRow(battery, null, protectFormula));
            } else {
                for (ExpectedCharge charge : charges) {
                    rows.add(tabularRow(battery, charge, protectFormula));
                }
            }
        }
        return rows;
    }

    private List<String> tabularRow(ExpectedBattery battery, ExpectedCharge charge, boolean protectFormula) {
        List<String> row = new ArrayList<>(TABULAR_HEADERS.size());
        row.add(battery.key());
        row.add(jsonStringArray(battery.pilotKeys()));
        row.add(battery.name());
        row.add(Integer.toString(battery.cellCount()));
        row.add(decimalText(battery.capacity()));
        row.add(decimalText(battery.cRating()));
        row.add(decimalText(battery.chargeCRating()));
        row.add(decimalText(battery.maxDischargeCRating()));
        row.add(textValue(battery.manufacturer()));
        row.add(textValue(battery.batteryType()));
        row.add(decimalText(battery.weightGrams()));
        row.add(battery.cycles() == null ? "" : battery.cycles().toString());
        row.add(battery.purchaseDate() == null ? "" : battery.purchaseDate().toString());
        row.add(battery.status());
        if (charge == null) {
            row.add("");
            row.add("");
            row.add("");
            row.add("");
            row.add("");
        } else {
            row.add(charge.key());
            row.add(charge.chargedAt().toString());
            row.add(decimalText(charge.capacityCharged()));
            row.add(jsonDecimalArray(charge.cellVoltages()));
            row.add(charge.cellResistances() == null ? "" : jsonDecimalArray(charge.cellResistances()));
        }
        if (protectFormula) {
            return row.stream().map(this::protectFormula).toList();
        }
        return row;
    }

    private String protectFormula(String value) {
        if (value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        return first == '\'' || "=+-@".indexOf(first) >= 0 || first == '\t' || first == '\r'
                ? "'" + value : value;
    }

    private String decimalText(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    private String textValue(String value) {
        return value == null ? "" : value;
    }

    private String jsonStringArray(List<String> values) {
        return values.stream().map(value -> "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .collect(Collectors.joining(",", "[", "]"));
    }

    private String jsonDecimalArray(List<BigDecimal> values) {
        if (values == null) {
            return "[]";
        }
        return values.stream().map(BigDecimal::toPlainString).collect(Collectors.joining(",", "[", "]"));
    }

    private List<List<String>> parseCsv(byte[] bytes) {
        String text = decodeUtf8(startsWithBom(bytes) ? java.util.Arrays.copyOfRange(bytes, 3, bytes.length)
                : bytes);
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (quoted) {
                if (character == '"' && index + 1 < text.length() && text.charAt(index + 1) == '"') {
                    field.append('"');
                    index++;
                } else if (character == '"') {
                    quoted = false;
                } else {
                    field.append(character);
                }
            } else if (character == '"' && field.length() == 0) {
                quoted = true;
            } else if (character == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (character == '\r' && index + 1 < text.length() && text.charAt(index + 1) == '\n') {
                row.add(field.toString());
                field.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
                index++;
            } else if (character == '\n' || character == '\r') {
                throw new AssertionError("CSV must use CRLF record endings");
            } else {
                field.append(character);
            }
        }
        assertFalse(quoted, "CSV ended inside a quoted field");
        if (!row.isEmpty() || field.length() > 0) {
            row.add(field.toString());
            rows.add(row);
        }
        return rows;
    }

    private Map<String, byte[]> unzipWorkbook(byte[] bytes) throws Exception {
        Map<String, byte[]> parts = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                zip.transferTo(output);
                assertNull(parts.put(entry.getName(), output.toByteArray()), "Duplicate ZIP entry");
            }
        }
        return parts;
    }

    private Document parseXml(byte[] bytes) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
    }

    private List<Element> elements(Document document, String localName) {
        return elements(document.getElementsByTagNameNS("*", localName));
    }

    private List<Element> elements(Element element, String localName) {
        return elements(element.getElementsByTagNameNS("*", localName));
    }

    private List<Element> elements(NodeList list) {
        List<Element> result = new ArrayList<>();
        for (int index = 0; index < list.getLength(); index++) {
            result.add((Element) list.item(index));
        }
        return result;
    }

    private int columnIndex(String reference) {
        int result = 0;
        for (char character : reference.toCharArray()) {
            if (!Character.isLetter(character)) {
                break;
            }
            result = result * 26 + character - 'A' + 1;
        }
        return result - 1;
    }

    private String cellText(Element cell, String type) {
        String tag = "inlineStr".equals(type) ? "t" : "v";
        NodeList nodes = cell.getElementsByTagNameNS("*", tag);
        return nodes.getLength() == 0 ? "" : nodes.item(0).getTextContent();
    }

    private boolean startsWithBom(byte[] bytes) {
        return bytes.length >= 3 && bytes[0] == (byte) 0xEF && bytes[1] == (byte) 0xBB
                && bytes[2] == (byte) 0xBF;
    }

    private String decodeUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException exception) {
            throw new AssertionError("Expected strict UTF-8 content", exception);
        }
    }

    private String singleString(Connection connection, String query) throws Exception {
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(query)) {
            assertTrue(result.next());
            return result.getString(1);
        }
    }

    private int countRows(Connection connection, String query) throws Exception {
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(query)) {
            int count = 0;
            while (result.next()) {
                count++;
            }
            return count;
        }
    }

    private List<String> columnNames(Connection connection, String table) throws Exception {
        List<String> names = new ArrayList<>();
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("pragma table_info(" + table + ")")) {
            while (result.next()) {
                names.add(result.getString("name"));
            }
        }
        return names;
    }

    private String columnType(Connection connection, String table, String column) throws Exception {
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("pragma table_info(" + table + ")")) {
            while (result.next()) {
                if (column.equals(result.getString("name"))) {
                    return result.getString("type");
                }
            }
        }
        throw new AssertionError("Missing column " + table + "." + column);
    }

    private void assertSqliteDecimal(String actual, BigDecimal expected, String label) {
        if (expected == null) {
            assertNull(actual, label);
        } else {
            assertNotNull(actual, label);
            assertFalse(actual.toUpperCase().contains("E"), label + " must be plain decimal text");
            assertEquals(0, new BigDecimal(actual).compareTo(expected), label);
        }
    }

    private void assertSqliteInteger(Object actual, Integer expected, String label) {
        if (expected == null) {
            assertNull(actual, label);
        } else {
            assertEquals(expected, ((Number) actual).intValue(), label);
        }
    }

    private void assertDecimalJsonArray(String json, List<BigDecimal> expected) throws Exception {
        JsonNode array = MAPPER.readTree(json);
        assertTrue(array.isArray());
        assertDecimalArray(array, expected);
    }

    private void assertDecimalField(JsonNode node, String field, BigDecimal expected) {
        JsonNode value = node.get(field);
        assertNotNull(value, field);
        if (expected == null) {
            assertTrue(value.isNull(), field + " must be explicit null");
        } else {
            assertTrue(value.isNumber(), field + " must be a JSON number");
            assertEquals(0, value.decimalValue().compareTo(expected), field);
        }
    }

    private void assertIntField(JsonNode node, String field, Integer expected) {
        JsonNode value = node.get(field);
        assertNotNull(value, field);
        if (expected == null) {
            assertTrue(value.isNull(), field + " must be explicit null");
        } else {
            assertTrue(value.isIntegralNumber(), field + " must be a JSON integer");
            assertEquals(expected.intValue(), value.intValue(), field);
        }
    }

    private void assertTextField(JsonNode node, String field, String expected) {
        JsonNode value = node.get(field);
        assertNotNull(value, field);
        if (expected == null) {
            assertTrue(value.isNull(), field + " must be explicit null");
        } else {
            assertTrue(value.isTextual(), field + " must be a JSON string");
            assertEquals(expected, value.textValue(), field);
        }
    }

    private void assertDecimalArray(JsonNode array, List<BigDecimal> expected) {
        assertTrue(array.isArray());
        assertEquals(expected.size(), array.size());
        for (int index = 0; index < expected.size(); index++) {
            JsonNode value = array.get(index);
            assertTrue(value.isNumber());
            assertEquals(0, value.decimalValue().compareTo(expected.get(index)), "index " + index);
        }
    }

    private void assertDecimalArrayOrNull(JsonNode array, List<BigDecimal> expected) {
        if (expected == null) {
            assertTrue(array.isNull(), "Expected null decimal array");
        } else {
            assertDecimalArray(array, expected);
        }
    }

    private List<String> stringList(JsonNode array) {
        assertTrue(array.isArray());
        List<String> values = new ArrayList<>();
        for (JsonNode value : array) {
            assertTrue(value.isTextual());
            values.add(value.textValue());
        }
        return values;
    }

    private void assertNoForbiddenProperties(JsonNode node) {
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> {
                assertFalse(FORBIDDEN_PROPERTIES.contains(entry.getKey()),
                        "Forbidden property " + entry.getKey());
                assertNoForbiddenProperties(entry.getValue());
            });
        } else if (node.isArray()) {
            node.forEach(this::assertNoForbiddenProperties);
        }
    }

    private Set<String> fieldNames(JsonNode node) {
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private Set<String> textSet(JsonNode node) {
        Set<String> values = new HashSet<>();
        if (node.isArray()) {
            for (JsonNode item : node) {
                assertTrue(item.isTextual());
                values.add(item.textValue());
            }
        } else if (node.isObject()) {
            node.fieldNames().forEachRemaining(values::add);
        }
        return values;
    }

    private String createRoleUser(String prefix, UserRole role) throws Exception {
        String username = prefix + "-" + shortId();
        userAccountRepository.saveAndFlush(new UserAccount(username, username, null,
                passwordEncoder.encode(USER_PASSWORD), role));
        return login(username, USER_PASSWORD);
    }

    private String login(String username, String password) throws Exception {
        String response = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("token").asText();
    }

    private String shortId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private String mediaByFormat(String format) {
        return switch (format) {
            case "json" -> JSON_MEDIA;
            case "sqlite" -> SQLITE_MEDIA;
            case "csv" -> CSV_MEDIA;
            case "xlsx" -> XLSX_MEDIA;
            default -> throw new IllegalArgumentException(format);
        };
    }

    private List<AcceptCase> concat(List<AcceptCase> base, AcceptCase... extra) {
        List<AcceptCase> result = new ArrayList<>(base);
        result.addAll(List.of(extra));
        return result;
    }

    private record Fixture(List<ExpectedBattery> batteries, List<ExpectedCharge> charges) {
        List<String> batteryKeys() {
            return batteries.stream().map(ExpectedBattery::key).toList();
        }

        List<String> chargeKeys() {
            return charges.stream().map(ExpectedCharge::key).toList();
        }
    }

    private record ExpectedBattery(String key, List<String> pilotKeys, String name, int cellCount,
            BigDecimal capacity, BigDecimal cRating, BigDecimal chargeCRating, BigDecimal maxDischargeCRating,
            String manufacturer, String batteryType, BigDecimal weightGrams, Integer cycles,
            LocalDate purchaseDate, String status) {
    }

    private record ExpectedCharge(String key, String batteryKey, Instant chargedAt,
            BigDecimal capacityCharged, List<BigDecimal> cellVoltages, List<BigDecimal> cellResistances) {
    }

    private record AcceptCase(String name, String value, int expectedStatus) {
    }

    private record Cell(String value, String type) {
    }
}
