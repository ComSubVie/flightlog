package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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
        "flightlog.bootstrap-admin.username=health-admin",
        "flightlog.bootstrap-admin.password=StrongHealthPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-battery-health;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class BatteryHealthApiTest {
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();
    private static final String ADMIN_USERNAME = "health-admin";
    private static final String ADMIN_PASSWORD = "StrongHealthPassword123!";
    private static final String USER_PASSWORD = "SyntheticHealthPassword123!";
    private static final Set<String> BATTERY_FIELDS = Set.of(
            "id", "name", "cellCount", "capacity", "cycles", "status", "pilots", "charges");
    private static final Set<String> CHARGE_FIELDS = Set.of(
            "id", "batteryId", "chargedAt", "capacityCharged", "cellVoltages", "cellResistances",
            "healthScore");
    private static final Set<String> PILOT_FIELDS = Set.of("id", "name");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsCompleteOrderedHealthInventoryForEveryAuthenticatedRole() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD, "ADMIN");
        Registered pilotAccount = registerUser();
        Registered viewerAccount = registerUser();
        setRole(admin, viewerAccount.userId(), "VIEWER");
        String pilot = login(pilotAccount.username(), USER_PASSWORD, "PILOT");
        String viewer = login(viewerAccount.username(), USER_PASSWORD, "VIEWER");
        long pilotA = createPilot(admin, "Health Pilot Alpha");
        long pilotB = createPilot(admin, "Health Pilot Beta");

        long specialA = createBattery(admin, pilotA, "Health special alpha", 3, "2200.50", "null");
        addPilot(admin, specialA, pilotB);
        long firstCharge = createCharge(admin, specialA, """
                {"chargedAt":"2026-01-03T10:00:00Z","capacityCharged":1800.25,
                 "cellVoltages":[3.850,3.720,3.660],
                 "cellResistances":[12.345,9.876,10.500]}
                """);
        long tiedChargeFirst = createCharge(admin, specialA, """
                {"chargedAt":"2026-01-01T10:00:00Z","capacityCharged":1000.00,
                 "cellVoltages":[3.700,3.710,3.690]}
                """);
        long tiedChargeSecond = createCharge(admin, specialA, """
                {"chargedAt":"2026-01-01T10:00:00Z","capacityCharged":1200.50,
                 "cellVoltages":[3.710,3.700,3.680],
                 "cellResistances":[11.000,9.500,10.000]}
                """);

        long emptyRetired = createBattery(admin, pilotB, "Health retired empty", 2, "999.99", "0");
        retire(admin, emptyRetired);
        long chargedRetired = createBattery(admin, pilotA, "Health retired charged", 2, "1800.00", "3");
        long retiredCharge = createCharge(admin, chargedRetired, """
                {"chargedAt":"2025-12-31T23:59:59Z","capacityCharged":900.10,
                 "cellVoltages":[3.600,3.650]}
                """);
        retire(admin, chargedRetired);

        long bulkChargeBattery = -1;
        for (int index = 0; index < 100; index++) {
            long batteryId = createBattery(admin, index % 2 == 0 ? pilotA : pilotB,
                    String.format("Health bulk %03d", index), 2, "1500.00", Integer.toString(index));
            if (index == 0) {
                bulkChargeBattery = batteryId;
            }
            if (index == 50) {
                retire(admin, batteryId);
            }
        }
        for (int index = 0; index < 101; index++) {
            String instant = Instant.parse("2026-02-01T00:00:00Z").plusSeconds(index).toString();
            createCharge(admin, bulkChargeBattery, """
                    {"chargedAt":"%s","capacityCharged":500.00,
                     "cellVoltages":[3.800,3.810]}
                    """.formatted(instant));
        }

        mockMvc.perform(get("/api/battery-health"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.timestamp").isString())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.fieldErrors").isMap());

        String adminBody = healthBody(admin);
        JsonNode adminRoot = MAPPER.readTree(adminBody);
        assertEquals(Set.of("batteries"), fieldNames(adminRoot), "BatteryHealthResponse properties");
        JsonNode batteries = adminRoot.get("batteries");
        assertNotNull(batteries);
        assertTrue(batteries.isArray(), "batteries must be an array");
        assertEquals(103, batteries.size(), "complete battery inventory crosses the page size");
        List<Long> batteryIds = new ArrayList<>();
        long totalCharges = 0;
        for (JsonNode battery : batteries) {
            assertEquals(BATTERY_FIELDS, fieldNames(battery), "BatteryHealthBatteryResponse properties");
            assertTrue(battery.get("id").isIntegralNumber(), "battery id is an integer");
            batteryIds.add(battery.get("id").longValue());
            assertTrue(battery.get("name").isTextual(), "battery name is text");
            assertTrue(battery.get("cellCount").isIntegralNumber(), "cell count is an integer");
            assertPositiveDecimal(battery.get("capacity"), "battery " + battery.get("id") + " capacity");
            assertTrue(battery.has("cycles"), "cycles is emitted");
            assertTrue(battery.get("cycles").isNull() || battery.get("cycles").isIntegralNumber(),
                    "cycles is null or integer");
            assertTrue(battery.get("status").isTextual(), "status is text");
            assertTrue(battery.has("pilots") && battery.get("pilots").isArray(), "pilots array is present");
            List<Long> pilotIds = new ArrayList<>();
            for (JsonNode pilotNode : battery.get("pilots")) {
                assertEquals(PILOT_FIELDS, fieldNames(pilotNode), "BatteryPilotResponse properties");
                assertTrue(pilotNode.get("id").isIntegralNumber(), "pilot id is integer");
                assertTrue(pilotNode.get("name").isTextual(), "pilot name is text");
                pilotIds.add(pilotNode.get("id").longValue());
            }
            assertEquals(pilotIds.stream().sorted().toList(), pilotIds, "pilots sorted by id");
            assertTrue(battery.has("charges") && battery.get("charges").isArray(), "charges array is present");
            Instant previousInstant = null;
            Long previousId = null;
            for (JsonNode charge : battery.get("charges")) {
                totalCharges++;
                assertEquals(CHARGE_FIELDS, fieldNames(charge), "ChargeResponse properties");
                assertTrue(charge.get("id").isIntegralNumber(), "charge id is integer");
                assertEquals(battery.get("id").longValue(), charge.get("batteryId").longValue(),
                        "charge belongs to its battery");
                assertTrue(charge.get("chargedAt").isTextual(), "chargedAt is text");
                assertTrue(charge.get("capacityCharged").isNumber(), "capacityCharged is a number");
                assertTrue(charge.get("cellVoltages").isArray(), "cellVoltages is an array");
                assertTrue(charge.has("cellResistances"), "cellResistances is emitted");
                assertTrue(charge.get("cellResistances").isNull() || charge.get("cellResistances").isArray(),
                        "cellResistances is null or an array");
                assertTrue(charge.has("healthScore"), "healthScore is emitted");
                assertTrue(charge.get("healthScore").isIntegralNumber(), "calculated charge has an integer score");
                assertTrue(charge.get("healthScore").intValue() >= 0 && charge.get("healthScore").intValue() <= 100,
                        "charge healthScore is in range");
                if (charge.get("cellResistances").isArray()) {
                    assertTrue(charge.get("cellResistances").size() > 0,
                            "missing resistance is null, never an empty array");
                }
                Instant instant = Instant.parse(charge.get("chargedAt").textValue());
                long chargeId = charge.get("id").longValue();
                if (previousInstant != null) {
                    assertTrue(instant.isAfter(previousInstant)
                                    || (instant.equals(previousInstant) && chargeId > previousId),
                            "charges ordered by chargedAt then id");
                }
                previousInstant = instant;
                previousId = chargeId;
            }
        }
        assertEquals(105, totalCharges, "complete charge inventory crosses the page size");
        assertEquals(batteryIds.stream().sorted().toList(), batteryIds, "batteries ordered by id ascending");
        assertEquals(new HashSet<>(batteryIds).size(), batteryIds.size(), "battery ids are unique");

        JsonNode special = findBattery(batteries, specialA);
        assertEquals("Health special alpha", special.get("name").textValue());
        assertEquals(3, special.get("cellCount").intValue());
        assertDecimalEquals(special.get("capacity"), "2200.50", "special capacity");
        assertTrue(special.get("cycles").isNull(), "unknown cycles is explicit JSON null");
        assertEquals("ACTIVE", special.get("status").textValue());
        assertEquals(List.of(pilotA, pilotB), longValues(special.get("pilots"), "id"));
        assertEquals(List.of("Health Pilot Alpha", "Health Pilot Beta"), textValues(special.get("pilots"), "name"));
        JsonNode specialCharges = special.get("charges");
        assertEquals(List.of(tiedChargeFirst, tiedChargeSecond, firstCharge),
                longValues(specialCharges, "id"), "charge order uses chargedAt then id");
        JsonNode firstOrdered = specialCharges.get(0);
        assertTrue(firstOrdered.get("cellResistances").isNull(), "missing resistance is explicit null");
        assertDecimalEquals(firstOrdered.get("capacityCharged"), "1000.00", "first charged capacity");
        assertDecimalArray(firstOrdered.get("cellVoltages"), List.of("3.700", "3.710", "3.690"));
        JsonNode secondOrdered = specialCharges.get(1);
        assertDecimalEquals(secondOrdered.get("capacityCharged"), "1200.50", "second charged capacity");
        assertDecimalArray(secondOrdered.get("cellVoltages"), List.of("3.710", "3.700", "3.680"));
        assertDecimalArray(secondOrdered.get("cellResistances"), List.of("11.000", "9.500", "10.000"));
        JsonNode lastOrdered = specialCharges.get(2);
        assertDecimalEquals(lastOrdered.get("capacityCharged"), "1800.25", "last charged capacity");
        assertDecimalArray(lastOrdered.get("cellVoltages"), List.of("3.850", "3.720", "3.660"));
        assertDecimalArray(lastOrdered.get("cellResistances"), List.of("12.345", "9.876", "10.500"));

        JsonNode empty = findBattery(batteries, emptyRetired);
        assertEquals("RETIRED", empty.get("status").textValue());
        assertTrue(empty.get("cycles").isIntegralNumber(), "known cycles is an integer");
        assertEquals(0, empty.get("cycles").intValue(), "uncharged known battery keeps its seeded cycles");
        assertTrue(empty.get("charges").isArray() && empty.get("charges").size() == 0,
                "battery with no charges emits an empty array");
        JsonNode chargedRetiredNode = findBattery(batteries, chargedRetired);
        assertEquals("RETIRED", chargedRetiredNode.get("status").textValue());
        assertTrue(chargedRetiredNode.get("cycles").isIntegralNumber(), "known cycles is an integer");
        assertEquals(4, chargedRetiredNode.get("cycles").intValue(),
                "known battery cycles increment with its recorded charge");
        assertEquals(List.of(retiredCharge), longValues(chargedRetiredNode.get("charges"), "id"));
        assertTrue(chargedRetiredNode.get("charges").get(0).get("cellResistances").isNull(),
                "recorded charge without resistance emits null");
        JsonNode bulkCharged = findBattery(batteries, bulkChargeBattery);
        assertTrue(bulkCharged.get("cycles").isIntegralNumber(), "known cycles is an integer");
        assertEquals(101, bulkCharged.get("cycles").intValue(),
                "known battery cycles reflect all recorded charges");

        assertEquals(adminRoot, MAPPER.readTree(healthBody(pilot)), "PILOT receives the same complete inventory");
        assertEquals(adminRoot, MAPPER.readTree(healthBody(viewer)), "VIEWER receives the same complete inventory");
    }

    @Test
    void documentsBatteryHealthOperationAndExactResponseSchemas() throws Exception {
        String document = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode root = MAPPER.readTree(document);
        JsonNode operation = root.at("/paths/~1api~1battery-health/get");
        assertFalse(operation.isMissingNode(), "GET /api/battery-health is documented");
        assertTrue(operation.path("parameters").isMissingNode() || operation.path("parameters").isEmpty(),
                "GET /api/battery-health has no query parameters");
        JsonNode security = operation.path("security");
        assertTrue(security.isArray() && security.size() > 0, "bearer security is documented");
        boolean bearer = false;
        for (JsonNode requirement : security) {
            if (requirement.isObject() && requirement.has("bearerAuth")) {
                bearer = true;
            }
        }
        assertTrue(bearer, "GET /api/battery-health requires bearer authentication");
        JsonNode responses = operation.path("responses");
        assertEquals(Set.of("200", "400", "401"), fieldNames(responses), "documented response statuses");
        assertEquals("#/components/schemas/BatteryHealthResponse",
                responses.at("/200/content/application~1json/schema/$ref").asText());
        assertFalse(responses.has("403"), "GET /api/battery-health documents no 403 response");
        for (String status : List.of("400", "401")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    responses.at("/" + status + "/content/application~1json/schema/$ref").asText(),
                    status + " error schema");
        }

        JsonNode responseSchema = root.at("/components/schemas/BatteryHealthResponse");
        assertEquals(Set.of("batteries"), fieldNames(responseSchema.path("properties")));
        assertEquals(Set.of("batteries"), textSet(responseSchema.path("required")));
        assertEquals(Set.of(), nullableFields(responseSchema));
        JsonNode batteriesSchema = responseSchema.path("properties").path("batteries");
        assertEquals("array", batteriesSchema.path("type").asText());
        assertEquals("#/components/schemas/BatteryHealthBatteryResponse",
                batteriesSchema.path("items").path("$ref").asText());
        assertFalse(batteriesSchema.path("type").isArray(), "batteries is non-null");

        JsonNode batterySchema = root.at("/components/schemas/BatteryHealthBatteryResponse");
        assertEquals(BATTERY_FIELDS, fieldNames(batterySchema.path("properties")));
        assertEquals(BATTERY_FIELDS, textSet(batterySchema.path("required")));
        assertEquals(Set.of("cycles"), nullableFields(batterySchema));
        assertEquals("integer", batterySchema.at("/properties/id/type").asText());
        assertEquals("int64", batterySchema.at("/properties/id/format").asText());
        assertEquals("integer", batterySchema.at("/properties/cellCount/type").asText());
        assertEquals("int32", batterySchema.at("/properties/cellCount/format").asText());
        assertEquals(1, batterySchema.at("/properties/cellCount/minimum").intValue());
        assertEquals(2147483647L, batterySchema.at("/properties/cellCount/maximum").longValue());
        assertEquals("number", batterySchema.at("/properties/capacity/type").asText());
        assertTrue(batterySchema.at("/properties/capacity/minimum").decimalValue()
                .compareTo(BigDecimal.ZERO) > 0, "capacity documents a positive minimum");
        assertEquals(List.of("integer", "null"), textValues(batterySchema.at("/properties/cycles/type")));
        assertEquals("int32", batterySchema.at("/properties/cycles/format").asText());
        assertEquals(0, batterySchema.at("/properties/cycles/minimum").intValue());
        assertEquals(2147483647L, batterySchema.at("/properties/cycles/maximum").longValue());
        assertTrue(textValues(batterySchema.at("/properties/status/enum")).containsAll(List.of("ACTIVE", "RETIRED")),
                "status enumerates battery statuses");
        JsonNode pilotsSchema = batterySchema.path("properties").path("pilots");
        assertEquals("array", pilotsSchema.path("type").asText());
        assertEquals("#/components/schemas/BatteryPilotResponse", pilotsSchema.path("items").path("$ref").asText());
        assertFalse(pilotsSchema.path("type").isArray(), "pilots is non-null");
        JsonNode chargesSchema = batterySchema.path("properties").path("charges");
        assertEquals("array", chargesSchema.path("type").asText());
        assertEquals("#/components/schemas/ChargeResponse", chargesSchema.path("items").path("$ref").asText());
        assertFalse(chargesSchema.path("type").isArray(), "charges is non-null");

        JsonNode chargeSchema = root.at("/components/schemas/ChargeResponse");
        assertTrue(textSet(chargeSchema.path("required")).contains("healthScore"),
                "ChargeResponse requires healthScore");
        JsonNode healthScore = chargeSchema.path("properties").path("healthScore");
        assertEquals(List.of("integer", "null"), textValues(healthScore.path("type")));
        assertEquals("int32", healthScore.path("format").asText());
        assertEquals(0, healthScore.path("minimum").intValue());
        assertEquals(100, healthScore.path("maximum").intValue());
    }

    private String healthBody(String token) throws Exception {
        return mockMvc.perform(json(get("/api/battery-health"), token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsString();
    }

    private JsonNode findBattery(JsonNode batteries, long batteryId) {
        for (JsonNode battery : batteries) {
            if (battery.get("id").longValue() == batteryId) {
                return battery;
            }
        }
        throw new AssertionError("Missing battery " + batteryId);
    }

    private void assertPositiveDecimal(JsonNode node, String label) {
        assertNotNull(node, label);
        assertTrue(node.isNumber(), label + " must be a JSON number");
        assertTrue(node.decimalValue().compareTo(BigDecimal.ZERO) > 0,
                label + " must be a positive decimal value");
    }

    private void assertDecimalEquals(JsonNode node, String expected, String label) {
        assertNotNull(node, label);
        assertTrue(node.isNumber(), label + " must be a JSON number");
        assertEquals(0, node.decimalValue().compareTo(new BigDecimal(expected)),
                label + " expected " + expected + " got " + node);
    }

    private void assertDecimalArray(JsonNode array, List<String> expected) {
        assertTrue(array.isArray(), "decimal array");
        assertEquals(expected.size(), array.size(), "decimal array length");
        for (int index = 0; index < expected.size(); index++) {
            JsonNode value = array.get(index);
            assertTrue(value.isNumber(), "decimal array entry");
            assertEquals(0, value.decimalValue().compareTo(new BigDecimal(expected.get(index))),
                    "decimal array entry " + index + " expected " + expected.get(index) + " got " + value);
        }
    }

    private Set<String> fieldNames(JsonNode node) {
        assertNotNull(node);
        assertTrue(node.isObject(), "expected JSON object");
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

    private List<String> textValues(JsonNode array) {
        assertTrue(array.isArray(), "expected array");
        List<String> values = new ArrayList<>();
        for (JsonNode item : array) {
            assertTrue(item.isTextual(), "expected text value");
            values.add(item.textValue());
        }
        return values;
    }

    private List<String> textValues(JsonNode array, String field) {
        assertTrue(array.isArray(), "expected array");
        List<String> values = new ArrayList<>();
        for (JsonNode item : array) {
            values.add(item.path(field).textValue());
        }
        return values;
    }

    private List<Long> longValues(JsonNode array, String field) {
        assertTrue(array.isArray(), "expected array");
        List<Long> values = new ArrayList<>();
        for (JsonNode item : array) {
            values.add(item.path(field).longValue());
        }
        return values;
    }

    private Set<String> nullableFields(JsonNode objectSchema) {
        Set<String> nullable = new HashSet<>();
        JsonNode properties = objectSchema.path("properties");
        properties.fieldNames().forEachRemaining(name -> {
            JsonNode type = properties.path(name).path("type");
            if (type.isArray() && textValues(type).contains("null")) {
                nullable.add(name);
            }
        });
        return nullable;
    }

    private long createPilot(String token, String name) throws Exception {
        String response = mockMvc.perform(json(post("/api/pilots"), token)
                        .content("{\"name\":\"" + name + "\",\"description\":null,\"registration\":null}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private long createBattery(String token, long pilotId, String name, int cellCount,
            String capacity, String cycles) throws Exception {
        String response = mockMvc.perform(json(post("/api/batteries"), token)
                        .content("{\"pilotId\":" + pilotId + ",\"name\":\"" + name
                                + "\",\"cellCount\":" + cellCount + ",\"capacity\":" + capacity
                                + ",\"cRating\":20,\"cycles\":" + cycles + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private long createCharge(String token, long batteryId, String body) throws Exception {
        String response = mockMvc.perform(json(post("/api/batteries/{id}/charges", batteryId), token)
                        .content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private void addPilot(String token, long batteryId, long pilotId) throws Exception {
        mockMvc.perform(json(post("/api/batteries/{id}/pilots", batteryId), token)
                        .content("{\"pilotId\":" + pilotId + "}"))
                .andExpect(status().isOk());
    }

    private void retire(String token, long batteryId) throws Exception {
        mockMvc.perform(json(post("/api/batteries/{id}/retire", batteryId), token))
                .andExpect(status().isNoContent());
    }

    private void setRole(String admin, long userId, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), admin)
                        .content("{\"role\":\"" + role + "\"}"))
                .andExpect(status().isOk());
    }

    private Registered registerUser() throws Exception {
        String username = "health" + UUID.randomUUID().toString().replace("-", "");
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

    private long id(String response) {
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private record Registered(String username, Long userId) {
    }
}
