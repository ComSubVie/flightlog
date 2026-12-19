package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryHealthBackfill;
import com.flightlog.backend.battery.BatteryHealthStatus;
import com.flightlog.backend.battery.BatteryHealthTrend;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.battery.ChargeRepository;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=score-admin",
        "flightlog.bootstrap-admin.password=StrongScorePassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-battery-health-score;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class BatteryHealthScoreApiTest {
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();
    private static final String ADMIN_USERNAME = "score-admin";
    private static final String ADMIN_PASSWORD = "StrongScorePassword123!";
    private static final String USER_PASSWORD = "SyntheticScorePassword123!";
    private static final Set<String> BATTERY_RESPONSE_FIELDS = Set.of(
            "id", "pilots", "name", "cellCount", "capacity", "cRating", "chargeCRating",
            "maxDischargeCRating", "manufacturer", "batteryType", "cycles", "purchaseDate", "status",
            "weightGrams", "health");
    private static final Set<String> HEALTH_FIELDS = Set.of("score", "status", "trend");
    private static final Set<String> CHARGE_RESPONSE_FIELDS = Set.of(
            "id", "batteryId", "chargedAt", "capacityCharged", "cellVoltages", "cellResistances",
            "healthScore");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private BatteryRepository batteryRepository;
    @Autowired
    private ChargeRepository chargeRepository;
    @Autowired
    private PilotRepository pilotRepository;
    @Autowired
    private BatteryHealthBackfill backfill;

    @Test
    void recordsChargesTrendsBackdatedHistoryCarryForwardAndCapacityRecalculation() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD, "ADMIN");
        long pilotId = createPilot(admin, "Score Pilot");
        long batteryId = createBattery(admin, pilotId, "Score lifecycle pack", 2, "1000", "ACTIVE");

        JsonNode empty = getBattery(admin, batteryId);
        assertHealth(empty.path("health"), null, "UNKNOWN", "UNKNOWN");
        assertEquals(0, chargeRepository.findByBatteryId(batteryId,
                org.springframework.data.domain.Pageable.unpaged()).getTotalElements());

        JsonNode firstCharge = createCharge(admin, batteryId, """
                {"chargedAt":"2026-01-02T10:00:00Z","capacityCharged":800,
                 "cellVoltages":[3.50,3.50],"cellResistances":[20,20]}
                """);
        assertEquals(92, firstCharge.path("healthScore").intValue());
        JsonNode afterFirst = getBattery(admin, batteryId);
        assertHealth(afterFirst.path("health"), 92, "GOOD", "UNKNOWN");
        assertChargeHealth(batteryId, 0, 92, 1);
        assertBatterySummary(batteryId, 92, BatteryHealthStatus.GOOD, BatteryHealthTrend.UNKNOWN, 1);
        JsonNode healthEndpoint = MAPPER.readTree(mockMvc.perform(json(get("/api/battery-health"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode healthCharge = findBattery(healthEndpoint.path("batteries"), batteryId).path("charges").get(0);
        assertEquals(92, healthCharge.path("healthScore").intValue(),
                "battery health endpoint exposes the stored charge health score");

        JsonNode backdatedCharge = createCharge(admin, batteryId, """
                {"chargedAt":"2026-01-01T10:00:00Z","capacityCharged":500,
                 "cellVoltages":[3.50,3.50],"cellResistances":[20,20]}
                """);
        assertEquals(80, backdatedCharge.path("healthScore").intValue());
        JsonNode afterBackdated = getBattery(admin, batteryId);
        assertHealth(afterBackdated.path("health"), 92, "GOOD", "IMPROVING");
        assertBatterySummary(batteryId, 92, BatteryHealthStatus.GOOD, BatteryHealthTrend.IMPROVING, 1);
        List<Charge> history = orderedCharges(batteryId);
        assertEquals(List.of(80, 92), history.stream().map(Charge::getHealthScore).toList());
        assertEquals(List.of(1, 1), history.stream().map(Charge::getHealthAlgorithmVersion).toList());

        JsonNode thirdCharge = createCharge(admin, batteryId, """
                {"chargedAt":"2026-01-03T10:00:00Z","capacityCharged":500,
                 "cellVoltages":[3.50,3.50]}
                """);
        assertEquals(80, thirdCharge.path("healthScore").intValue(),
                "missing resistance carries forward the earlier resistance scores");
        JsonNode afterThird = getBattery(admin, batteryId);
        assertHealth(afterThird.path("health"), 80, "FAIR", "DECLINING");
        assertEquals(List.of(80, 92, 80),
                orderedCharges(batteryId).stream().map(Charge::getHealthScore).toList());

        mockMvc.perform(json(put("/api/batteries/{id}", batteryId), admin).content("""
                {"name":"Score lifecycle pack","cellCount":2,"capacity":2000}
                """)).andExpect(status().isOk());
        JsonNode afterCapacity = getBattery(admin, batteryId);
        assertHealth(afterCapacity.path("health"), 70, "FAIR", "DECLINING");
        assertEquals(List.of(70, 76, 70),
                orderedCharges(batteryId).stream().map(Charge::getHealthScore).toList());
        assertBatterySummary(batteryId, 70, BatteryHealthStatus.FAIR, BatteryHealthTrend.DECLINING, 1);
    }

    @Test
    void lowVoltageHalfCapacityChargeIsNotGoodAndMissingResistanceOmitsComponents() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD, "ADMIN");
        long pilotId = createPilot(admin, "Low voltage pilot");
        long batteryId = createBattery(admin, pilotId, "Low voltage pack", 2, "1000", "ACTIVE");
        JsonNode charge = createCharge(admin, batteryId, """
                {"chargedAt":"2026-01-02T10:00:00Z","capacityCharged":500,
                 "cellVoltages":[3.50,3.50]}
                """);
        assertEquals(67, charge.path("healthScore").intValue());
        JsonNode health = getBattery(admin, batteryId).path("health");
        assertHealth(health, 67, "FAIR", "UNKNOWN");
        assertEquals(3, health.size());
    }

    @Test
    void everyRoleReadsTheSameBatteryHealthValues() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD, "ADMIN");
        long pilotId = createPilot(admin, "Role health pilot");
        long batteryId = createBattery(admin, pilotId, "Role health pack", 2, "1000", "ACTIVE");
        createCharge(admin, batteryId, """
                {"chargedAt":"2026-01-02T10:00:00Z","capacityCharged":800,
                 "cellVoltages":[3.50,3.50],"cellResistances":[20,20]}
                """);
        Registered pilot = registerUser();
        Registered viewer = registerUser();
        setRole(admin, viewer.userId(), "VIEWER");
        String pilotToken = login(pilot.username(), USER_PASSWORD, "PILOT");
        String viewerToken = login(viewer.username(), USER_PASSWORD, "VIEWER");
        JsonNode adminHealth = findBattery(listBatteries(admin), batteryId).path("health");
        JsonNode pilotHealth = findBattery(listBatteries(pilotToken), batteryId).path("health");
        JsonNode viewerHealth = findBattery(listBatteries(viewerToken), batteryId).path("health");
        assertEquals(adminHealth, pilotHealth);
        assertEquals(adminHealth, viewerHealth);
        assertHealth(adminHealth, 92, "GOOD", "UNKNOWN");
    }

    @Test
    void backfillCalculatesLegacyAndOutdatedRowsAndIsIdempotent() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD, "ADMIN");
        long pilotId = createPilot(admin, "Legacy health pilot");
        Pilot pilot = pilotRepository.findById(pilotId).orElseThrow();
        Battery legacy = new Battery(pilot, "Legacy score pack", 2, new BigDecimal("1000"), null);
        legacy.updateHealth(null, null, null, 0);
        legacy = batteryRepository.saveAndFlush(legacy);
        assertEquals(0, legacy.getHealthAlgorithmVersion());
        assertNull(legacy.getHealthScore());
        assertNull(legacy.getHealthStatus());
        Charge legacyCharge = new Charge(legacy.getId(), Instant.parse("2026-02-01T10:00:00Z"),
                new BigDecimal("500"), List.of(new BigDecimal("3.50"), new BigDecimal("3.50")), null);
        legacyCharge = chargeRepository.saveAndFlush(legacyCharge);
        assertNull(legacyCharge.getHealthScore());
        assertNull(legacyCharge.getHealthAlgorithmVersion());

        Battery outdated = new Battery(pilot, "Outdated score pack", 2, new BigDecimal("1000"), null);
        outdated = batteryRepository.saveAndFlush(outdated);
        Charge outdatedCharge = new Charge(outdated.getId(), Instant.parse("2026-02-02T10:00:00Z"),
                new BigDecimal("800"), List.of(new BigDecimal("3.50"), new BigDecimal("3.50")),
                List.of(new BigDecimal("20"), new BigDecimal("20")));
        outdatedCharge.updateHealth(1, 0);
        outdatedCharge = chargeRepository.saveAndFlush(outdatedCharge);
        outdated.updateHealth(1, BatteryHealthStatus.POOR, BatteryHealthTrend.STABLE, 0);
        outdated = batteryRepository.saveAndFlush(outdated);

        Battery untouched = new Battery(pilot, "Untouched post-V7 pack", 2, new BigDecimal("1000"), null);
        untouched = batteryRepository.saveAndFlush(untouched);
        Charge untouchedCharge = new Charge(untouched.getId(), Instant.parse("2026-02-03T10:00:00Z"),
                new BigDecimal("500"), List.of(new BigDecimal("3.50"), new BigDecimal("3.50")), null);
        untouchedCharge = chargeRepository.saveAndFlush(untouchedCharge);

        ApplicationArguments startupArguments = Mockito.mock(ApplicationArguments.class);
        backfill.run(startupArguments);
        Charge reloadedLegacy = chargeRepository.findById(legacyCharge.getId()).orElseThrow();
        assertEquals(67, reloadedLegacy.getHealthScore());
        assertEquals(1, reloadedLegacy.getHealthAlgorithmVersion());
        Battery reloadedLegacyBattery = batteryRepository.findById(legacy.getId()).orElseThrow();
        assertEquals(67, reloadedLegacyBattery.getHealthScore());
        assertEquals(BatteryHealthStatus.FAIR, reloadedLegacyBattery.getHealthStatus());
        assertEquals(BatteryHealthTrend.UNKNOWN, reloadedLegacyBattery.getHealthTrend());
        assertEquals(1, reloadedLegacyBattery.getHealthAlgorithmVersion());
        Charge reloadedOutdatedCharge = chargeRepository.findById(outdatedCharge.getId()).orElseThrow();
        assertEquals(92, reloadedOutdatedCharge.getHealthScore());
        assertEquals(1, reloadedOutdatedCharge.getHealthAlgorithmVersion());
        Battery reloadedOutdated = batteryRepository.findById(outdated.getId()).orElseThrow();
        assertEquals(92, reloadedOutdated.getHealthScore());
        assertEquals(BatteryHealthStatus.GOOD, reloadedOutdated.getHealthStatus());
        assertEquals(BatteryHealthTrend.UNKNOWN, reloadedOutdated.getHealthTrend());
        assertEquals(1, reloadedOutdated.getHealthAlgorithmVersion());
        Battery reloadedUntouched = batteryRepository.findById(untouched.getId()).orElseThrow();
        assertNull(reloadedUntouched.getHealthScore());
        assertNull(reloadedUntouched.getHealthStatus());
        assertNull(reloadedUntouched.getHealthTrend());
        assertNull(reloadedUntouched.getHealthAlgorithmVersion());
        Charge reloadedUntouchedCharge = chargeRepository.findById(untouchedCharge.getId()).orElseThrow();
        assertNull(reloadedUntouchedCharge.getHealthScore());
        assertNull(reloadedUntouchedCharge.getHealthAlgorithmVersion());

        long legacyVersion = batteryRepository.findById(legacy.getId()).orElseThrow().getVersion();
        long legacyChargeVersion = chargeRepository.findById(legacyCharge.getId()).orElseThrow().getVersion();
        long outdatedVersion = batteryRepository.findById(outdated.getId()).orElseThrow().getVersion();
        long outdatedChargeVersion = chargeRepository.findById(outdatedCharge.getId()).orElseThrow().getVersion();
        long untouchedVersion = batteryRepository.findById(untouched.getId()).orElseThrow().getVersion();
        long untouchedChargeVersion = chargeRepository.findById(untouchedCharge.getId()).orElseThrow().getVersion();
        backfill.run(startupArguments);
        assertEquals(legacyVersion, batteryRepository.findById(legacy.getId()).orElseThrow().getVersion());
        assertEquals(legacyChargeVersion,
                chargeRepository.findById(legacyCharge.getId()).orElseThrow().getVersion());
        assertEquals(outdatedVersion, batteryRepository.findById(outdated.getId()).orElseThrow().getVersion());
        assertEquals(outdatedChargeVersion,
                chargeRepository.findById(outdatedCharge.getId()).orElseThrow().getVersion());
        assertEquals(untouchedVersion, batteryRepository.findById(untouched.getId()).orElseThrow().getVersion());
        assertEquals(untouchedChargeVersion,
                chargeRepository.findById(untouchedCharge.getId()).orElseThrow().getVersion());
        assertEquals(67, chargeRepository.findById(legacyCharge.getId()).orElseThrow().getHealthScore());
        assertEquals(92, chargeRepository.findById(outdatedCharge.getId()).orElseThrow().getHealthScore());
        assertNull(chargeRepository.findById(untouchedCharge.getId()).orElseThrow().getHealthScore());
        assertNull(batteryRepository.findById(untouched.getId()).orElseThrow().getHealthAlgorithmVersion());
    }

    @Test
    void documentsExactHealthContractAndSerializesExplicitNulls() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD, "ADMIN");
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode root = MAPPER.readTree(document);
        JsonNode schemas = root.path("components").path("schemas");
        JsonNode batterySchema = schemas.path("BatteryResponse");
        assertTrue(textSet(batterySchema.path("required")).contains("health"));
        JsonNode healthProperty = batterySchema.path("properties").path("health");
        assertEquals("#/components/schemas/BatteryHealthSummaryResponse", healthProperty.path("$ref").asText());
        assertFalse(healthProperty.path("type").isArray());
        assertFalse(healthProperty.has("nullable"));

        JsonNode summarySchema = schemas.path("BatteryHealthSummaryResponse");
        assertEquals(HEALTH_FIELDS, fieldNames(summarySchema.path("properties")));
        assertEquals(HEALTH_FIELDS, textSet(summarySchema.path("required")));
        JsonNode score = summarySchema.path("properties").path("score");
        assertEquals(List.of("integer", "null"), textValues(score.path("type")));
        assertEquals("int32", score.path("format").asText());
        assertEquals(0, score.path("minimum").intValue());
        assertEquals(100, score.path("maximum").intValue());
        JsonNode status = summarySchema.path("properties").path("status");
        assertEquals(Set.of("GOOD", "FAIR", "POOR", "UNKNOWN"), textSet(status.path("enum")));
        assertFalse(textValues(status.path("type")).contains("null"));
        JsonNode trend = summarySchema.path("properties").path("trend");
        assertEquals(Set.of("IMPROVING", "STABLE", "DECLINING", "UNKNOWN"), textSet(trend.path("enum")));
        assertFalse(textValues(trend.path("type")).contains("null"));

        JsonNode chargeSchema = schemas.path("ChargeResponse");
        assertTrue(textSet(chargeSchema.path("required")).contains("healthScore"));
        JsonNode healthScore = chargeSchema.path("properties").path("healthScore");
        assertEquals(List.of("integer", "null"), textValues(healthScore.path("type")));
        assertEquals("int32", healthScore.path("format").asText());
        assertEquals(0, healthScore.path("minimum").intValue());
        assertEquals(100, healthScore.path("maximum").intValue());

        long pilotId = createPilot(admin, "Null health pilot");
        String created = mockMvc.perform(json(post("/api/batteries"), admin).content("""
                {"pilotId":%d,"name":"Null health pack","cellCount":2,"capacity":1000}
                """.formatted(pilotId))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode createdBattery = MAPPER.readTree(created);
        assertEquals(BATTERY_RESPONSE_FIELDS, fieldNames(createdBattery));
        assertEquals(HEALTH_FIELDS, fieldNames(createdBattery.path("health")));
        assertTrue(createdBattery.path("health").has("score"));
        assertTrue(createdBattery.path("health").path("score").isNull());
        long batteryId = createdBattery.path("id").longValue();
        Battery stored = batteryRepository.findById(batteryId).orElseThrow();
        chargeRepository.saveAndFlush(new Charge(stored.getId(), Instant.parse("2026-03-01T10:00:00Z"),
                new BigDecimal("500"), List.of(new BigDecimal("3.50"), new BigDecimal("3.50")), null));
        String charges = mockMvc.perform(json(get("/api/batteries/{id}/charges", batteryId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode charge = MAPPER.readTree(charges).path("content").get(0);
        assertEquals(CHARGE_RESPONSE_FIELDS, fieldNames(charge));
        assertTrue(charge.has("healthScore"));
        assertTrue(charge.path("healthScore").isNull());
    }

    private JsonNode listBatteries(String token) throws Exception {
        return MAPPER.readTree(mockMvc.perform(json(get("/api/batteries?size=100"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("content");
    }

    private JsonNode getBattery(String token, long batteryId) throws Exception {
        return MAPPER.readTree(mockMvc.perform(json(get("/api/batteries/{id}", batteryId), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode findBattery(JsonNode batteries, long batteryId) {
        for (JsonNode battery : batteries) {
            if (battery.path("id").longValue() == batteryId) {
                return battery;
            }
        }
        throw new AssertionError("Missing battery " + batteryId);
    }

    private List<Charge> orderedCharges(long batteryId) {
        return chargeRepository.findByBatteryId(batteryId,
                        org.springframework.data.domain.Pageable.unpaged()).getContent().stream()
                .sorted(java.util.Comparator.comparing(Charge::getChargedAt)
                        .thenComparing(Charge::getId))
                .toList();
    }

    private void assertBatterySummary(long batteryId, int score, BatteryHealthStatus status,
            BatteryHealthTrend trend, int version) {
        Battery battery = batteryRepository.findById(batteryId).orElseThrow();
        assertEquals(score, battery.getHealthScore());
        assertEquals(status, battery.getHealthStatus());
        assertEquals(trend, battery.getHealthTrend());
        assertEquals(version, battery.getHealthAlgorithmVersion());
    }

    private void assertChargeHealth(long batteryId, int index, int score, int version) {
        Charge charge = orderedCharges(batteryId).get(index);
        assertEquals(score, charge.getHealthScore());
        assertEquals(version, charge.getHealthAlgorithmVersion());
    }

    private void assertHealth(JsonNode health, Integer score, String status, String trend) {
        assertEquals(HEALTH_FIELDS, fieldNames(health));
        assertTrue(health.has("score"));
        if (score == null) {
            assertTrue(health.path("score").isNull(), "score must be explicit null");
        } else {
            assertTrue(health.path("score").isIntegralNumber());
            assertEquals(score.intValue(), health.path("score").intValue());
        }
        assertTrue(health.path("status").isTextual());
        assertEquals(status, health.path("status").textValue());
        assertTrue(health.path("trend").isTextual());
        assertEquals(trend, health.path("trend").textValue());
    }

    private Set<String> fieldNames(JsonNode node) {
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private Set<String> textSet(JsonNode node) {
        assertTrue(node.isArray(), "expected JSON array");
        Set<String> values = new HashSet<>();
        for (JsonNode item : node) {
            assertTrue(item.isTextual(), "expected text entry");
            values.add(item.textValue());
        }
        return values;
    }

    private List<String> textValues(JsonNode node) {
        if (node.isTextual()) {
            return List.of(node.textValue());
        }
        assertTrue(node.isArray(), "expected text or array");
        List<String> values = new ArrayList<>();
        for (JsonNode item : node) {
            values.add(item.asText());
        }
        return values;
    }

    private long createPilot(String token, String name) throws Exception {
        String response = mockMvc.perform(json(post("/api/pilots"), token)
                        .content("{\"name\":\"" + name + "\",\"description\":null,\"registration\":null}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createBattery(String token, long pilotId, String name, int cellCount, String capacity,
            String status) throws Exception {
        String response = mockMvc.perform(json(post("/api/batteries"), token)
                        .content("{\"pilotId\":" + pilotId + ",\"name\":\"" + name
                                + "\",\"cellCount\":" + cellCount + ",\"capacity\":" + capacity + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertEquals("ACTIVE", status);
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private JsonNode createCharge(String token, long batteryId, String body) throws Exception {
        String response = mockMvc.perform(json(post("/api/batteries/{id}/charges", batteryId), token)
                        .content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response);
    }

    private void setRole(String admin, long userId, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), admin)
                        .content("{\"role\":\"" + role + "\"}"))
                .andExpect(status().isOk());
    }

    private Registered registerUser() throws Exception {
        String username = "score" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + username + "\",\"username\":\"" + username
                                + "\",\"email\":\"synthetic-" + username
                                + "@example.org\",\"password\":\"" + USER_PASSWORD + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Registered(username, ((Number) JsonPath.read(response, "$.userId")).longValue());
    }

    private String login(String username, String password, String expectedRole) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(expectedRole, JsonPath.read(response, "$.role"));
        return JsonPath.read(response, "$.token");
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private record Registered(String username, Long userId) {
    }
}
