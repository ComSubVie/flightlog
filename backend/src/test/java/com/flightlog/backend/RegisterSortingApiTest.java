package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-register-sorting;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RegisterSortingApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PASSWORD = "StrongTestPassword123!";
    private static final int PAGE_SIZE = 5;
    private static final String FLIGHT_SORT_ERROR = "Flight sort must be pilotName, modelName, takeoffAt, "
            + "durationSeconds, or takeoffLandingCount";
    private static final String BATTERY_SORT_ERROR = "Battery sort must be name, cellCount, capacity, cycles, "
            + "healthScore, or status";
    private static final String AIRFIELD_SORT_ERROR = "Airfield sort must be name, latitude, longitude, "
            + "elevationMeters, visibility, madbId, flightCount, or lastFlightDate";
    private static final String ORDER_ERROR = "Sort order must be asc or desc";
    private static final String ORDER_WITHOUT_SORT_ERROR = "Sort order requires a sort key";
    private static final String FLIGHT_SORT_DESCRIPTION = "Optional flight sort key. Missing, empty, or "
            + "whitespace-only applies the default order; surrounding whitespace is trimmed; the value is "
            + "case-sensitive and must be pilotName, modelName, takeoffAt, durationSeconds, or "
            + "takeoffLandingCount, and any other value returns 400.";
    private static final String BATTERY_SORT_DESCRIPTION = "Optional battery sort key. Missing, empty, or "
            + "whitespace-only applies the existing default order; surrounding whitespace is trimmed; the value is "
            + "case-sensitive and must be name, cellCount, capacity, cycles, healthScore, or status, and any other "
            + "value returns 400.";
    private static final String AIRFIELD_SORT_DESCRIPTION = "Optional airfield sort key. Missing, empty, or "
            + "whitespace-only applies the existing default order; surrounding whitespace is trimmed; the value is "
            + "case-sensitive and must be name, latitude, longitude, elevationMeters, visibility, madbId, "
            + "flightCount, or lastFlightDate, and any other value returns 400.";
    private static final String ORDER_DESCRIPTION = "Optional sort direction, asc or desc. Missing, empty, or "
            + "whitespace-only defaults to desc when sort is present; surrounding whitespace is trimmed; the value "
            + "is case-sensitive; an order without sort or any other value returns 400.";
    private static final Set<String> FLIGHT_PROPERTIES = Set.of("id", "pilotId", "airfieldId", "modelId",
            "modelImageUrl", "batteryIds", "takeoffAt", "durationSeconds", "takeoffLandingCount", "event",
            "batteryConnectionMode", "purpose", "weather", "temperatureCelsius", "windSpeedKmh", "windGustKmh",
            "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds", "weatherCategory",
            "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds");
    private static final Set<String> BATTERY_PROPERTIES = Set.of("id", "pilots", "name", "cellCount", "capacity",
            "cRating", "chargeCRating", "maxDischargeCRating", "manufacturer", "batteryType", "cycles",
            "purchaseDate", "status", "weightGrams", "health");
    private static final Set<String> AIRFIELD_PROPERTIES = Set.of("id", "name", "latitude", "longitude",
            "elevationMeters", "types", "websiteUrl", "madbId", "ownerPilotId", "visibility", "canEdit",
            "aeroclub", "flightCount", "lastFlightDate");
    private static final BiFunction<String, String, Integer> CASE_INSENSITIVE =
            (left, right) -> String.CASE_INSENSITIVE_ORDER.compare(left, right);
    private static final BiFunction<String, String, Integer> NATURAL_STRING =
            (left, right) -> left.compareTo(right);
    private static final BiFunction<Integer, Integer, Integer> INTEGER_COMPARE = Integer::compare;
    private static final BiFunction<Double, Double, Integer> DOUBLE_COMPARE = Double::compare;
    private static final BiFunction<BigDecimal, BigDecimal, Integer> DECIMAL_COMPARE = BigDecimal::compareTo;
    private static final BiFunction<Instant, Instant, Integer> INSTANT_COMPARE = Instant::compareTo;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String adminToken;
    private String pilotToken;
    private String viewerToken;
    private final List<PilotRef> pilots = new ArrayList<>();
    private final List<ModelRef> models = new ArrayList<>();
    private final List<AirfieldMeta> airfields = new ArrayList<>();
    private final List<BatteryMeta> batteries = new ArrayList<>();
    private final List<FlightMeta> flights = new ArrayList<>();
    private long managedPilotId;
    private long unmanagedPilotId;

    @BeforeAll
    void createSyntheticFixture() throws Exception {
        adminToken = loginAdmin();
        Account pilotAccount = createAccount("sorting-pilot");
        Account viewerAccount = createAccount("sorting-viewer");
        role(adminToken, pilotAccount.userId(), "PILOT");
        role(adminToken, viewerAccount.userId(), "VIEWER");
        pilotToken = login(pilotAccount.username(), PASSWORD);
        viewerToken = login(viewerAccount.username(), PASSWORD);
        createPilotsAndModels(pilotAccount);
        createAirfieldsFixture();
        createBatteriesFixture();
        createFlightsFixture();
    }

    private void createPilotsAndModels(Account pilotAccount) throws Exception {
        String[] pilotNames = {"Alpha Pilot", "alpha pilot", "Bravo Pilot", "bravo pilot", "Charlie Pilot",
            "Delta Pilot"};
        String[] modelNames = {"Alpha Model", "alpha model", "Bravo Model", "bravo model", "Charlie Model",
            "Delta Model"};
        for (int index = 0; index < pilotNames.length; index++) {
            long pilotId = createPilot(adminToken, pilotNames[index]);
            pilots.add(new PilotRef(pilotId, pilotNames[index]));
            long modelId = createModel(adminToken, pilotId, modelNames[index]);
            models.add(new ModelRef(modelId, modelNames[index]));
        }
        managedPilotId = pilots.get(0).id();
        unmanagedPilotId = pilots.get(5).id();
        addManager(adminToken, managedPilotId, pilotAccount.userId());
    }

    private void createAirfieldsFixture() throws Exception {
        String[] names = {"Airfield Alpha", "airfield alpha", "Bravo Field", "bravo field", "Charlie Strip",
            "charlie strip"};
        for (int index = 0; index < 27; index++) {
            boolean isPublic = index < 22;
            String visibility = isPublic ? "PUBLIC" : "PRIVATE";
            Double elevationMeters = index % 4 == 0 ? null : 100.0 + (index % 5) * 25.5;
            String madbId = switch (index % 4) {
                case 0 -> null;
                case 1 -> "AT" + (100 + (index % 3));
                case 2 -> String.valueOf(2000 + (index % 3));
                default -> "https://ma-db.com/airfield/" + (3000 + (index % 3));
            };
            Long ownerPilotId = isPublic ? null : (index <= 23 ? managedPilotId : unmanagedPilotId);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("name", names[index % names.length]);
            body.put("latitude", -5.0 + (index % 7) * 2.5);
            body.put("longitude", 10.0 + (index % 6) * 3.25);
            if (elevationMeters != null) {
                body.put("elevationMeters", elevationMeters);
            }
            if (madbId != null) {
                body.put("madbId", madbId);
            }
            if (ownerPilotId != null) {
                body.put("ownerPilotId", ownerPilotId);
            }
            body.put("visibility", visibility);
            long airfieldId = createAirfield(adminToken, body);
            boolean sharedWithManaged = index == 24;
            if (sharedWithManaged) {
                shareAirfield(adminToken, airfieldId, managedPilotId);
            }
            airfields.add(new AirfieldMeta(airfieldId, names[index % names.length],
                    ((Number) body.get("latitude")).doubleValue(),
                    ((Number) body.get("longitude")).doubleValue(), elevationMeters, visibility, madbId,
                    ownerPilotId, sharedWithManaged));
        }
    }

    private void createBatteriesFixture() throws Exception {
        String[] names = {"Pack Alpha", "pack alpha", "Pack Bravo", "pack bravo", "Pack Charlie",
            "pack charlie"};
        BigDecimal[] capacities = {new BigDecimal("99.90"), new BigDecimal("100.00"),
            new BigDecimal("1000.00"), new BigDecimal("99.9"), new BigDecimal("100"),
            new BigDecimal("500.50")};
        for (int index = 0; index < 24; index++) {
            int group = index % 4;
            int baseCellCount = 1 + ((index / 4) % 4);
            int cellCount = group == 2 || group == 3 ? 2 : baseCellCount;
            BigDecimal capacity = capacities[index % capacities.length];
            Integer initialCycles = index % 7 == 0 ? null : Integer.valueOf((index % 5) + 1);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("pilotId", pilots.get(0).id());
            body.put("name", names[index % names.length]);
            body.put("cellCount", cellCount);
            body.put("capacity", capacity);
            body.put("cRating", 20);
            body.put("cycles", initialCycles);
            long batteryId = createBattery(adminToken, body);
            Integer expectedHealth;
            if (group == 0) {
                expectedHealth = null;
            } else {
                chargeBattery(adminToken, batteryId, capacity, cellCount, group);
                expectedHealth = group == 1 ? 100 : group == 2 ? 67 : 13;
            }
            String status = index % 5 == 0 ? "RETIRED" : "ACTIVE";
            if ("RETIRED".equals(status)) {
                retireBattery(adminToken, batteryId);
            }
            Integer finalCycles;
            if (group == 0 || initialCycles == null) {
                finalCycles = initialCycles;
            } else {
                finalCycles = initialCycles + 1;
            }
            JsonNode stored = getJson(adminToken, "/api/batteries/" + batteryId);
            assertEquals(expectedHealth, stored.path("health").path("score").isNull() ? null
                    : stored.path("health").path("score").intValue(),
                    "battery fixture health score for index " + index);
            assertEquals(finalCycles, stored.path("cycles").isNull() ? null : stored.path("cycles").intValue(),
                    "battery fixture cycles for index " + index);
            batteries.add(new BatteryMeta(batteryId, names[index % names.length], cellCount, capacity,
                    finalCycles, expectedHealth, status));
        }
    }

    private void createFlightsFixture() throws Exception {
        int[] durations = {60, 120, 300, 120, 60, 600, 300, 180};
        int[] landingCounts = {1, 2, 3, 2, 1, 4};
        List<AirfieldMeta> publicFields = airfields.subList(0, 22);
        for (int index = 0; index < 24; index++) {
            int pair = index % 6;
            PilotRef pilot = pilots.get(pair);
            ModelRef model = models.get(pair);
            AirfieldMeta field = index == 23 ? airfields.get(25) : publicFields.get(index % 22);
            Set<Long> batteryIds = new LinkedHashSet<>();
            if (pair == 0 && index == 0 || index == 12) {
                batteryIds.add(batteries.get(1).id());
            } else if (pair == 0) {
                batteryIds.add(batteries.get(2).id());
            }
            int day = index <= 21 ? index + 1 : 23;
            Instant takeoffAt = Instant.parse("2025-01-" + String.format("%02d", day) + "T10:00:00Z");
            int durationSeconds = durations[index % durations.length];
            int landingCount = landingCounts[index % landingCounts.length];
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("pilotId", pilot.id());
            body.put("airfieldId", field.id());
            body.put("modelId", model.id());
            body.put("batteryIds", List.copyOf(batteryIds));
            body.put("takeoffAt", takeoffAt.toString());
            body.put("durationSeconds", durationSeconds);
            body.put("takeoffLandingCount", landingCount);
            body.put("event", "Synthetic sorting flight " + index);
            long flightId = createFlight(adminToken, body);
            flights.add(new FlightMeta(flightId, pilot.id(), pilot.name(), model.id(), model.name(),
                    field.id(), batteryIds, takeoffAt, durationSeconds, landingCount));
        }
    }

    @Test
    void fixtureIncludesTiedAndNullableValuesForEveryNullableSortKey() {
        assertTrue(batteries.stream().anyMatch(battery -> battery.cycles() == null));
        assertTrue(batteries.stream().anyMatch(battery -> battery.cycles() != null));
        assertTrue(batteries.stream().anyMatch(battery -> battery.healthScore() == null));
        assertTrue(batteries.stream().anyMatch(battery -> battery.healthScore() != null));
        assertTrue(airfields.stream().anyMatch(airfield -> airfield.elevationMeters() == null));
        assertTrue(airfields.stream().anyMatch(airfield -> airfield.elevationMeters() != null));
        assertTrue(airfields.stream().anyMatch(airfield -> airfield.madbId() == null));
        assertTrue(airfields.stream().anyMatch(airfield -> airfield.madbId() != null));
        assertTrue(airfields.stream().anyMatch(airfield -> "PRIVATE".equals(airfield.visibility())));
        assertTrue(airfields.stream().anyMatch(airfield -> "PUBLIC".equals(airfield.visibility())));
        assertTrue(hasDuplicate(batteries, BatteryMeta::cellCount));
        assertTrue(hasDuplicate(batteries, BatteryMeta::capacity));
        assertTrue(hasDuplicate(batteries, BatteryMeta::cycles));
        assertTrue(hasDuplicate(batteries, BatteryMeta::healthScore));
        assertTrue(hasDuplicate(batteries, BatteryMeta::status));
        assertTrue(hasDuplicate(flights, FlightMeta::durationSeconds));
        assertTrue(hasDuplicate(flights, FlightMeta::takeoffLandingCount));
        assertTrue(hasDuplicate(flights, FlightMeta::takeoffAt));
        assertTrue(hasDuplicate(airfields, AirfieldMeta::elevationMeters));
        assertTrue(hasDuplicate(airfields, AirfieldMeta::madbId));
        assertTrue(hasDuplicate(airfields, AirfieldMeta::visibility));
        assertTrue(hasDuplicate(airfields, AirfieldMeta::latitude));
    }

    @Test
    void sortedPagesMatchIndependentOrderForEveryKeyAndDirection() throws Exception {
        PageResult flightBaseline = fetchPages(adminToken, "/api/flights", Map.of(), PAGE_SIZE, "flight baseline");
        PageResult batteryBaseline = fetchPages(adminToken, "/api/batteries", Map.of(), PAGE_SIZE,
                "battery baseline");
        PageResult airfieldBaseline = fetchPages(adminToken, "/api/airfields", Map.of(), PAGE_SIZE,
                "airfield baseline");
        assertEquals(24, flightBaseline.totalElements());
        assertEquals(5, flightBaseline.totalPages());
        assertEquals(24, batteryBaseline.totalElements());
        assertEquals(5, batteryBaseline.totalPages());
        assertEquals(27, airfieldBaseline.totalElements());
        assertEquals(6, airfieldBaseline.totalPages());
        assertEquals(FLIGHT_PROPERTIES, flightBaseline.firstRowFields());
        assertEquals(BATTERY_PROPERTIES, batteryBaseline.firstRowFields());
        assertEquals(AIRFIELD_PROPERTIES, airfieldBaseline.firstRowFields());
        for (String key : List.of("pilotName", "modelName", "takeoffAt", "durationSeconds",
                "takeoffLandingCount")) {
            assertSortedEndpoint(adminToken, "/api/flights", key, expectedFlightOrder(key, "asc"),
                    expectedFlightOrder(key, "desc"), flightBaseline, "flight");
        }
        for (String key : List.of("name", "cellCount", "capacity", "cycles", "healthScore", "status")) {
            assertSortedEndpoint(adminToken, "/api/batteries", key, expectedBatteryOrder(key, "asc"),
                    expectedBatteryOrder(key, "desc"), batteryBaseline, "battery");
        }
        for (String key : List.of("name", "latitude", "longitude", "elevationMeters", "visibility", "madbId")) {
            assertSortedEndpoint(adminToken, "/api/airfields", key, expectedAirfieldOrder(airfields, key, "asc"),
                    expectedAirfieldOrder(airfields, key, "desc"), airfieldBaseline, "airfield");
        }
        assertDefaultAndTrimmedOrders(flightBaseline, batteryBaseline, airfieldBaseline);
    }

    private void assertSortedEndpoint(String token, String path, String key, List<Long> ascending,
            List<Long> descending, PageResult baseline, String label) throws Exception {
        PageResult asc = fetchPages(token, path, Map.of("sort", key, "order", "asc"), PAGE_SIZE,
                label + " " + key + " asc");
        assertEquals(ascending, asc.ids(), label + " " + key + " asc order");
        assertEquals(baseline.totalElements(), asc.totalElements(), label + " " + key + " asc totalElements");
        assertEquals(baseline.totalPages(), asc.totalPages(), label + " " + key + " asc totalPages");
        PageResult desc = fetchPages(token, path, Map.of("sort", key, "order", "desc"), PAGE_SIZE,
                label + " " + key + " desc");
        assertEquals(descending, desc.ids(), label + " " + key + " desc order");
        PageResult defaultDesc = fetchPages(token, path, Map.of("sort", key), PAGE_SIZE,
                label + " " + key + " default order");
        assertEquals(descending, defaultDesc.ids(), label + " " + key + " defaults to desc");
        assertEquals(baseline.totalElements(), defaultDesc.totalElements(), label + " " + key + " default total");
        assertEquals(baseline.totalPages(), defaultDesc.totalPages(), label + " " + key + " default pages");
    }

    private void assertDefaultAndTrimmedOrders(PageResult flightBaseline, PageResult batteryBaseline,
            PageResult airfieldBaseline) throws Exception {
        assertEquals(flightBaseline.ids(), fetchPages(adminToken, "/api/flights", Map.of("sort", ""),
                PAGE_SIZE, "flight empty sort").ids());
        assertEquals(batteryBaseline.ids(), fetchPages(adminToken, "/api/batteries",
                Map.of("sort", "   ", "order", "  "), PAGE_SIZE, "battery blank sort").ids());
        assertEquals(airfieldBaseline.ids(), fetchPages(adminToken, "/api/airfields",
                Map.of("sort", "\t", "order", ""), PAGE_SIZE, "airfield blank sort").ids());
        PageResult trimmedFlight = fetchPages(adminToken, "/api/flights",
                Map.of("sort", "  durationSeconds  ", "order", "  asc  "), PAGE_SIZE, "flight trimmed");
        assertEquals(expectedFlightOrder("durationSeconds", "asc"), trimmedFlight.ids());
        PageResult trimmedBattery = fetchPages(adminToken, "/api/batteries",
                Map.of("sort", " cycles ", "order", "   "), PAGE_SIZE, "battery trimmed blank order");
        assertEquals(expectedBatteryOrder("cycles", "desc"), trimmedBattery.ids());
        PageResult trimmedAirfield = fetchPages(adminToken, "/api/airfields",
                Map.of("sort", "  madbId  ", "order", "  asc  "), PAGE_SIZE, "airfield trimmed");
        assertEquals(expectedAirfieldOrder(airfields, "madbId", "asc"), trimmedAirfield.ids());
        assertSortError("/api/airfields", Map.of("sort", " name ", "order", "  ASC  "), 400, ORDER_ERROR, "order");
    }

    @Test
    void sortValidationErrorsDoNotWriteAndValidSortingIsReadOnly() throws Exception {
        long beforeAudit = auditCount();
        long beforeFlights = rowCount("flights");
        long beforeBatteries = rowCount("batteries");
        long beforeAirfields = rowCount("airfields");
        String beforeFlightBody = listBody("/api/flights?size=100");
        String beforeBatteryBody = listBody("/api/batteries?size=100");
        String beforeAirfieldBody = listBody("/api/airfields?size=100");

        fetchPages(adminToken, "/api/flights", Map.of("sort", "durationSeconds", "order", "asc"), PAGE_SIZE,
                "flight read-only sort");
        fetchPages(adminToken, "/api/batteries", Map.of("sort", "capacity", "order", "desc"), PAGE_SIZE,
                "battery read-only sort");
        fetchPages(adminToken, "/api/airfields", Map.of("sort", "madbId", "order", "asc"), PAGE_SIZE,
                "airfield read-only sort");
        for (String invalidSort : List.of("PilotName", "pilotname", "bogus")) {
            assertSortError("/api/flights", Map.of("sort", invalidSort), 400, FLIGHT_SORT_ERROR, "sort");
        }
        for (String invalidSort : List.of("Name", "cellcount", "bogus")) {
            assertSortError("/api/batteries", Map.of("sort", invalidSort), 400, BATTERY_SORT_ERROR, "sort");
        }
        for (String invalidSort : List.of("Name", "madbID", "bogus")) {
            assertSortError("/api/airfields", Map.of("sort", invalidSort), 400, AIRFIELD_SORT_ERROR, "sort");
        }
        for (String invalidOrder : List.of("ASC", "Desc", "up", "ascending")) {
            assertSortError("/api/flights", Map.of("sort", "pilotName", "order", invalidOrder), 400,
                    ORDER_ERROR, "order");
            assertSortError("/api/batteries", Map.of("sort", "name", "order", invalidOrder), 400,
                    ORDER_ERROR, "order");
            assertSortError("/api/airfields", Map.of("sort", "name", "order", invalidOrder), 400,
                    ORDER_ERROR, "order");
        }
        for (String path : List.of("/api/flights", "/api/batteries", "/api/airfields")) {
            String validSort = path.equals("/api/flights") ? "pilotName"
                    : path.equals("/api/batteries") ? "name" : "madbId";
            assertSortError(path, Map.of("order", "asc"), 400, ORDER_WITHOUT_SORT_ERROR, "order");
            assertSortError(path, Map.of("order", "desc"), 400, ORDER_WITHOUT_SORT_ERROR, "order");
            assertSortError(path, Map.of("sort", "   ", "order", "asc"), 400,
                    ORDER_WITHOUT_SORT_ERROR, "order");
            assertSortError(path, Map.of("sort", "", "order", "desc"), 400,
                    ORDER_WITHOUT_SORT_ERROR, "order");
            assertSortError(path, Map.of("order", "up"), 400, ORDER_WITHOUT_SORT_ERROR, "order");
            assertSortError(path, Map.of("sort", validSort, "order", " up "), 400, ORDER_ERROR, "order");
        }
        assertEquals(beforeAudit, auditCount(), "valid sorting or invalid requests wrote audit entries");
        assertEquals(beforeFlights, rowCount("flights"), "sorting changed flights");
        assertEquals(beforeBatteries, rowCount("batteries"), "sorting changed batteries");
        assertEquals(beforeAirfields, rowCount("airfields"), "sorting changed airfields");
        assertEquals(beforeFlightBody, listBody("/api/flights?size=100"), "stored flight data changed");
        assertEquals(beforeBatteryBody, listBody("/api/batteries?size=100"), "stored battery data changed");
        assertEquals(beforeAirfieldBody, listBody("/api/airfields?size=100"), "stored airfield data changed");
    }

    @Test
    void flightFiltersAndVisibilityCombineWithSorting() throws Exception {
        Map<String, String> pilotFilter = Map.of("pilotId", String.valueOf(pilots.get(0).id()));
        Map<String, String> modelFilter = Map.of("modelId", String.valueOf(models.get(1).id()));
        Map<String, String> airfieldFilter = Map.of("airfieldId", String.valueOf(airfields.get(0).id()));
        Map<String, String> batteryFilter = Map.of("batteryId", String.valueOf(batteries.get(1).id()));
        Map<String, String> dateFilter = Map.of("fromDate", "2025-01-05", "toDate", "2025-01-10");
        for (Map<String, String> filter : List.of(pilotFilter, modelFilter, airfieldFilter, batteryFilter,
                dateFilter)) {
            List<FlightMeta> matching = flights.stream().filter(flight -> matchesFlight(flight, filter)).toList();
            assertFalse(matching.isEmpty(), "filter fixture matches " + filter);
            for (String order : List.of("asc", "desc")) {
                Map<String, String> params = new LinkedHashMap<>(filter);
                params.put("sort", "durationSeconds");
                params.put("order", order);
                PageResult sorted = fetchPages(adminToken, "/api/flights", params, PAGE_SIZE,
                        "flight filter " + filter + " " + order);
                List<Long> expected = flightOrder(matching, "durationSeconds", order);
                assertEquals(expected, sorted.ids(), "flight filtered sort " + filter + " " + order);
                PageResult baseline = fetchPages(adminToken, "/api/flights", filter, PAGE_SIZE,
                        "flight filter baseline " + filter);
                assertEquals(matching.size(), baseline.totalElements(), "flight filter totalElements " + filter);
                assertEquals((matching.size() + PAGE_SIZE - 1) / PAGE_SIZE, baseline.totalPages(),
                        "flight filter totalPages " + filter);
                assertEquals(baseline.totalElements(), sorted.totalElements(),
                        "flight sorted totalElements " + filter);
                assertEquals(baseline.totalPages(), sorted.totalPages(), "flight sorted totalPages " + filter);
            }
        }
        Map<String, String> invalidDateFilter = new LinkedHashMap<>();
        invalidDateFilter.put("fromDate", "2025-01-10");
        invalidDateFilter.put("toDate", "2025-01-09");
        invalidDateFilter.put("sort", "pilotName");
        assertSortError("/api/flights", invalidDateFilter, 400, "fromDate must not be after toDate", null);
        long privateFieldId = airfields.get(25).id();
        PageResult inaccessible = fetchPages(viewerToken, "/api/flights",
                Map.of("airfieldId", String.valueOf(privateFieldId), "sort", "pilotName", "order", "asc"),
                PAGE_SIZE, "viewer inaccessible airfield sort");
        assertEquals(List.of(), inaccessible.ids(), "inaccessible airfield filter returns empty page");
        assertEquals(0, inaccessible.totalElements(), "inaccessible airfield totalElements");
        assertEquals(0, inaccessible.totalPages(), "inaccessible airfield totalPages");
        PageResult adminPrivate = fetchPages(adminToken, "/api/flights",
                Map.of("airfieldId", String.valueOf(privateFieldId), "sort", "pilotName", "order", "asc"),
                PAGE_SIZE, "admin private airfield sort");
        assertEquals(List.of(flights.get(23).id()), adminPrivate.ids(),
                "admin sees the flight on the private airfield");
        mockMvc.perform(get("/api/flights").param("sort", "pilotName")).andExpect(status().isUnauthorized());
    }

    @Test
    void batteryFiltersAndRolesCombineWithSorting() throws Exception {
        Map<String, String> filter = Map.of("name", "  ALPHA  ");
        List<BatteryMeta> matching = batteries.stream()
                .filter(battery -> battery.name().toLowerCase().contains("alpha")).toList();
        assertFalse(matching.isEmpty(), "battery name filter fixture matches");
        PageResult sorted = fetchPages(adminToken, "/api/batteries",
                Map.of("name", "  ALPHA  ", "sort", "name", "order", "asc"), PAGE_SIZE, "battery filtered sorted");
        assertEquals(expectedBatteryOrder(matching, "name", "asc"), sorted.ids(),
                "trimmed case-insensitive battery filter with sort");
        PageResult baseline = fetchPages(adminToken, "/api/batteries", filter, PAGE_SIZE,
                "battery filter baseline");
        assertEquals(matching.size(), baseline.totalElements(), "battery filtered totalElements");
        assertEquals((matching.size() + PAGE_SIZE - 1) / PAGE_SIZE, baseline.totalPages(),
                "battery filtered totalPages");
        assertEquals(baseline.totalElements(), sorted.totalElements(), "battery sorted totalElements");
        assertEquals(baseline.totalPages(), sorted.totalPages(), "battery sorted totalPages");
        for (String token : List.of(pilotToken, viewerToken)) {
            PageResult roleSorted = fetchPages(token, "/api/batteries",
                    Map.of("sort", "capacity", "order", "desc"), PAGE_SIZE, "battery role sorted");
            assertEquals(expectedBatteryOrder(batteries, "capacity", "desc"), roleSorted.ids(),
                    "authenticated role keeps the sorted battery set");
        }
        mockMvc.perform(get("/api/batteries").param("sort", "name")).andExpect(status().isUnauthorized());
    }

    @Test
    void airfieldVisibilityAndPilotIdCombineWithSorting() throws Exception {
        List<AirfieldCase> cases = List.of(
                new AirfieldCase("admin managed", adminToken, managedPilotId, null),
                new AirfieldCase("admin unknown", adminToken, 999999L, null),
                new AirfieldCase("viewer managed", viewerToken, managedPilotId, airfield ->
                        "PUBLIC".equals(airfield.visibility())),
                new AirfieldCase("viewer unmanaged", viewerToken, unmanagedPilotId, airfield ->
                        "PUBLIC".equals(airfield.visibility())),
                new AirfieldCase("pilot default", pilotToken, null, this::pilotVisible),
                new AirfieldCase("pilot managed", pilotToken, managedPilotId, this::pilotVisible),
                new AirfieldCase("pilot unmanaged", pilotToken, unmanagedPilotId, this::pilotVisible),
                new AirfieldCase("pilot unknown", pilotToken, 999999L, this::pilotVisible));
        for (AirfieldCase item : cases) {
            List<AirfieldMeta> visible = airfields.stream()
                    .filter(field -> item.visible() == null || item.visible().test(field)).toList();
            Map<String, String> sortedParams = new LinkedHashMap<>();
            if (item.pilotId() != null) {
                sortedParams.put("pilotId", String.valueOf(item.pilotId()));
            }
            sortedParams.put("sort", "name");
            sortedParams.put("order", "asc");
            PageResult sorted = fetchPages(item.token(), "/api/airfields", sortedParams, PAGE_SIZE,
                    "airfield " + item.label());
            assertEquals(expectedAirfieldOrder(visible, "name", "asc"), sorted.ids(),
                    "airfield visible sorted order " + item.label());
            Map<String, String> baselineParams = new LinkedHashMap<>();
            if (item.pilotId() != null) {
                baselineParams.put("pilotId", String.valueOf(item.pilotId()));
            }
            PageResult baseline = fetchPages(item.token(), "/api/airfields", baselineParams, PAGE_SIZE,
                    "airfield baseline " + item.label());
            assertEquals(visible.size(), baseline.totalElements(), "airfield totalElements " + item.label());
            assertEquals((visible.size() + PAGE_SIZE - 1) / PAGE_SIZE, baseline.totalPages(),
                    "airfield totalPages " + item.label());
            assertEquals(baseline.totalElements(), sorted.totalElements(),
                    "airfield sorted totalElements " + item.label());
            assertEquals(baseline.totalPages(), sorted.totalPages(), "airfield sorted totalPages " + item.label());
        }
        List<Long> viewerIds = fetchPages(viewerToken, "/api/airfields",
                Map.of("sort", "name", "order", "asc"), PAGE_SIZE, "viewer airfields").ids();
        for (AirfieldMeta field : airfields) {
            if ("PUBLIC".equals(field.visibility())) {
                assertTrue(viewerIds.contains(field.id()), "viewer sees public airfield " + field.id());
            } else {
                assertFalse(viewerIds.contains(field.id()), "viewer hides private airfield " + field.id());
            }
        }
        List<Long> pilotIds = fetchPages(pilotToken, "/api/airfields",
                Map.of("sort", "name", "order", "asc"), PAGE_SIZE, "pilot airfields").ids();
        assertTrue(pilotIds.contains(airfields.get(22).id()), "pilot sees owner-managed airfield");
        assertTrue(pilotIds.contains(airfields.get(23).id()), "pilot sees owner-managed airfield 2");
        assertTrue(pilotIds.contains(airfields.get(24).id()), "pilot sees shared airfield");
        assertFalse(pilotIds.contains(airfields.get(25).id()), "pilot hides unshared private airfield");
        assertFalse(pilotIds.contains(airfields.get(26).id()), "pilot hides unshared private airfield 2");
        List<Long> pilotUnmanagedIds = fetchPages(pilotToken, "/api/airfields",
                Map.of("pilotId", String.valueOf(unmanagedPilotId), "sort", "name", "order", "asc"), PAGE_SIZE,
                "pilot unmanaged pilotId airfields").ids();
        assertEquals(pilotIds, pilotUnmanagedIds, "unmanaged pilotId grants no extra airfields");
        mockMvc.perform(get("/api/airfields").param("sort", "name")).andExpect(status().isUnauthorized());
    }

    @Test
    void openApiDocumentsSortParametersAndPreservesResponseContract() throws Exception {
        JsonNode document = tree(mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertQueryParameters(document, "/api/flights",
                Set.of("pilotId", "modelId", "airfieldId", "batteryId", "search", "fromDate", "toDate", "page",
                        "size", "sort", "order"),
                FLIGHT_SORT_DESCRIPTION, List.of("pilotName", "modelName", "takeoffAt", "durationSeconds",
                        "takeoffLandingCount"));
        assertQueryParameters(document, "/api/batteries", Set.of("page", "size", "name", "sort", "order"),
                BATTERY_SORT_DESCRIPTION, List.of("name", "cellCount", "capacity", "cycles", "healthScore",
                        "status"));
        assertQueryParameters(document, "/api/airfields", Set.of("page", "size", "pilotId", "search", "sort",
                "order"),
                AIRFIELD_SORT_DESCRIPTION, List.of("name", "latitude", "longitude", "elevationMeters",
                        "visibility", "madbId", "flightCount", "lastFlightDate"));
        JsonNode flightParameters = document.path("paths").path("/api/flights").path("get").path("parameters");
        assertTrue(parameter(flightParameters, "pilotId").path("schema").path("type").asText().equals("integer"));
        assertEquals("int64", parameter(flightParameters, "pilotId").path("schema").path("format").asText());
        JsonNode batteryParameters = document.path("paths").path("/api/batteries").path("get").path("parameters");
        assertEquals("string", parameter(batteryParameters, "name").path("schema").path("type").asText());
        JsonNode airfieldParameters = document.path("paths").path("/api/airfields").path("get").path("parameters");
        assertTrue(parameter(airfieldParameters, "pilotId").path("description").asText()
                .contains("does not grant access"));
        assertResponseSchema(document, "FlightResponse", FLIGHT_PROPERTIES);
        assertResponseSchema(document, "BatteryResponse", BATTERY_PROPERTIES);
        assertResponseSchema(document, "AirfieldResponse", AIRFIELD_PROPERTIES);
    }

    private void assertQueryParameters(JsonNode document, String path, Set<String> expectedNames,
            String sortDescription, List<String> sortValues) {
        JsonNode parameters = document.path("paths").path(path).path("get").path("parameters");
        Set<String> names = new LinkedHashSet<>();
        for (JsonNode parameter : parameters) {
            names.add(parameter.path("name").asText());
            assertEquals("query", parameter.path("in").asText(), parameter.path("name") + " location");
            assertTrue(parameter.path("required").isBoolean() && !parameter.path("required").asBoolean(),
                    parameter.path("name") + " required false");
        }
        assertEquals(expectedNames, names, path + " query parameter names");
        JsonNode sort = parameter(parameters, "sort");
        assertEquals(sortDescription, sort.path("description").asText(), path + " sort description");
        assertEquals(sortDescription, sort.path("schema").path("description").asText(),
                path + " sort schema description");
        assertEquals("string", sort.path("schema").path("type").asText(), path + " sort type");
        assertFalse(sort.path("schema").has("format"), path + " sort schema format");
        assertEquals(sortValues, textList(sort.path("schema").path("enum")), path + " sort enum");
        for (String key : sortValues) {
            assertTrue(sortDescription.contains(key), path + " sort description names " + key);
        }
        for (String token : List.of("trim", "empty", "whitespace-only", "default", "case-sensitive", "400")) {
            assertTrue(sortDescription.contains(token), path + " sort description names " + token);
        }
        JsonNode order = parameter(parameters, "order");
        assertEquals(ORDER_DESCRIPTION, order.path("description").asText(), path + " order description");
        assertEquals(ORDER_DESCRIPTION, order.path("schema").path("description").asText(),
                path + " order schema description");
        assertEquals("string", order.path("schema").path("type").asText(), path + " order type");
        assertFalse(order.path("schema").has("format"), path + " order schema format");
        assertEquals(List.of("asc", "desc"), textList(order.path("schema").path("enum")), path + " order enum");
    }

    private JsonNode parameter(JsonNode parameters, String name) {
        for (JsonNode parameter : parameters) {
            if (name.equals(parameter.path("name").asText())) {
                return parameter;
            }
        }
        throw new AssertionError("Missing query parameter " + name);
    }

    private void assertResponseSchema(JsonNode document, String schemaName, Set<String> expectedProperties) {
        JsonNode schema = document.path("components").path("schemas").path(schemaName);
        Set<String> properties = new LinkedHashSet<>();
        schema.path("properties").fieldNames().forEachRemaining(properties::add);
        assertEquals(expectedProperties, properties, schemaName + " properties");
        assertEquals(expectedProperties, Set.copyOf(textList(schema.path("required"))),
                schemaName + " required properties");
    }

    private boolean pilotVisible(AirfieldMeta field) {
        return "PUBLIC".equals(field.visibility()) || field.ownerPilotId() != null
                && field.ownerPilotId() == managedPilotId || field.sharedWithManaged();
    }

    private void assertSortError(String path, Map<String, String> params, int expectedStatus, String message,
            String field) throws Exception {
        MockHttpServletRequestBuilder request = get(path);
        params.forEach(request::param);
        request.header("Authorization", "Bearer " + adminToken);
        var response = mockMvc.perform(request).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        assertEquals(expectedStatus, response.getStatus(), path + " " + params + " response "
                + response.getContentAsString());
        Map<String, Object> body = JsonPath.read(response.getContentAsString(), "$");
        assertEquals(Set.of("timestamp", "status", "error", "message", "fieldErrors"), body.keySet(),
                path + " error properties");
        assertEquals(message, body.get("message"), path + " error message");
        if (field != null) {
            @SuppressWarnings("unchecked")
            Map<String, Object> fieldErrors = (Map<String, Object>) body.get("fieldErrors");
            assertTrue(fieldErrors.containsKey(field), path + " field error " + field);
            assertEquals(message, fieldErrors.get(field), path + " field error message " + field);
        }
    }

    private boolean matchesFlight(FlightMeta flight, Map<String, String> filter) {
        if (filter.containsKey("pilotId") && flight.pilotId() != Long.parseLong(filter.get("pilotId"))) {
            return false;
        }
        if (filter.containsKey("modelId") && flight.modelId() != Long.parseLong(filter.get("modelId"))) {
            return false;
        }
        if (filter.containsKey("airfieldId") && flight.airfieldId() != Long.parseLong(filter.get("airfieldId"))) {
            return false;
        }
        if (filter.containsKey("batteryId")
                && !flight.batteryIds().contains(Long.parseLong(filter.get("batteryId")))) {
            return false;
        }
        LocalDate takeoffDate = LocalDate.ofInstant(flight.takeoffAt(), ZoneOffset.UTC);
        if (filter.containsKey("fromDate") && takeoffDate.isBefore(LocalDate.parse(filter.get("fromDate")))) {
            return false;
        }
        if (filter.containsKey("toDate") && takeoffDate.isAfter(LocalDate.parse(filter.get("toDate")))) {
            return false;
        }
        return true;
    }

    private List<Long> expectedFlightOrder(String key, String order) {
        return flightOrder(flights, key, order);
    }

    private List<Long> flightOrder(List<FlightMeta> items, String key, String order) {
        return switch (key) {
            case "pilotName" -> expectedIds(items, order, FlightMeta::pilotName, CASE_INSENSITIVE);
            case "modelName" -> expectedIds(items, order, FlightMeta::modelName, CASE_INSENSITIVE);
            case "takeoffAt" -> expectedIds(items, order, FlightMeta::takeoffAt, INSTANT_COMPARE);
            case "durationSeconds" -> expectedIds(items, order, FlightMeta::durationSeconds, INTEGER_COMPARE);
            case "takeoffLandingCount" -> expectedIds(items, order, FlightMeta::takeoffLandingCount,
                    INTEGER_COMPARE);
            default -> throw new IllegalArgumentException(key);
        };
    }

    private List<Long> expectedBatteryOrder(String key, String order) {
        return expectedBatteryOrder(batteries, key, order);
    }

    private List<Long> expectedBatteryOrder(List<BatteryMeta> items, String key, String order) {
        return switch (key) {
            case "name" -> expectedIds(items, order, BatteryMeta::name, CASE_INSENSITIVE);
            case "cellCount" -> expectedIds(items, order, BatteryMeta::cellCount, INTEGER_COMPARE);
            case "capacity" -> expectedIds(items, order, BatteryMeta::capacity, DECIMAL_COMPARE);
            case "cycles" -> expectedIds(items, order, BatteryMeta::cycles, INTEGER_COMPARE);
            case "healthScore" -> expectedIds(items, order, BatteryMeta::healthScore, INTEGER_COMPARE);
            case "status" -> expectedIds(items, order, BatteryMeta::status, NATURAL_STRING);
            default -> throw new IllegalArgumentException(key);
        };
    }

    private List<Long> expectedAirfieldOrder(List<AirfieldMeta> items, String key, String order) {
        return switch (key) {
            case "name" -> expectedIds(items, order, AirfieldMeta::name, CASE_INSENSITIVE);
            case "latitude" -> expectedIds(items, order, AirfieldMeta::latitude, DOUBLE_COMPARE);
            case "longitude" -> expectedIds(items, order, AirfieldMeta::longitude, DOUBLE_COMPARE);
            case "elevationMeters" -> expectedIds(items, order, AirfieldMeta::elevationMeters, DOUBLE_COMPARE);
            case "visibility" -> expectedIds(items, order, AirfieldMeta::visibility, NATURAL_STRING);
            case "madbId" -> expectedIds(items, order, AirfieldMeta::madbId, CASE_INSENSITIVE);
            default -> throw new IllegalArgumentException(key);
        };
    }

    private static <T extends Ided, V> List<Long> expectedIds(List<T> items, String order, Function<T, V> value,
            BiFunction<V, V, Integer> compare) {
        boolean ascending = "asc".equals(order);
        List<T> sorted = new ArrayList<>(items);
        sorted.sort((left, right) -> {
            V leftValue = value.apply(left);
            V rightValue = value.apply(right);
            int result;
            if (leftValue == null && rightValue == null) {
                result = 0;
            } else if (leftValue == null) {
                result = 1;
            } else if (rightValue == null) {
                result = -1;
            } else {
                result = compare.apply(leftValue, rightValue);
                if (result != 0 && !ascending) {
                    result = -result;
                }
            }
            return result == 0 ? Long.compare(left.id(), right.id()) : result;
        });
        return sorted.stream().map(Ided::id).toList();
    }

    private static <T> boolean hasDuplicate(List<T> items, Function<T, Object> value) {
        return items.stream().map(value).filter(item -> item != null)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                .values().stream().anyMatch(count -> count > 1);
    }

    private PageResult fetchPages(String token, String path, Map<String, String> params, int size, String label)
            throws Exception {
        List<Long> ids = new ArrayList<>();
        long totalElements = -1;
        int totalPages = -1;
        Set<String> firstRowFields = Set.of();
        int page = 0;
        do {
            MockHttpServletRequestBuilder request = get(path);
            request.param("page", String.valueOf(page)).param("size", String.valueOf(size));
            params.forEach(request::param);
            request.header("Authorization", "Bearer " + token);
            var response = mockMvc.perform(request).andReturn().getResponse();
            response.setCharacterEncoding("UTF-8");
            assertEquals(200, response.getStatus(), label + " " + params + " response "
                    + response.getContentAsString());
            JsonNode body = tree(response.getContentAsString());
            long pageTotal = body.path("totalElements").longValue();
            int pagePages = body.path("totalPages").intValue();
            if (totalElements == -1) {
                totalElements = pageTotal;
                totalPages = pagePages;
                if (body.path("content").isArray() && !body.path("content").isEmpty()) {
                    Set<String> fields = new LinkedHashSet<>();
                    body.path("content").get(0).fieldNames().forEachRemaining(fields::add);
                    firstRowFields = fields;
                }
            } else {
                assertEquals(totalElements, pageTotal, label + " page " + page + " totalElements");
                assertEquals(totalPages, pagePages, label + " page " + page + " totalPages");
            }
            assertEquals(page, body.path("page").intValue(), label + " page number");
            assertEquals(size, body.path("size").intValue(), label + " page size");
            List<Long> pageIds = new ArrayList<>();
            for (JsonNode row : body.path("content")) {
                pageIds.add(row.path("id").longValue());
            }
            assertTrue(pageIds.size() <= size, label + " page content size");
            ids.addAll(pageIds);
            page++;
        } while (page < totalPages);
        assertEquals(new LinkedHashSet<>(ids).size(), ids.size(), label + " duplicate rows across pages");
        return new PageResult(ids, totalElements, totalPages, firstRowFields);
    }

    private List<String> textList(JsonNode node) {
        assertTrue(node.isArray(), "expected array");
        List<String> values = new ArrayList<>();
        node.forEach(value -> values.add(value.asText()));
        return values;
    }

    private JsonNode tree(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception exception) {
            throw new AssertionError("Response could not be parsed as JSON", exception);
        }
    }

    private JsonNode getJson(String token, String path) throws Exception {
        return tree(mockMvc.perform(get(path).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private String listBody(String path) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private long auditCount() {
        return jdbcTemplate.queryForObject("select count(*) from audit_entries", Long.class);
    }

    private long rowCount(String table) {
        return jdbcTemplate.queryForObject("select count(*) from " + table, Long.class);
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

    private long createAirfield(String token, Map<String, Object> body) throws Exception {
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

    private long createBattery(String token, Map<String, Object> body) throws Exception {
        String response = mockMvc.perform(json(post("/api/batteries"), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
    }

    private void chargeBattery(String token, long batteryId, BigDecimal capacity, int cellCount, int group)
            throws Exception {
        List<BigDecimal> voltages = new ArrayList<>();
        if (group == 1) {
            for (int index = 0; index < cellCount; index++) {
                voltages.add(new BigDecimal("4.20"));
            }
        } else {
            voltages.add(new BigDecimal("4.20"));
            voltages.add(new BigDecimal("3.50"));
        }
        BigDecimal capacityCharged = group == 3 ? capacity.multiply(new BigDecimal("0.10")) : capacity;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("chargedAt", "2025-03-01T10:00:00Z");
        body.put("capacityCharged", capacityCharged);
        body.put("cellVoltages", voltages);
        mockMvc.perform(json(post("/api/batteries/{id}/charges", batteryId), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated());
    }

    private void retireBattery(String token, long batteryId) throws Exception {
        mockMvc.perform(json(post("/api/batteries/{id}/retire", batteryId), token))
                .andExpect(status().isNoContent());
    }

    private long createFlight(String token, Map<String, Object> body) throws Exception {
        String response = mockMvc.perform(json(post("/api/flights"), token)
                        .content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return tree(response).path("id").longValue();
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

    private void role(String token, long userId, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), token)
                        .content(MAPPER.writeValueAsString(Map.of("role", role))))
                .andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token);
    }

    private interface Ided {
        long id();
    }

    private record PilotRef(long id, String name) implements Ided {
    }

    private record ModelRef(long id, String name) implements Ided {
    }

    private record AirfieldMeta(long id, String name, Double latitude, Double longitude, Double elevationMeters,
            String visibility, String madbId, Long ownerPilotId, boolean sharedWithManaged) implements Ided {
    }

    private record BatteryMeta(long id, String name, int cellCount, BigDecimal capacity, Integer cycles,
            Integer healthScore, String status) implements Ided {
    }

    private record FlightMeta(long id, long pilotId, String pilotName, long modelId, String modelName,
            long airfieldId, Set<Long> batteryIds, Instant takeoffAt, int durationSeconds,
            int takeoffLandingCount) implements Ided {
    }

    private record Account(String username, long userId) {
    }

    private record PageResult(List<Long> ids, long totalElements, int totalPages, Set<String> firstRowFields) {
    }

    private record AirfieldCase(String label, String token, Long pilotId,
            java.util.function.Predicate<AirfieldMeta> visible) {
    }
}
