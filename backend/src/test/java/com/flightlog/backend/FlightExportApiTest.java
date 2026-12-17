package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=export-admin",
        "flightlog.bootstrap-admin.password=StrongExportPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flight-export-tests;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class FlightExportApiTest {
    private static final List<String> HEADERS = List.of("key", "pilotKey", "airfieldKey", "modelKey",
            "batteryKeys", "takeoffAt", "durationSeconds", "takeoffLandingCount", "event", "eventIsNull",
            "batteryConnectionMode", "pilotName", "airfieldName", "modelName", "batteryNames");
    private static final String XLSX_MEDIA =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final Instant LAST_UTC_INSTANT = Instant.parse("2026-03-01T23:59:59Z");
    private static final Instant NEXT_UTC_INSTANT = Instant.parse("2026-03-02T00:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void exportIncludesEveryMatchingPageAndAppliesEachFilterForAllReaderRoles() throws Exception {
        String admin = login("export-admin", "StrongExportPassword123!");
        TestUser owner = registerUser("owner");
        long ownerPilot = createPilot(owner.token(), "Feature-T15 duplicate");
        long airfield = createAirfield(admin, "T15 Airfield");
        long otherAirfield = createAirfield(admin, "T15 Other Airfield");
        long model = createModel(owner.token(), ownerPilot, "T15 Model");
        long otherModel = createModel(owner.token(), ownerPilot, "T15 Other Model");
        long battery = createBattery(owner.token(), ownerPilot, "T15 Pack");
        long otherBattery = createBattery(owner.token(), ownerPilot, "T15 Other Pack");

        Map<String, String> mainRows = new LinkedHashMap<>();
        for (int index = 0; index < 101; index++) {
            String event = "Feature-T15-row-" + index;
            recordFlight(mainRows, owner.token(), ownerPilot, airfield, model, List.of(battery),
                    Instant.parse("2026-03-01T10:00:00Z").plusSeconds(index * 480L), event);
        }
        Map<String, String> nextDayRows = new LinkedHashMap<>();
        recordFlight(nextDayRows, owner.token(), ownerPilot, airfield, model, List.of(battery),
                NEXT_UTC_INSTANT.plusSeconds(480), "Feature-T15-next-utc-day");
        Map<String, String> otherModelRows = new LinkedHashMap<>();
        recordFlight(otherModelRows, owner.token(), ownerPilot, airfield, otherModel, List.of(battery),
                LAST_UTC_INSTANT, "Feature-T15-other-model");
        Map<String, String> otherAirfieldRows = new LinkedHashMap<>();
        recordFlight(otherAirfieldRows, owner.token(), ownerPilot, otherAirfield, model, List.of(battery),
                LAST_UTC_INSTANT, "Feature-T15-other-airfield");
        Map<String, String> otherBatteryRows = new LinkedHashMap<>();
        recordFlight(otherBatteryRows, owner.token(), ownerPilot, airfield, model, List.of(otherBattery),
                Instant.parse("2026-03-01T23:30:00Z"), "Feature-T15-other-battery");

        TestUser otherOwner = registerUser("other-owner");
        long otherPilot = createPilot(otherOwner.token(), "T15 Other Pilot");
        long otherModelId = createModel(otherOwner.token(), otherPilot, "T15 Foreign Model");
        long otherBatteryId = createBattery(otherOwner.token(), otherPilot, "T15 Foreign Pack");
        Map<String, String> otherPilotRows = new LinkedHashMap<>();
        recordFlight(otherPilotRows, otherOwner.token(), otherPilot, airfield, otherModelId, List.of(otherBatteryId),
                LAST_UTC_INSTANT, "Feature-T15-other-pilot");

        byte[] allRows = exportCsv(admin, Map.of()).content();
        assertEquals(HEADERS, parseCsv(allRows).getFirst());
        Map<String, String> expectedAll = mergeRows(mainRows, nextDayRows, otherModelRows,
                otherAirfieldRows, otherBatteryRows, otherPilotRows);
        assertExportRows(allRows, expectedAll);

        assertFilterRows(admin, Map.of("pilotId", ownerPilot),
                mergeRows(mainRows, nextDayRows, otherModelRows, otherAirfieldRows, otherBatteryRows));
        assertFilterRows(admin, Map.of("modelId", model),
                mergeRows(mainRows, nextDayRows, otherAirfieldRows, otherBatteryRows));
        assertFilterRows(admin, Map.of("airfieldId", airfield),
                mergeRows(mainRows, nextDayRows, otherModelRows, otherBatteryRows, otherPilotRows));
        assertFilterRows(admin, Map.of("batteryId", battery),
                mergeRows(mainRows, nextDayRows, otherModelRows, otherAirfieldRows));
        assertFilterRows(admin, Map.of("fromDate", "2026-03-02"), nextDayRows);
        assertFilterRows(admin, Map.of("toDate", "2026-03-01"),
                mergeRows(mainRows, otherModelRows, otherAirfieldRows, otherBatteryRows, otherPilotRows));
        assertFilterRows(admin, Map.of("pilotId", ownerPilot, "modelId", model, "airfieldId", airfield,
                "batteryId", battery, "fromDate", "2026-03-01", "toDate", "2026-03-01"), mainRows);

        byte[] empty = exportCsv(admin, Map.of("pilotId", Long.MAX_VALUE)).content();
        assertEquals(List.of(HEADERS), parseCsv(empty));
        assertEquals("text/csv;charset=UTF-8", exportCsv(admin, Map.of()).contentType());

        TestUser viewer = registerUser("viewer");
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", viewer.userId()), admin)
                        .content(json(Map.of("role", "VIEWER"))))
                .andExpect(status().isOk());
        String viewerToken = login(viewer.username(), "PilotPassword123!");
        for (String token : List.of(owner.token(), viewerToken)) {
            assertEquals(new String(allRows, StandardCharsets.UTF_8),
                    new String(exportCsv(token, Map.of()).content(), StandardCharsets.UTF_8));
        }
        for (String token : List.of(admin, owner.token(), viewerToken)) {
            assertExportRows(exportCsv(token, Map.of()).content(), expectedAll);
        }
        for (String token : List.of(admin, owner.token(), viewerToken)) {
            assertFilterRows(token, Map.of("pilotId", ownerPilot),
                    mergeRows(mainRows, nextDayRows, otherModelRows, otherAirfieldRows, otherBatteryRows));
            assertFilterRows(token, Map.of("modelId", model),
                    mergeRows(mainRows, nextDayRows, otherAirfieldRows, otherBatteryRows));
            assertFilterRows(token, Map.of("airfieldId", airfield),
                    mergeRows(mainRows, nextDayRows, otherModelRows, otherBatteryRows, otherPilotRows));
            assertFilterRows(token, Map.of("batteryId", battery),
                    mergeRows(mainRows, nextDayRows, otherModelRows, otherAirfieldRows));
            assertFilterRows(token, Map.of("fromDate", "2026-03-02"), nextDayRows);
            assertFilterRows(token, Map.of("toDate", "2026-03-01"),
                    mergeRows(mainRows, otherModelRows, otherAirfieldRows, otherBatteryRows, otherPilotRows));
            assertFilterRows(token, Map.of("pilotId", ownerPilot, "modelId", model, "airfieldId", airfield,
                    "batteryId", battery, "fromDate", "2026-03-01", "toDate", "2026-03-01"), mainRows);
            assertEquals(List.of(HEADERS), parseCsv(exportCsv(token, Map.of("pilotId", Long.MAX_VALUE)).content()));
        }
        mockMvc.perform(get("/api/flight-transfers/export").param("format", "csv"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(authenticated(get("/api/flight-transfers/export").param("format", "csv"), admin)
                        .header("Accept", "text/csv;q=0, */*;q=1"))
                .andExpect(status().isNotAcceptable())
                .andExpect(result -> assertEquals(0, result.getResponse().getContentAsByteArray().length));
        mockMvc.perform(authenticated(get("/api/flight-transfers/export").param("format", "xlsx"), admin)
                        .header("Accept", "text/csv"))
                .andExpect(status().isNotAcceptable())
                .andExpect(result -> assertEquals(0, result.getResponse().getContentAsByteArray().length));
        mockMvc.perform(authenticated(get("/api/flight-transfers/export").param("format", "csv"), admin)
                        .header("Accept", "text/csv;profile=unmatched"))
                .andExpect(status().isNotAcceptable())
                .andExpect(result -> assertEquals(0, result.getResponse().getContentAsByteArray().length));
        mockMvc.perform(authenticated(get("/api/flight-transfers/export").param("format", "invalid"), admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(authenticated(get("/api/flight-transfers/export").param("format", "xlsx")
                        .param("bom", "true"), admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(authenticated(get("/api/flight-transfers/export").param("format", "csv")
                        .param("pilotId", "-1"), admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(authenticated(get("/api/flight-transfers/export").param("format", "csv")
                        .param("fromDate", "invalid"), admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(authenticated(get("/api/flight-transfers/export").param("format", "csv")
                        .param("fromDate", "2026-03-02").param("toDate", "2026-03-01"), admin))
                .andExpect(status().isBadRequest());

        byte[] xlsx = mockMvc.perform(authenticated(get("/api/flight-transfers/export")
                        .param("format", "xlsx").param("pilotId", Long.toString(ownerPilot)), admin)
                        .header("Accept", XLSX_MEDIA))
                .andExpect(status().isOk())
                .andExpect(result -> assertEquals(XLSX_MEDIA, result.getResponse().getContentType()))
                .andExpect(result -> assertEquals("no-store", result.getResponse().getHeader("Cache-Control")))
                .andExpect(result -> assertTrue(result.getResponse().getHeader("Content-Disposition")
                        .contains("flight-history.xlsx")))
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(xlsx.length > 4);
    }

    @Test
    void referencePagesExposeStableNonSecretKeysAndCurrentRoleAwarePilotEligibility() throws Exception {
        String admin = login("export-admin", "StrongExportPassword123!");
        TestUser precedingUser = registerUser("preceding");
        createPilot(precedingUser.token(), "T15 preceding");
        TestUser owner = registerUser("reference-owner");
        long pilotId = createPilot(owner.token(), "Feature-T15 duplicate");
        long modelId = createModel(owner.token(), pilotId, "T15 Reference Model");
        long airfieldId = createAirfield(admin, "T15 Reference Field");
        long batteryId = createBattery(owner.token(), pilotId, "T15 Reference Battery");
        long sharedPilot = createPilot(admin, "Reference Shared Pilot");
        mockMvc.perform(authenticated(post("/api/batteries/{id}/pilots", batteryId), admin)
                        .content(json(Map.of("pilotId", sharedPilot))))
                .andExpect(status().isOk());
        TestUser manager = registerUser("reference-manager");
        long managerPilot = createPilot(manager.token(), "Feature-T15 duplicate");
        mockMvc.perform(authenticated(post("/api/pilots/{id}/managers", pilotId), admin)
                        .content(json(Map.of("userId", manager.userId()))))
                .andExpect(status().isOk());

        Map<String, Object> pilotReference = findReference(admin, "pilot", pilotId, "Feature-T15 duplicate");
        assertTrue(((Number) pilotReference.get("page")).intValue() > 0,
                "The target reference must be discovered on a later page");
        assertTrue((Boolean) pilotReference.get("writeEligible"));
        assertTrue(pilotReference.keySet().containsAll(List.of("key", "name", "context", "writeEligible")));
        assertFalse(pilotReference.containsKey("id"));
        assertFalse(pilotReference.containsKey("username"));
        assertNotNull(pilotReference.get("key"));

        Map<String, Object> duplicateReference = findReference(admin, "pilot", managerPilot,
                "Feature-T15 duplicate");
        assertNotEquals(pilotReference.get("key"), duplicateReference.get("key"),
                "Duplicate display names retain distinct authoring identities");
        assertFalse((Boolean) findReference(admin, "model", modelId, "T15 Reference Model").get("writeEligible"));
        Map<String, Object> batteryReference =
                findReference(admin, "battery", batteryId, "T15 Reference Battery");
        String batteryContext = List.of("Feature-T15 duplicate", "Reference Shared Pilot").stream()
                .sorted().collect(java.util.stream.Collectors.joining(", ")) + " · ACTIVE";
        assertEquals(batteryContext, batteryReference.get("context"));
        for (Map<String, Object> reference : List.of(
                findReference(admin, "airfield", airfieldId, "T15 Reference Field"), batteryReference)) {
            assertTrue(reference.keySet().containsAll(List.of("key", "name", "context", "writeEligible")));
            assertFalse(reference.containsKey("id"));
            assertFalse((Boolean) reference.get("writeEligible"));
        }

        Map<String, Object> ownerReference = findReference(owner.token(), "pilot", pilotId, "Feature-T15 duplicate");
        assertTrue((Boolean) ownerReference.get("writeEligible"));
        mockMvc.perform(authenticated(patch("/api/users/{id}/role", manager.userId()), admin)
                        .content(json(Map.of("role", "VIEWER"))))
                .andExpect(status().isOk());
        TestUser demotedManager = new TestUser(manager.username(),
                login(manager.username(), "PilotPassword123!"), manager.userId());
        Map<String, Object> demotedReference = findReference(demotedManager.token(), "pilot", pilotId,
                "Feature-T15 duplicate");
        assertFalse((Boolean) demotedReference.get("writeEligible"),
                "A demoted manager cannot author as a PILOT");

        mockMvc.perform(authenticated(get("/api/flight-transfers/references")
                        .param("kind", "other"), admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(authenticated(get("/api/flight-transfers/references")
                        .param("kind", "pilot").param("page", "-1"), admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/flight-transfers/references").param("kind", "pilot"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void openApiDocumentsExportFiltersFormatsAndReferencePagination() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode root = objectMapper.readTree(document);
        JsonNode exportOperation = root.at("/paths/~1api~1flight-transfers~1export/get");
        JsonNode exportParameters = exportOperation.get("parameters");
        assertParameter(exportParameters, "format", true);
        assertParameter(exportParameters, "bom", false);
        for (String parameter : List.of("pilotId", "modelId", "airfieldId", "batteryId", "fromDate", "toDate")) {
            assertParameter(exportParameters, parameter, false);
        }
        JsonNode exportResponses = exportOperation.get("responses");
        assertTrue(exportResponses.has("200") && exportResponses.has("400")
                && exportResponses.has("401") && exportResponses.has("406"));
        JsonNode downloadContent = exportResponses.get("200").get("content");
        assertTrue(downloadContent.has("text/csv; charset=UTF-8"));
        assertTrue(downloadContent.has(XLSX_MEDIA));

        JsonNode referenceOperation = root.at("/paths/~1api~1flight-transfers~1references/get");
        JsonNode referenceParameters = referenceOperation.get("parameters");
        assertParameter(referenceParameters, "kind", true);
        assertParameter(referenceParameters, "page", false);
        assertParameter(referenceParameters, "size", false);
        JsonNode referenceResponses = referenceOperation.get("responses");
        assertTrue(referenceResponses.has("200") && referenceResponses.has("400") && referenceResponses.has("401"));
    }

    @Test
    void noMatchXlsxReturnsAValidHeaderOnlyFlightsWorkbook() throws Exception {
        String admin = login("export-admin", "StrongExportPassword123!");

        byte[] workbook = mockMvc.perform(authenticated(get("/api/flight-transfers/export")
                        .param("format", "xlsx").param("pilotId", Long.toString(Long.MAX_VALUE)), admin)
                        .header("Accept", XLSX_MEDIA))
                .andExpect(status().isOk())
                .andExpect(result -> assertEquals(XLSX_MEDIA, result.getResponse().getContentType()))
                .andExpect(result -> assertEquals("no-store", result.getResponse().getHeader("Cache-Control")))
                .andExpect(result -> assertTrue(result.getResponse().getHeader("Content-Disposition")
                        .startsWith("attachment;")))
                .andExpect(result -> assertTrue(result.getResponse().getHeader("Content-Disposition")
                        .contains("flight-history.xlsx")))
                .andReturn().getResponse().getContentAsByteArray();

        Map<String, byte[]> parts = unzip(workbook);
        assertEquals("Flights", parseXml(parts.get("xl/workbook.xml"))
                .getElementsByTagNameNS("*", "sheet").item(0).getAttributes()
                .getNamedItem("name").getNodeValue());
        Document worksheet = parseXml(parts.get("xl/worksheets/sheet1.xml"));
        NodeList rows = worksheet.getElementsByTagNameNS("*", "row");
        assertEquals(1, rows.getLength(), "A no-match workbook contains only the header row");
        assertEquals("1", ((Element) rows.item(0)).getAttribute("r"));
        NodeList cells = worksheet.getElementsByTagNameNS("*", "c");
        assertEquals(HEADERS.size(), cells.getLength());
        for (int column = 0; column < HEADERS.size(); column++) {
            String reference = columnName(column + 1) + "1";
            assertEquals(HEADERS.get(column), cellValue(worksheet, reference), reference);
        }
    }

    @Test
    void csvAndXlsxPreserveOrderedSchemaEventsUnicodeBatteriesAndSpreadsheetSafety() throws Exception {
        String admin = login("export-admin", "StrongExportPassword123!");
        TestUser pilot = registerUser("serialization-pilot");
        long pilotId = createPilot(pilot.token(), "Pilöt 🛩️");
        long airfieldId = createAirfield(admin, "Aéroport «Nord»");
        long modelId = createModel(pilot.token(), pilotId, "Plane “One”");
        long batteryOne = createBattery(pilot.token(), pilotId, "Pack 1");
        long batteryTwo = createBattery(pilot.token(), pilotId, "Pack 2");
        List<String> events = new ArrayList<>(List.of("", "Unicode 🛩️, \"quoted\"\r\nsecond line",
                "=1+1", "+1", "-1", "@SUM(A1)", "\tformula", "\rformula", "'literal apostrophe"));
        createFlight(pilot.token(), pilotId, airfieldId, modelId, List.of(),
                LAST_UTC_INSTANT.minusSeconds(960), null);
        for (int index = 0; index < events.size(); index++) {
            List<Long> batteries = index == 1 ? List.of(batteryOne, batteryTwo) : List.of();
            createFlight(pilot.token(), pilotId, airfieldId, modelId, batteries,
                    LAST_UTC_INSTANT.plusSeconds((index - 1L) * 480), events.get(index),
                    index == 1 ? "SERIES" : null);
        }

        byte[] csv = exportCsv(admin, Map.of("pilotId", pilotId)).content();
        byte[] bomCsv = exportCsv(admin, Map.of("pilotId", pilotId, "bom", true)).content();
        assertFalse(startsWithBom(csv));
        assertTrue(startsWithBom(bomCsv));
        assertEquals(HEADERS, parseCsv(csv).getFirst());
        assertEquals(HEADERS, parseCsv(bomCsv).getFirst());
        List<List<String>> records = parseCsv(csv);
        assertEquals(events.size() + 2, records.size());
        Map<String, Integer> columns = columnIndexes(records.getFirst());
        List<List<String>> nullRows = rowsForEvent(records, columns, "");
        assertEquals(2, nullRows.size());
        assertEquals("true", nullRows.getFirst().get(columns.get("eventIsNull")));
        assertEquals("false", nullRows.getLast().get(columns.get("eventIsNull")));
        assertEquals(events.get(1), rowsForEvent(records, columns, events.get(1)).getFirst()
                .get(columns.get("event")));
        for (String formula : events.subList(2, events.size() - 1)) {
            assertEquals("'" + formula, rowsForEvent(records, columns, formula).getFirst()
                    .get(columns.get("event")), "CSV prefixes are reversibly protected");
        }
        assertEquals("''literal apostrophe",
                rowsForEvent(records, columns, "'literal apostrophe").getFirst().get(columns.get("event")));
        String expectedBatteryKeys = jdbcKey("batteries", batteryOne).compareTo(jdbcKey("batteries", batteryTwo)) < 0
                ? "[\"" + jdbcKey("batteries", batteryOne) + "\",\"" + jdbcKey("batteries", batteryTwo) + "\"]"
                : "[\"" + jdbcKey("batteries", batteryTwo) + "\",\"" + jdbcKey("batteries", batteryOne) + "\"]";
        assertEquals(expectedBatteryKeys, rowsForEvent(records, columns, events.get(1)).getFirst()
                .get(columns.get("batteryKeys")));
        List<String> populated = rowsForEvent(records, columns, events.get(1)).getFirst();
        assertEquals(jdbcTemplate.queryForObject("select transfer_key from flights where event = ?",
                String.class, events.get(1)), populated.get(columns.get("key")));
        assertEquals(jdbcKey("pilots", pilotId), populated.get(columns.get("pilotKey")));
        assertEquals(jdbcKey("airfields", airfieldId), populated.get(columns.get("airfieldKey")));
        assertEquals(jdbcKey("models", modelId), populated.get(columns.get("modelKey")));
        assertEquals(LAST_UTC_INSTANT.toString(), populated.get(columns.get("takeoffAt")));
        assertEquals("480", populated.get(columns.get("durationSeconds")));
        assertEquals("1", populated.get(columns.get("takeoffLandingCount")));
        assertEquals("false", populated.get(columns.get("eventIsNull")));
        String flightKey = jdbcTemplate.queryForObject("select transfer_key from flights where event = ?",
                String.class, events.get(1));
        assertEquals("SERIES", jdbcTemplate.queryForObject(
                "select battery_connection_mode from flights where transfer_key = ?", String.class, flightKey),
                "The non-null mode belongs to the persisted synthetic flight");
        assertEquals("SERIES", populated.get(columns.get("batteryConnectionMode")));
        assertEquals("Pilöt 🛩️", populated.get(columns.get("pilotName")));
        assertEquals("Aéroport «Nord»", populated.get(columns.get("airfieldName")));
        assertEquals("Plane “One”", populated.get(columns.get("modelName")));
        String firstBatteryName = jdbcKey("batteries", batteryOne).compareTo(jdbcKey("batteries", batteryTwo)) < 0
                ? "Pack 1" : "Pack 2";
        String secondBatteryName = firstBatteryName.equals("Pack 1") ? "Pack 2" : "Pack 1";
        assertEquals("[\"" + firstBatteryName + "\",\"" + secondBatteryName + "\"]",
                populated.get(columns.get("batteryNames")));
        List<String> noBatteryRow = rowsForEvent(records, columns, events.get(2)).getFirst();
        assertEquals("[]", noBatteryRow.get(columns.get("batteryKeys")));
        assertEquals("[]", noBatteryRow.get(columns.get("batteryNames")));

        byte[] workbook = mockMvc.perform(authenticated(get("/api/flight-transfers/export")
                        .param("format", "xlsx").param("pilotId", Long.toString(pilotId)), admin)
                        .header("Accept", XLSX_MEDIA))
                .andExpect(status().isOk())
                .andExpect(result -> assertEquals(XLSX_MEDIA, result.getResponse().getContentType()))
                .andReturn().getResponse().getContentAsByteArray();
        Map<String, byte[]> parts = unzip(workbook);
        assertEquals(List.of("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml",
                        "xl/_rels/workbook.xml.rels", "xl/worksheets/sheet1.xml"),
                new ArrayList<>(parts.keySet()));
        assertFalse(parts.keySet().stream().anyMatch(name -> name.endsWith(".vbaProject.bin")));
        assertTrue(new String(parts.get("[Content_Types].xml"), StandardCharsets.UTF_8)
                .contains("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"));
        assertTrue(new String(parts.get("xl/_rels/workbook.xml.rels"), StandardCharsets.UTF_8)
                .contains("worksheets/sheet1.xml"));
        Document worksheet = parseXml(parts.get("xl/worksheets/sheet1.xml"));
        NodeList rows = worksheet.getElementsByTagNameNS("*", "row");
        assertEquals(records.size(), rows.getLength());
        assertEquals("Flights", parseXml(parts.get("xl/workbook.xml"))
                .getElementsByTagNameNS("*", "sheet").item(0).getAttributes().getNamedItem("name").getNodeValue());
        assertCellType(worksheet, "G2", null);
        assertCellType(worksheet, "H2", null);
        assertEquals("1", cellValue(worksheet, "H2"));
        assertCellType(worksheet, "J2", "b");
        assertEquals("1", cellValue(worksheet, "J2"));
        assertEquals("0", cellValue(worksheet, "J3"));
        assertCellType(worksheet, "I5", "inlineStr");
        assertEquals("=1+1", cellValue(worksheet, "I5"));
        assertEquals(0, worksheet.getElementsByTagNameNS("*", "f").getLength(),
                "Formula-like values are represented only as text cells");
        for (int row = 1; row < records.size(); row++) {
            List<String> csvRecord = records.get(row);
            for (int column = 0; column < HEADERS.size(); column++) {
                String cellReference = columnName(column + 1) + (row + 1);
                if (column == 6) {
                    assertCellType(worksheet, cellReference, null);
                } else if (column == columns.get("takeoffLandingCount")) {
                    assertCellType(worksheet, cellReference, null);
                } else if (column == columns.get("eventIsNull")) {
                    assertCellType(worksheet, cellReference, "b");
                } else {
                    assertCellType(worksheet, cellReference, "inlineStr");
                }
                String expectedValue = column == columns.get("event")
                        ? sourceEvent(csvRecord.get(column), events)
                        : column == columns.get("eventIsNull")
                                ? Boolean.parseBoolean(csvRecord.get(column)) ? "1" : "0"
                                : csvRecord.get(column);
                assertEquals(expectedValue, cellValue(worksheet, cellReference),
                        "Independent workbook value at " + cellReference);
            }
        }
        int seriesRow = records.indexOf(populated) + 1;
        String seriesCell = columnName(columns.get("batteryConnectionMode") + 1) + seriesRow;
        assertCellType(worksheet, seriesCell, "inlineStr");
        assertEquals("SERIES", cellValue(worksheet, seriesCell));
        assertEquals("true", rowsForEvent(records, columns, "").getFirst()
                .get(columns.get("eventIsNull")));
    }

    private void assertFilterRows(String token, Map<String, ?> filters, Map<String, String> expected) throws Exception {
        assertExportRows(exportCsv(token, filters).content(), expected);
    }

    private void assertExportRows(byte[] bytes, Map<String, String> expected) {
        List<List<String>> records = parseCsv(bytes);
        assertEquals(HEADERS, records.getFirst());
        Map<String, Integer> columns = columnIndexes(records.getFirst());
        Map<String, String> actual = new LinkedHashMap<>();
        for (List<String> row : records.subList(1, records.size())) {
            String key = row.get(columns.get("key"));
            String event = row.get(columns.get("event"));
            assertNull(actual.putIfAbsent(key, event), "An exported transfer key occurs only once: " + key);
        }
        assertEquals(records.size() - 1, actual.size(), "No duplicate or omitted keyed rows");
        assertEquals(expected, actual, "Each persisted transfer key maps to its expected fixture event");
    }

    @SafeVarargs
    private final Map<String, String> mergeRows(Map<String, String>... sources) {
        Map<String, String> merged = new LinkedHashMap<>();
        for (Map<String, String> source : sources) {
            for (Map.Entry<String, String> entry : source.entrySet()) {
                assertNull(merged.putIfAbsent(entry.getKey(), entry.getValue()),
                        "A persisted flight belongs to one fixture group: " + entry.getKey());
            }
        }
        return merged;
    }

    private void assertParameter(JsonNode parameters, String name, boolean required) {
        JsonNode parameter = null;
        for (JsonNode candidate : parameters) {
            if (name.equals(candidate.path("name").asText())) {
                parameter = candidate;
                break;
            }
        }
        assertNotNull(parameter, name + " is documented");
        assertEquals(required, parameter.path("required").asBoolean(), name + " required state");
    }

    private FlightDownload exportCsv(String token, Map<String, ?> filters) throws Exception {
        MockHttpServletRequestBuilder request = authenticated(get("/api/flight-transfers/export")
                .param("format", "csv"), token);
        filters.forEach((key, value) -> request.param(key, String.valueOf(value)));
        var result = mockMvc.perform(request).andExpect(status().isOk())
                .andExpect(response -> assertEquals("no-store", response.getResponse().getHeader("Cache-Control")))
                .andExpect(response -> assertTrue(response.getResponse().getHeader("Content-Disposition")
                        .contains("attachment;")))
                .andReturn().getResponse();
        assertTrue(result.getHeader("Content-Disposition").contains("flight-history.csv"));
        return new FlightDownload(result.getContentAsByteArray(), result.getContentType());
    }

    private Map<String, Object> findReference(String token, String kind, long id, String expectedName)
            throws Exception {
        String first = mockMvc.perform(authenticated(get("/api/flight-transfers/references")
                        .param("kind", kind).param("page", "0").param("size", "1"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int pages = ((Number) JsonPath.read(first, "$.totalPages")).intValue();
        for (int page = 0; page < pages; page++) {
            String response = mockMvc.perform(authenticated(get("/api/flight-transfers/references")
                            .param("kind", kind).param("page", Integer.toString(page)).param("size", "1"), token))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            List<Map<String, Object>> content = JsonPath.read(response, "$.content");
            for (Map<String, Object> reference : content) {
                String table = switch (kind) {
                    case "pilot" -> "pilots";
                    case "model" -> "models";
                    case "airfield" -> "airfields";
                    case "battery" -> "batteries";
                    default -> throw new IllegalArgumentException(kind);
                };
                if (expectedName.equals(reference.get("name"))
                        && jdbcKey(table, id).equals(reference.get("key"))) {
                    reference.put("page", page);
                    return reference;
                }
            }
        }
        throw new AssertionError("Could not find synthetic " + kind + " reference " + expectedName + " for " + id);
    }

    private FlightDownload exportCsv(String token, Map<String, ?> filters, String accept) throws Exception {
        MockHttpServletRequestBuilder request = authenticated(get("/api/flight-transfers/export")
                .param("format", "csv"), token).header("Accept", accept);
        filters.forEach((key, value) -> request.param(key, String.valueOf(value)));
        var response = mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse();
        return new FlightDownload(response.getContentAsByteArray(), response.getContentType());
    }

    private TestUser registerUser(String prefix) throws Exception {
        String username = "t15-" + prefix + "-" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", username, "username", username, "email",
                                "synthetic-" + username + "@example.org", "password", "PilotPassword123!"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new TestUser(username, JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue());
    }

    private String login(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private long createPilot(String token, String name) throws Exception {
        return create(token, "/api/pilots", Map.of("name", name));
    }

    private long createAirfield(String admin, String name) throws Exception {
        return create(admin, "/api/airfields", Map.of("name", name, "latitude", 0, "longitude", 0));
    }

    private long createModel(String token, long pilotId, String name) throws Exception {
        return create(token, "/api/models", Map.of("pilotId", pilotId, "name", name,
                "buildDate", "2025-01-01", "status", "READY", "type", "PLANE"));
    }

    private long createBattery(String token, long pilotId, String name) throws Exception {
        return create(token, "/api/batteries", Map.of("pilotId", pilotId, "name", name,
                "cellCount", 3, "capacity", 2200, "cRating", 45, "purchaseDate", "2025-01-01"));
    }

    private long create(String token, String path, Map<String, ?> body) throws Exception {
        String response = mockMvc.perform(authenticated(post(path), token).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private void recordFlight(Map<String, String> rows, String token, long pilotId, long airfieldId, long modelId,
            List<Long> batteryIds, Instant takeoffAt, String event) throws Exception {
        String key = createFlight(token, pilotId, airfieldId, modelId, batteryIds, takeoffAt, event);
        assertNull(rows.putIfAbsent(key, event), "Every synthetic flight has a distinct persisted stable key");
    }

    private String createFlight(String token, long pilotId, long airfieldId, long modelId,
            List<Long> batteryIds, Instant takeoffAt, String event) throws Exception {
        return createFlight(token, pilotId, airfieldId, modelId, batteryIds, takeoffAt, event, null);
    }

    private String createFlight(String token, long pilotId, long airfieldId, long modelId,
            List<Long> batteryIds, Instant takeoffAt, String event, String batteryConnectionMode) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("airfieldId", airfieldId);
        body.put("modelId", modelId);
        body.put("batteryIds", batteryIds);
        body.put("takeoffAt", takeoffAt.toString());
        body.put("durationSeconds", 480);
        body.put("event", event);
        if (batteryConnectionMode != null) {
            body.put("batteryConnectionMode", batteryConnectionMode);
        }
        String response = mockMvc.perform(authenticated(post("/api/flights"), token).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(response, "$.id")).longValue();
        return jdbcKey("flights", id);
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private String jdbcKey(String table, long id) {
        return jdbcTemplate.queryForObject("select transfer_key from " + table + " where id = ?",
                String.class, id);
    }

    private boolean startsWithBom(byte[] bytes) {
        return bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF;
    }

    private List<List<String>> parseCsv(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (quoted && character == '"' && index + 1 < text.length() && text.charAt(index + 1) == '"') {
                field.append('"');
                index++;
            } else if (character == '"') {
                quoted = !quoted;
            } else if (!quoted && character == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (!quoted && character == '\r' && index + 1 < text.length() && text.charAt(index + 1) == '\n') {
                row.add(field.toString());
                rows.add(List.copyOf(row));
                row.clear();
                field.setLength(0);
                index++;
            } else {
                field.append(character);
            }
        }
        assertFalse(quoted, "The complete CSV must have balanced quoted fields");
        if (!row.isEmpty() || field.length() > 0) {
            row.add(field.toString());
            rows.add(List.copyOf(row));
        }
        return List.copyOf(rows);
    }

    private Map<String, Integer> columnIndexes(List<String> headers) {
        Map<String, Integer> indexes = new LinkedHashMap<>();
        for (int index = 0; index < headers.size(); index++) {
            indexes.put(headers.get(index), index);
        }
        return indexes;
    }

    private List<List<String>> rowsForEvent(List<List<String>> rows, Map<String, Integer> columns, String event) {
        return rows.subList(1, rows.size()).stream()
                .filter(row -> row.get(columns.get("event")).equals(event)
                        || row.get(columns.get("event")).equals("'" + event))
                .toList();
    }

    private Map<String, byte[]> unzip(byte[] bytes) throws Exception {
        Map<String, byte[]> parts = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                parts.put(entry.getName(), zip.readAllBytes());
                zip.closeEntry();
            }
        }
        return parts;
    }

    private Document parseXml(byte[] bytes) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
    }

    private void assertCellType(Document worksheet, String reference, String expectedType) {
        Element cell = cell(worksheet, reference);
        assertEquals(expectedType, cell.hasAttribute("t") ? cell.getAttribute("t") : null);
    }

    private String cellValue(Document worksheet, String reference) {
        Element cell = cell(worksheet, reference);
        NodeList text = cell.getElementsByTagNameNS("*", "t");
        if (text.getLength() > 0) {
            return text.item(0).getTextContent();
        }
        return cell.getElementsByTagNameNS("*", "v").item(0).getTextContent();
    }

    private String sourceEvent(String csvValue, List<String> sourceEvents) {
        return sourceEvents.stream().filter(event -> csvValue.equals(event) || csvValue.equals("'" + event))
                .findFirst().orElse(csvValue);
    }

    private String columnName(int column) {
        StringBuilder name = new StringBuilder();
        for (int current = column; current > 0; current = (current - 1) / 26) {
            name.insert(0, (char) ('A' + (current - 1) % 26));
        }
        return name.toString();
    }

    private Element cell(Document worksheet, String reference) {
        NodeList cells = worksheet.getElementsByTagNameNS("*", "c");
        for (int index = 0; index < cells.getLength(); index++) {
            Element cell = (Element) cells.item(index);
            if (reference.equals(cell.getAttribute("r"))) {
                return cell;
            }
        }
        throw new AssertionError("Missing worksheet cell " + reference);
    }

    private record TestUser(String username, String token, long userId) {
    }

    private record FlightDownload(byte[] content, String contentType) {
    }
}
