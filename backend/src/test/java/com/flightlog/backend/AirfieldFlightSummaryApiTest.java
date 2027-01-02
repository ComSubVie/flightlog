package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-airfield-flight-summary;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class AirfieldFlightSummaryApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "StrongTestPassword123!";
    private static final int PAGE_SIZE = 4;
    private static final String FLIGHT_COUNT_DESCRIPTION =
            "Total number of recorded flights at this airfield; 0 when none exist.";
    private static final String LAST_FLIGHT_DATE_DESCRIPTION = "Date of the latest recorded flight at this "
            + "airfield in the caller's preferred timezone, or null when the airfield has no recorded flights.";
    private static final String AIRFIELD_SORT_ERROR = "Airfield sort must be name, latitude, longitude, "
            + "elevationMeters, visibility, madbId, flightCount, or lastFlightDate";
    private static final String AIRFIELD_SORT_DESCRIPTION = "Optional airfield sort key. Missing, empty, or "
            + "whitespace-only applies the existing default order; surrounding whitespace is trimmed; the value is "
            + "case-sensitive and must be name, latitude, longitude, elevationMeters, visibility, madbId, "
            + "flightCount, or lastFlightDate, and any other value returns 400.";
    private static final String ORDER_ERROR = "Sort order must be asc or desc";
    private static final String ORDER_WITHOUT_SORT_ERROR = "Sort order requires a sort key";
    private static final List<String> AIRFIELD_SORT_VALUES = List.of("name", "latitude", "longitude",
            "elevationMeters", "visibility", "madbId", "flightCount", "lastFlightDate");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void everyAirfieldResponseReportsExactFlightCountsAndLastFlightDatesForEveryRole() throws Exception {
        String admin = loginAdmin();
        Account managerAccount = createAccount("af-summary-pilot");
        Account viewerAccount = createAccount("af-summary-viewer");
        role(admin, managerAccount.userId(), "PILOT");
        role(admin, viewerAccount.userId(), "VIEWER");
        String pilotToken = login(managerAccount.username());
        String viewerToken = login(viewerAccount.username());

        long pilotA = createPilot(admin, "Airfield summary pilot A");
        long pilotB = createPilot(admin, "Airfield summary pilot B");
        addManager(admin, pilotA, managerAccount.userId());
        long modelA = createModel(admin, pilotA, "Airfield summary model A");
        long modelB = createModel(admin, pilotB, "Airfield summary model B");
        long batteryOne = createBattery(admin, pilotA, "Airfield summary battery one");
        long batteryTwo = createBattery(admin, pilotA, "Airfield summary battery two");
        long batteryThree = createBattery(admin, pilotB, "Airfield summary battery three");

        long publicField = createAirfield(admin, "Summary public field", null, "PUBLIC");
        long privateField = createAirfield(admin, "Summary private field", pilotB, "PRIVATE");
        long emptyField = createAirfield(admin, "Summary empty field", null, "PUBLIC");
        JsonNode created = createAirfieldResponse(admin, "Summary created field", null, "PUBLIC");
        assertMetrics(created, 0, null, "POST /api/airfields response");

        createFlight(admin, pilotA, publicField, modelA, "2026-01-01T10:00:00Z", List.of(), 1);
        createFlight(admin, pilotA, publicField, modelA, "2026-02-02T10:00:00Z",
                List.of(batteryOne, batteryTwo), 4);
        createFlight(admin, pilotB, publicField, modelB, "2026-03-03T10:00:00Z", List.of(batteryThree), 2);
        createFlight(admin, pilotB, privateField, modelB, "2026-04-04T10:00:00Z", List.of(), 1);

        for (String token : List.of(admin, pilotToken, viewerToken)) {
            JsonNode list = tree(mockMvc.perform(json(get("/api/airfields").param("size", "100"), token))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            assertMetrics(findRow(list, publicField), 3, "2026-03-03", "public list");
            assertMetrics(findRow(list, emptyField), 0, null, "empty list");
            assertMetrics(detail(publicField, token), 3, "2026-03-03", "public detail");
            assertMetrics(detail(emptyField, token), 0, null, "empty detail");
        }
        assertMetrics(findRow(tree(mockMvc.perform(json(get("/api/airfields").param("size", "100"), admin))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()), privateField),
                1, "2026-04-04", "admin private list");
        assertMetrics(detail(privateField, admin), 1, "2026-04-04", "admin private detail");
        mockMvc.perform(json(get("/api/airfields/{id}", privateField), viewerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/airfields/{id}", privateField), pilotToken))
                .andExpect(status().isNotFound());

        JsonNode viewerList = tree(mockMvc.perform(json(get("/api/airfields").param("size", "100"), viewerToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        Set<Long> viewerIds = ids(viewerList);
        assertTrue(viewerIds.contains(publicField), "VIEWER sees the public airfield");
        assertTrue(viewerIds.contains(emptyField), "VIEWER sees the empty public airfield");
        assertFalse(viewerIds.contains(privateField), "VIEWER does not see the private airfield");

        Map<String, Object> update = new LinkedHashMap<>();
        update.put("name", "Summary public field renamed");
        update.put("latitude", 12);
        update.put("longitude", 34);
        JsonNode updated = tree(mockMvc.perform(json(put("/api/airfields/{id}", publicField), admin)
                        .content(MAPPER.writeValueAsString(update)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertMetrics(updated, 3, "2026-03-03", "PUT /api/airfields response");
        assertMetrics(detail(publicField, admin), 3, "2026-03-03", "public detail after update");
    }

    @Test
    void airfieldsReportTheLatestFlightDateInTheCallersPreferredTimezone() throws Exception {
        String admin = loginAdmin();
        Account utcAccount = createAccount("af-zone-utc");
        Account viennaAccount = createAccount("af-zone-vienna");
        Account newYorkAccount = createAccount("af-zone-new-york");
        role(admin, utcAccount.userId(), "ADMIN");
        role(admin, viennaAccount.userId(), "ADMIN");
        role(admin, newYorkAccount.userId(), "ADMIN");
        String utcToken = login(utcAccount.username());
        String viennaToken = login(viennaAccount.username());
        String newYorkToken = login(newYorkAccount.username());
        setTimezone(utcToken, "UTC", "SYSTEM");
        setTimezone(viennaToken, "Europe/Vienna", "DARK");
        setTimezone(newYorkToken, "America/New_York", "LIGHT");

        long pilot = createPilot(admin, "Airfield zone pilot");
        long model = createModel(admin, pilot, "Airfield zone model");
        long lateField = createAirfield(admin, "Zone late field", null, "PUBLIC");
        long earlyField = createAirfield(admin, "Zone early field", null, "PUBLIC");
        createFlight(admin, pilot, lateField, model, "2026-05-01T23:30:00Z", List.of(), 1);
        createFlight(admin, pilot, earlyField, model, "2026-05-01T01:00:00Z", List.of(), 1);

        Map<String, String> tokens = Map.of("UTC", utcToken, "Europe/Vienna", viennaToken,
                "America/New_York", newYorkToken);
        Map<String, JsonNode> lateRows = new LinkedHashMap<>();
        Map<String, JsonNode> earlyRows = new LinkedHashMap<>();
        for (Map.Entry<String, String> caller : tokens.entrySet()) {
            JsonNode list = tree(mockMvc.perform(json(get("/api/airfields").param("size", "100"),
                            caller.getValue()))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            lateRows.put(caller.getKey(), findRow(list, lateField));
            earlyRows.put(caller.getKey(), findRow(list, earlyField));
        }
        assertMetrics(lateRows.get("UTC"), 1, "2026-05-01", "UTC late field");
        assertMetrics(lateRows.get("Europe/Vienna"), 1, "2026-05-02", "Europe/Vienna late field");
        assertMetrics(lateRows.get("America/New_York"), 1, "2026-05-01", "America/New_York late field");
        assertMetrics(earlyRows.get("UTC"), 1, "2026-05-01", "UTC early field");
        assertMetrics(earlyRows.get("Europe/Vienna"), 1, "2026-05-01", "Europe/Vienna early field");
        assertMetrics(earlyRows.get("America/New_York"), 1, "2026-04-30", "America/New_York early field");
        assertNotEquals(lateRows.get("UTC").path("lastFlightDate").asText(),
                lateRows.get("Europe/Vienna").path("lastFlightDate").asText(),
                "the preferred timezone changes the late last flight date");
        assertNotEquals(earlyRows.get("UTC").path("lastFlightDate").asText(),
                earlyRows.get("America/New_York").path("lastFlightDate").asText(),
                "the preferred timezone changes the early last flight date");
        for (String zone : tokens.keySet()) {
            assertEquals(1, lateRows.get(zone).path("flightCount").longValue(),
                    zone + " keeps the same flight count on the late field");
            assertEquals(1, earlyRows.get(zone).path("flightCount").longValue(),
                    zone + " keeps the same flight count on the early field");
        }
    }

    @Test
    void flightCountAndLastFlightDateSortingCoversEveryPageAndRejectsInvalidInput() throws Exception {
        String admin = loginAdmin();
        Account pilotAccount = createAccount("af-sort-pilot");
        Account viewerAccount = createAccount("af-sort-viewer");
        role(admin, pilotAccount.userId(), "PILOT");
        role(admin, viewerAccount.userId(), "VIEWER");
        String pilotToken = login(pilotAccount.username());
        String viewerToken = login(viewerAccount.username());
        String prefix = "T64 Sort Field";
        long managedPilot = createPilot(admin, "Airfield sort managed pilot");
        addManager(admin, managedPilot, pilotAccount.userId());
        long flightPilot = createPilot(admin, "Airfield sort flight pilot");
        long model = createModel(admin, flightPilot, "Airfield sort model");

        List<FieldRow> rows = new ArrayList<>();
        for (int index = 1; index <= 21; index++) {
            boolean privateField = index >= 20;
            JsonNode created = createAirfieldResponse(admin, prefix + " " + String.format("%02d", index),
                    privateField ? managedPilot : null, privateField ? "PRIVATE" : "PUBLIC");
            rows.add(new FieldRow(created.path("id").longValue(), !privateField));
        }
        recordFlight(admin, flightPilot, model, rows.get(0), "2026-04-01T10:00:00Z");
        recordFlight(admin, flightPilot, model, rows.get(0), "2026-04-05T10:00:00Z");
        recordFlight(admin, flightPilot, model, rows.get(1), "2026-04-03T08:00:00Z");
        recordFlight(admin, flightPilot, model, rows.get(2), "2026-04-03T12:00:00Z");
        recordFlight(admin, flightPilot, model, rows.get(3), "2026-04-02T10:00:00Z");

        PageResult baseline = fetchPages(admin, "/api/airfields", Map.of("search", prefix), "airfield baseline");
        assertEquals(21, baseline.totalElements(), "the search fixture has 21 airfields");
        assertEquals(6, baseline.totalPages(), "the search fixture spans six pages");
        assertEquals(baseline.ids(), fetchPages(admin, "/api/airfields",
                        Map.of("search", prefix, "sort", ""), "empty sort").ids(),
                "an empty sort keeps the recorded default order");
        assertEquals(baseline.ids(), fetchPages(admin, "/api/airfields",
                        Map.of("search", prefix, "sort", "   ", "order", "  "), "blank sort").ids(),
                "a whitespace-only sort keeps the recorded default order");

        for (String key : List.of("flightCount", "lastFlightDate")) {
            List<Long> ascending = expectedOrder(rows, key, "asc");
            List<Long> descending = expectedOrder(rows, key, "desc");
            PageResult asc = fetchPages(admin, "/api/airfields",
                    Map.of("search", prefix, "sort", key, "order", "asc"), "airfield " + key + " asc");
            assertEquals(ascending, asc.ids(), "airfield " + key + " ascending order");
            assertEquals(ascending.subList(PAGE_SIZE, 2 * PAGE_SIZE), asc.pages().get(1),
                    "a later page continues the global ascending order for " + key);
            PageResult desc = fetchPages(admin, "/api/airfields",
                    Map.of("search", prefix, "sort", key, "order", "desc"), "airfield " + key + " desc");
            assertEquals(descending, desc.ids(), "airfield " + key + " descending order");
            assertEquals(descending.subList(PAGE_SIZE, 2 * PAGE_SIZE), desc.pages().get(1),
                    "a later page continues the global descending order for " + key);
            assertEquals(baseline.totalElements(), asc.totalElements(), key + " ascending totalElements");
            assertEquals(baseline.totalPages(), asc.totalPages(), key + " ascending totalPages");
            assertEquals(baseline.totalElements(), desc.totalElements(), key + " descending totalElements");
            assertEquals(baseline.totalPages(), desc.totalPages(), key + " descending totalPages");
            PageResult defaulted = fetchPages(admin, "/api/airfields",
                    Map.of("search", prefix, "sort", key), "airfield " + key + " default order");
            assertEquals(descending, defaulted.ids(), key + " without order sorts descending");
            PageResult trimmed = fetchPages(admin, "/api/airfields",
                    Map.of("search", prefix, "sort", "  " + key + "  ", "order", " asc "),
                    "airfield " + key + " trimmed");
            assertEquals(ascending, trimmed.ids(), key + " trims surrounding whitespace");
        }

        List<Long> dateAscending = expectedOrder(rows, "lastFlightDate", "asc");
        List<Long> dateDescending = expectedOrder(rows, "lastFlightDate", "desc");
        List<Long> nullDateIds = rows.stream().filter(row -> row.lastFlightDate() == null)
                .map(FieldRow::id).sorted().toList();
        assertEquals(17, nullDateIds.size(), "seventeen airfields have no recorded flights");
        assertEquals(nullDateIds, dateAscending.subList(dateAscending.size() - nullDateIds.size(),
                        dateAscending.size()),
                "null last flight dates sort after every non-null date ascending");
        assertEquals(nullDateIds, dateDescending.subList(dateDescending.size() - nullDateIds.size(),
                        dateDescending.size()),
                "null last flight dates sort after every non-null date descending and break ties by record ID");
        assertEquals(rows.get(0).id(), dateDescending.get(0),
                "descending puts the latest last flight date first");
        assertEquals(rows.get(3).id(), dateAscending.get(0),
                "ascending puts the earliest last flight date first");
        List<Long> zeroCountIds = rows.stream().filter(row -> row.flightCount() == 0)
                .map(FieldRow::id).sorted().toList();
        List<Long> countAscending = expectedOrder(rows, "flightCount", "asc");
        List<Long> countDescending = expectedOrder(rows, "flightCount", "desc");
        assertEquals(zeroCountIds, countAscending.subList(0, zeroCountIds.size()),
                "equal zero counts break ties by record ID ascending");
        assertEquals(zeroCountIds, countDescending.subList(countDescending.size() - zeroCountIds.size(),
                        countDescending.size()),
                "equal zero counts break ties by record ID ascending while descending too");
        assertEquals(rows.get(0).id(), countDescending.get(0),
                "descending puts the highest flight count first");

        PageResult unsortedAll = fetchPages(admin, "/api/airfields", Map.of(), "all airfields");
        PageResult sortedAll = fetchPages(admin, "/api/airfields",
                Map.of("sort", "flightCount", "order", "desc"), "all airfields sorted");
        assertEquals(unsortedAll.totalElements(), sortedAll.totalElements(),
                "sorting keeps totalElements for every airfield");
        assertEquals(unsortedAll.totalPages(), sortedAll.totalPages(),
                "sorting keeps totalPages for every airfield");
        assertEquals(Set.copyOf(unsortedAll.ids()), Set.copyOf(sortedAll.ids()),
                "sorting keeps every visible airfield");

        List<FieldRow> publicRows = rows.stream().filter(FieldRow::isPublic).toList();
        Map<String, String> roleParams = Map.of("search", prefix, "sort", "flightCount", "order", "asc");
        assertEquals(expectedOrder(rows, "flightCount", "asc"),
                fetchPages(admin, "/api/airfields", roleParams, "admin role sort").ids(),
                "ADMIN keeps the sorted airfield order");
        PageResult viewerSorted = fetchPages(viewerToken, "/api/airfields", roleParams, "viewer role sort");
        assertEquals(expectedOrder(publicRows, "flightCount", "asc"), viewerSorted.ids(),
                "VIEWER keeps only the public airfields in the sorted order");
        assertEquals(19, viewerSorted.totalElements(), "VIEWER sees the public airfields");
        assertEquals(expectedOrder(rows, "flightCount", "asc"),
                fetchPages(pilotToken, "/api/airfields", roleParams, "pilot role sort").ids(),
                "a PILOT sees public and owner-visible airfields in the sorted order");
        Map<String, String> pilotSelection = Map.of("search", prefix, "pilotId",
                String.valueOf(managedPilot), "sort", "lastFlightDate", "order", "desc");
        assertEquals(expectedOrder(rows, "lastFlightDate", "desc"),
                fetchPages(pilotToken, "/api/airfields", pilotSelection, "pilot pilotId sort").ids(),
                "a managed pilotId combines with sorting");
        assertEquals(expectedOrder(publicRows, "lastFlightDate", "desc"),
                fetchPages(viewerToken, "/api/airfields", pilotSelection, "viewer pilotId sort").ids(),
                "a VIEWER pilotId grants no extra airfields");

        String before = listBody(admin);
        for (String invalidSort : List.of("FlightCount", "flightcount", "LastFlightDate", "lastflightdate",
                "bogus")) {
            assertSortError(admin, Map.of("search", prefix, "sort", invalidSort), 400, AIRFIELD_SORT_ERROR,
                    "sort");
        }
        assertSortError(admin, Map.of("search", prefix, "order", "asc"), 400, ORDER_WITHOUT_SORT_ERROR,
                "order");
        assertSortError(admin, Map.of("search", prefix, "sort", "   ", "order", "asc"), 400,
                ORDER_WITHOUT_SORT_ERROR, "order");
        for (String invalidOrder : List.of("ASC", "Desc", "up")) {
            assertSortError(admin, Map.of("search", prefix, "sort", "flightCount", "order", invalidOrder),
                    400, ORDER_ERROR, "order");
            assertSortError(admin, Map.of("search", prefix, "sort", "lastFlightDate", "order", invalidOrder),
                    400, ORDER_ERROR, "order");
        }
        assertEquals(before, listBody(admin), "invalid sort requests leave stored data unchanged");
    }

    @Test
    void openApiAirfieldFlightSummaryContractAndReservedPropertyInventories() throws Exception {
        JsonNode document = tree(mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode schemas = document.path("components").path("schemas");
        JsonNode airfield = schemas.path("AirfieldResponse");
        Set<String> expectedProperties = Set.of("id", "name", "latitude", "longitude", "elevationMeters", "types",
                "websiteUrl", "madbId", "ownerPilotId", "visibility", "canEdit", "aeroclub", "flightCount",
                "lastFlightDate");
        assertEquals(expectedProperties, fieldNames(airfield.path("properties")), "AirfieldResponse properties");
        assertEquals(expectedProperties, textSet(airfield.path("required"), "AirfieldResponse required"),
                "AirfieldResponse required");
        assertEquals(Set.of("elevationMeters", "websiteUrl", "madbId", "ownerPilotId", "lastFlightDate", "aeroclub"),
                nullableProperties(airfield.path("properties")), "AirfieldResponse nullable properties");
        assertIntegerMetric(airfield.path("properties").path("flightCount"), "AirfieldResponse.flightCount",
                FLIGHT_COUNT_DESCRIPTION);
        assertDateMetric(airfield.path("properties").path("lastFlightDate"), "AirfieldResponse.lastFlightDate",
                LAST_FLIGHT_DATE_DESCRIPTION);

        JsonNode sortParameter = parameter(document.path("paths").path("/api/airfields").path("get")
                .path("parameters"), "sort");
        assertEquals("query", sortParameter.path("in").asText(), "airfield sort location");
        assertTrue(sortParameter.path("required").isBoolean() && !sortParameter.path("required").asBoolean(),
                "airfield sort required false");
        assertEquals("string", sortParameter.path("schema").path("type").asText(), "airfield sort type");
        assertFalse(sortParameter.path("schema").has("format"), "airfield sort schema has no format");
        assertEquals(AIRFIELD_SORT_VALUES, textList(sortParameter.path("schema").path("enum")),
                "airfield sort enum order");
        assertEquals(AIRFIELD_SORT_DESCRIPTION, sortParameter.path("description").asText(),
                "airfield sort description");
        assertEquals(AIRFIELD_SORT_DESCRIPTION, sortParameter.path("schema").path("description").asText(),
                "airfield sort schema description");

        for (String schemaName : List.of("AirfieldRequest", "AirfieldShareRequest", "AirfieldShareResponse",
                "AirfieldRecord", "AeroclubSourceResponse", "AeroclubRecord", "AeroclubBaselineResponse",
                "BackupDocument", "BatteryTransferDocument", "PageResponseAirfieldResponse",
                "PageResponseAirfieldShareResponse")) {
            JsonNode properties = schemas.path(schemaName).path("properties");
            assertTrue(properties.isObject(), schemaName + " must expose properties");
            assertFalse(properties.has("flightCount"), schemaName + " must not expose flightCount");
            assertFalse(properties.has("lastFlightDate"), schemaName + " must not expose lastFlightDate");
        }
        Set<String> schemasWithLastFlightDate = new LinkedHashSet<>();
        schemas.fields().forEachRemaining(entry -> {
            if (entry.getValue().path("properties").has("lastFlightDate")) {
                schemasWithLastFlightDate.add(entry.getKey());
            }
        });
        assertEquals(Set.of("AirfieldResponse", "PilotResponse", "PilotStatisticsSummaryResponse",
                "ModelStatisticsSummaryResponse"), Set.copyOf(schemasWithLastFlightDate),
                "only the documented schemas expose lastFlightDate");
    }

    private void recordFlight(String token, long pilotId, long modelId, FieldRow row, String takeoffAt)
            throws Exception {
        createFlight(token, pilotId, row.id(), modelId, takeoffAt, List.of(), 1);
        row.takeoffs.add(takeoffAt);
    }

    private List<Long> expectedOrder(List<FieldRow> rows, String key, String order) {
        boolean ascending = "asc".equals(order);
        boolean byDate = "lastFlightDate".equals(key);
        List<FieldRow> sorted = new ArrayList<>(rows);
        sorted.sort((left, right) -> {
            int result = byDate
                    ? compareDates(left.lastFlightDate(), right.lastFlightDate(), ascending)
                    : compareCounts(left.flightCount(), right.flightCount(), ascending);
            return result == 0 ? Long.compare(left.id(), right.id()) : result;
        });
        return sorted.stream().map(FieldRow::id).toList();
    }

    private static int compareCounts(long left, long right, boolean ascending) {
        if (left == right) {
            return 0;
        }
        return ascending ? Long.compare(left, right) : Long.compare(right, left);
    }

    private static int compareDates(String left, String right, boolean ascending) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        return ascending ? left.compareTo(right) : right.compareTo(left);
    }

    private void assertMetrics(JsonNode row, long expectedCount, String expectedDate, String label) {
        assertTrue(row.isObject(), label + " response must be an object");
        JsonNode flightCount = row.get("flightCount");
        assertNotNull(flightCount, label + " flightCount must be present");
        assertTrue(flightCount.isIntegralNumber(), label + " flightCount must be an integral number");
        assertEquals(expectedCount, flightCount.longValue(), label + " flightCount in " + row);
        JsonNode lastFlightDate = row.get("lastFlightDate");
        assertNotNull(lastFlightDate, label + " lastFlightDate must be present");
        if (expectedDate == null) {
            assertTrue(lastFlightDate.isNull(), label + " lastFlightDate must be null but was " + lastFlightDate);
        } else {
            assertTrue(lastFlightDate.isTextual(), label + " lastFlightDate must be a string");
            assertEquals(expectedDate, lastFlightDate.textValue(), label + " lastFlightDate");
        }
    }

    private void assertIntegerMetric(JsonNode property, String label, String description) {
        assertTrue(property.isObject(), label + " must be an object schema");
        assertTrue(property.path("type").isTextual(), label + " type must be a single string");
        assertEquals("integer", property.path("type").asText(), label + " type");
        assertEquals("int64", property.path("format").asText(), label + " format");
        assertTrue(property.path("minimum").isNumber(), label + " minimum must be a number");
        assertEquals(0, property.path("minimum").decimalValue().compareTo(BigDecimal.ZERO), label + " minimum");
        assertFalse(property.has("maximum"), label + " must not set maximum");
        assertFalse(property.has("nullable"), label + " must not set nullable");
        assertFalse(property.has("anyOf"), label + " must not use anyOf");
        assertFalse(property.has("oneOf"), label + " must not use oneOf");
        assertEquals(description, property.path("description").asText(), label + " description");
    }

    private void assertDateMetric(JsonNode property, String label, String description) {
        assertTrue(property.isObject(), label + " must be an object schema");
        assertEquals(List.of("string", "null"), textList(property.path("type")), label + " type");
        assertEquals("date", property.path("format").asText(), label + " format");
        assertFalse(property.has("nullable"), label + " must not set nullable");
        assertFalse(property.has("anyOf"), label + " must not use anyOf");
        assertFalse(property.has("oneOf"), label + " must not use oneOf");
        assertEquals(description, property.path("description").asText(), label + " description");
    }

    private Set<String> nullableProperties(JsonNode properties) {
        assertTrue(properties.isObject(), "properties must be an object");
        Set<String> nullable = new HashSet<>();
        properties.fields().forEachRemaining(entry -> {
            JsonNode property = entry.getValue();
            boolean nullableType = property.path("type").isArray()
                    && textSet(property.path("type"), entry.getKey() + " type").contains("null");
            boolean nullableBranch = (property.path("anyOf").isArray()
                    && property.path("anyOf").findValuesAsText("type").contains("null"))
                    || (property.path("oneOf").isArray()
                    && property.path("oneOf").findValuesAsText("type").contains("null"));
            if (nullableType || nullableBranch || property.path("nullable").asBoolean(false)) {
                nullable.add(entry.getKey());
            }
        });
        return nullable;
    }

    private Set<Long> ids(JsonNode page) {
        Set<Long> ids = new LinkedHashSet<>();
        for (JsonNode row : page.path("content")) {
            assertTrue(ids.add(row.path("id").longValue()), "duplicate airfield row " + row);
        }
        return ids;
    }

    private JsonNode findRow(JsonNode page, long id) {
        JsonNode content = page.path("content");
        assertTrue(content.isArray(), "content must be an array");
        JsonNode found = null;
        for (JsonNode row : content) {
            if (row.path("id").isIntegralNumber() && row.path("id").longValue() == id) {
                assertTrue(found == null, "duplicate row for airfield " + id);
                found = row;
            }
        }
        assertNotNull(found, "airfield row " + id + " must exist");
        return found;
    }

    private JsonNode detail(long id, String token) throws Exception {
        return tree(mockMvc.perform(json(get("/api/airfields/{id}", id), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private void assertSortError(String token, Map<String, String> params, int expectedStatus, String message,
            String field) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/airfields");
        params.forEach(request::param);
        request.header("Authorization", "Bearer " + token);
        var response = mockMvc.perform(request).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        assertEquals(expectedStatus, response.getStatus(), params + " response " + response.getContentAsString());
        JsonNode body = tree(response.getContentAsString());
        assertEquals(message, body.path("message").asText(), params + " error message");
        assertTrue(body.path("fieldErrors").has(field), params + " field error " + field);
        assertEquals(message, body.path("fieldErrors").path(field).asText(), params + " field error message");
    }

    private String listBody(String token) throws Exception {
        return mockMvc.perform(get("/api/airfields").param("size", "100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private PageResult fetchPages(String token, String path, Map<String, String> params, String label)
            throws Exception {
        List<Long> ids = new ArrayList<>();
        List<List<Long>> pages = new ArrayList<>();
        long totalElements = -1;
        int totalPages = -1;
        int page = 0;
        do {
            MockHttpServletRequestBuilder request = get(path);
            request.param("page", String.valueOf(page)).param("size", String.valueOf(PAGE_SIZE));
            params.forEach(request::param);
            request.header("Authorization", "Bearer " + token);
            var response = mockMvc.perform(request).andReturn().getResponse();
            response.setCharacterEncoding("UTF-8");
            assertEquals(200, response.getStatus(), label + " " + params + " response "
                    + response.getContentAsString());
            JsonNode body = tree(response.getContentAsString());
            long pageTotal = body.path("totalElements").longValue();
            int pageCount = body.path("totalPages").intValue();
            if (totalElements == -1) {
                totalElements = pageTotal;
                totalPages = pageCount;
            } else {
                assertEquals(totalElements, pageTotal, label + " page " + page + " totalElements");
                assertEquals(totalPages, pageCount, label + " page " + page + " totalPages");
            }
            assertEquals(page, body.path("page").intValue(), label + " page number");
            assertEquals(PAGE_SIZE, body.path("size").intValue(), label + " page size");
            List<Long> pageIds = new ArrayList<>();
            for (JsonNode row : body.path("content")) {
                pageIds.add(row.path("id").longValue());
                assertTrue(row.path("flightCount").isIntegralNumber(), label + " row flightCount");
                assertTrue(row.has("lastFlightDate"), label + " row lastFlightDate");
            }
            assertTrue(pageIds.size() <= PAGE_SIZE, label + " page content size");
            pages.add(pageIds);
            ids.addAll(pageIds);
            page++;
        } while (page < totalPages);
        assertEquals(new LinkedHashSet<>(ids).size(), ids.size(), label + " duplicate rows across pages");
        return new PageResult(ids, pages, totalElements, totalPages);
    }

    private List<String> textList(JsonNode node) {
        assertTrue(node.isArray(), "expected a JSON array");
        List<String> values = new ArrayList<>();
        node.forEach(value -> {
            assertTrue(value.isTextual(), "array entries must be strings");
            values.add(value.textValue());
        });
        return values;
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

    private Set<String> fieldNames(JsonNode node) {
        assertTrue(node.isObject(), "expected a JSON object");
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private JsonNode parameter(JsonNode parameters, String name) {
        assertTrue(parameters.isArray(), "parameters must be an array");
        for (JsonNode parameter : parameters) {
            if (name.equals(parameter.path("name").asText())) {
                return parameter;
            }
        }
        throw new AssertionError("Missing query parameter " + name);
    }

    private JsonNode tree(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception exception) {
            throw new AssertionError("Response could not be parsed as JSON", exception);
        }
    }

    private JsonNode createAirfieldResponse(String token, String name, Long ownerPilotId, String visibility)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("latitude", 47.5);
        body.put("longitude", 13.5);
        if (ownerPilotId != null) {
            body.put("ownerPilotId", ownerPilotId);
        }
        body.put("visibility", visibility);
        return tree(mockMvc.perform(json(post("/api/airfields"), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private long createAirfield(String token, String name, Long ownerPilotId, String visibility)
            throws Exception {
        return createAirfieldResponse(token, name, ownerPilotId, visibility).path("id").longValue();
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
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("name", name);
        body.put("status", "READY");
        body.put("type", "PLANE");
        String response = mockMvc.perform(json(post("/api/models"), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private long createBattery(String token, long pilotId, String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("name", name);
        body.put("cellCount", 3);
        body.put("capacity", new BigDecimal("2200.00"));
        body.put("cRating", 20);
        String response = mockMvc.perform(json(post("/api/batteries"), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private long createFlight(String token, long pilotId, long airfieldId, long modelId, String takeoffAt,
            List<Long> batteryIds, int takeoffLandingCount) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("airfieldId", airfieldId);
        body.put("modelId", modelId);
        body.put("batteryIds", batteryIds);
        body.put("takeoffAt", takeoffAt);
        body.put("durationSeconds", 60);
        body.put("takeoffLandingCount", takeoffLandingCount);
        body.put("event", "Synthetic airfield summary flight");
        String response = mockMvc.perform(json(post("/api/flights"), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private Account createAccount(String prefix) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("name", username, "username", username,
                                "email", "synthetic-" + username + "@example.org", "password", PASSWORD))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Account(username, tree(response).path("userId").longValue());
    }

    private String login(String username) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return tree(response).path("token").asText();
    }

    private String loginAdmin() throws Exception {
        return login("test-admin");
    }

    private void role(String adminToken, long userId, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), adminToken)
                        .content(MAPPER.writeValueAsString(Map.of("role", role))))
                .andExpect(status().isOk());
    }

    private void setTimezone(String token, String timezone, String theme) throws Exception {
        JsonNode response = tree(mockMvc.perform(json(put("/api/me/preferences"), token)
                        .content(MAPPER.writeValueAsString(Map.of("theme", theme, "timezone", timezone))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(timezone, response.path("timezone").asText(), "stored timezone preference");
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token);
    }

    private static final class FieldRow {
        private final long id;
        private final boolean isPublic;
        private final List<String> takeoffs = new ArrayList<>();

        private FieldRow(long id, boolean isPublic) {
            this.id = id;
            this.isPublic = isPublic;
        }

        private long id() {
            return id;
        }

        private boolean isPublic() {
            return isPublic;
        }

        private long flightCount() {
            return takeoffs.size();
        }

        private String lastFlightDate() {
            return takeoffs.stream().max(String::compareTo).map(value -> value.substring(0, 10)).orElse(null);
        }
    }

    private record PageResult(List<Long> ids, List<List<Long>> pages, long totalElements, int totalPages) {
    }

    private record Account(String username, long userId) {
    }
}
