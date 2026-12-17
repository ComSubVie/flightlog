package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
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
        "spring.datasource.url=jdbc:h2:mem:flightlog-battery-sharing;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class BatteryPilotSharingApiTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void batteryRoutesReturnSortedCompletePilotAssociationsAndAdminAssociationLifecycle() throws Exception {
        String admin = loginAdmin();
        long pilotFirst = createPilot(admin, "Zulu Pilot");
        long pilotSecond = createPilot(admin, "Alpha Pilot");
        long pilotThird = createPilot(admin, "Third Pilot");
        String createdResponse = mockMvc.perform(json(post("/api/batteries"), admin)
                        .content("{\"pilotId\":" + pilotFirst + ",\"name\":\"Shared lifecycle pack\","
                                + "\"cellCount\":2,\"capacity\":2000,\"cRating\":20,"
                                + "\"purchaseDate\":\"2025-01-01\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long batteryId = id(createdResponse);
        assertBatteryIdAndPilots(createdResponse, batteryId, Map.of(pilotFirst, "Zulu Pilot"));
        String created = getBattery(admin, batteryId);
        assertBatteryIdAndPilots(created, batteryId, Map.of(pilotFirst, "Zulu Pilot"));
        assertBatteryIdAndPilots(getBattery(admin, batteryId), batteryId, Map.of(pilotFirst, "Zulu Pilot"));
        String page = mockMvc.perform(json(get("/api/batteries?page=0&size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> rows = JsonPath.read(page, "$.content[?(@.id==" + batteryId + ")]");
        assertEquals(1, rows.size());
        assertBatteryIdAndPilots(JsonPath.parse(rows.getFirst()).jsonString(), batteryId,
                Map.of(pilotFirst, "Zulu Pilot"));
        List<String> auditAfterCreate = auditActions(admin, batteryId);
        assertEquals(List.of("BATTERY_CREATED"), auditAfterCreate);
        assertEquals(1, batteryAssociationCount(batteryId));

        String added = mockMvc.perform(json(post("/api/batteries/{id}/pilots", batteryId), admin)
                        .content("{\"pilotId\":" + pilotSecond + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(batteryId))
                .andExpect(jsonPath("$.pilots[0].id").value(pilotFirst))
                .andExpect(jsonPath("$.pilots[0].name").value("Zulu Pilot"))
                .andExpect(jsonPath("$.pilots[1].id").value(pilotSecond))
                .andExpect(jsonPath("$.pilots[1].name").value("Alpha Pilot"))
                .andReturn().getResponse().getContentAsString();
        assertBatteryIdAndPilots(added, batteryId,
                Map.of(pilotFirst, "Zulu Pilot", pilotSecond, "Alpha Pilot"));
        List<String> auditAfterAdd = auditActions(admin, batteryId);
        assertEquals(List.of("BATTERY_CREATED", "BATTERY_PILOT_ADDED"), auditAfterAdd);
        assertEquals(2, batteryAssociationCount(batteryId));

        String repeated = mockMvc.perform(json(post("/api/batteries/{id}/pilots", batteryId), admin)
                        .content("{\"pilotId\":" + pilotSecond + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertBatteryIdAndPilots(repeated, batteryId,
                Map.of(pilotFirst, "Zulu Pilot", pilotSecond, "Alpha Pilot"));
        assertEquals(2, batteryAssociationCount(batteryId));
        assertEquals(auditAfterAdd, auditActions(admin, batteryId),
                "Repeated additions must not create duplicate associations or audit events");

        String updated = mockMvc.perform(json(put("/api/batteries/{id}", batteryId), admin)
                        .content("""
                                {"pilotId":%d,"name":"Updated shared pack","cellCount":2,"capacity":2200,
                                 "cRating":30,"purchaseDate":"2025-02-01","cycles":4}
                                """.formatted(pilotThird)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated shared pack"))
                .andExpect(jsonPath("$.cycles").value(4))
                .andReturn().getResponse().getContentAsString();
        assertBatteryIdAndPilots(updated, batteryId,
                Map.of(pilotFirst, "Zulu Pilot", pilotSecond, "Alpha Pilot"));
        assertTrue(auditActions(admin, batteryId).contains("BATTERY_UPDATED"));

        String removedOne = mockMvc.perform(json(delete("/api/batteries/{id}/pilots/{pilotId}", batteryId, pilotFirst), admin))
                .andExpect(status().isNoContent()).andReturn().getResponse().getContentAsString();
        assertEquals("", removedOne);
        assertBatteryIdAndPilots(getBattery(admin, batteryId), batteryId,
                Map.of(pilotSecond, "Alpha Pilot"));
        assertEquals(1, batteryAssociationCount(batteryId));
        List<String> auditAfterRemove = auditActions(admin, batteryId);
        assertEquals(1, auditAfterRemove.stream().filter("BATTERY_PILOT_REMOVED"::equals).count());

        mockMvc.perform(json(delete("/api/batteries/{id}/pilots/{pilotId}", batteryId, pilotSecond), admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"));

        assertAssociationError(admin, post("/api/batteries/{id}/pilots", Long.MAX_VALUE), pilotSecond, 404,
                "battery");
        assertAssociationError(admin, post("/api/batteries/{id}/pilots", batteryId), Long.MAX_VALUE, 404,
                "pilot");
        mockMvc.perform(json(post("/api/batteries/{id}/pilots", batteryId), admin).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.fieldErrors").exists());
        mockMvc.perform(json(post("/api/batteries/{id}/pilots", batteryId), admin)
                        .content("{\"pilotId\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mockMvc.perform(json(post("/api/batteries/{id}/pilots", batteryId), admin)
                        .content("{\"pilotId\":\"not-a-number\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mockMvc.perform(json(delete("/api/batteries/{id}/pilots/{pilotId}", Long.MAX_VALUE, pilotSecond), admin))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"));
        mockMvc.perform(json(delete("/api/batteries/{id}/pilots/{pilotId}", batteryId, pilotThird), admin))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
        mockMvc.perform(json(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/batteries/{id}/pilots/{pilotId}", batteryId, "not-a-number"), admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.fieldErrors").isMap());
    }

    @Test
    void associationEndpointsEnforceStandardUnauthorizedForbiddenAndValidationShapes() throws Exception {
        String admin = loginAdmin();
        long pilotA = createPilot(admin, "Auth Pilot A");
        long pilotB = createPilot(admin, "Auth Pilot B");
        Registered manager = registerUser();
        assignManager(admin, pilotA, manager.userId());
        long batteryId = createBattery(admin, pilotA, "Auth battery");

        for (String token : List.of(manager.token(), viewerToken(admin))) {
            mockMvc.perform(json(post("/api/batteries/{id}/pilots", batteryId), token)
                            .content("{\"pilotId\":" + pilotB + "}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.error").value("Forbidden"))
                    .andExpect(jsonPath("$.message").isString())
                    .andExpect(jsonPath("$.fieldErrors").exists());
            mockMvc.perform(json(delete("/api/batteries/{id}/pilots/{pilotId}", batteryId, pilotA), token))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.error").value("Forbidden"))
                    .andExpect(jsonPath("$.message").isString())
                    .andExpect(jsonPath("$.fieldErrors").exists());
        }
        for (MockHttpServletRequestBuilder request : List.of(
                post("/api/batteries/{id}/pilots", batteryId),
                delete("/api/batteries/{id}/pilots/{pilotId}", batteryId, pilotA))) {
            mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON)
                            .content("{\"pilotId\":" + pilotB + "}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.timestamp").isString())
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.error").isString())
                    .andExpect(jsonPath("$.message").isString())
                    .andExpect(jsonPath("$.fieldErrors").isMap());
        }
        assertEquals(1, batteryAssociationCount(batteryId));
        assertFalse(auditActions(admin, batteryId).contains("BATTERY_PILOT_ADDED"));
        assertFalse(auditActions(admin, batteryId).contains("BATTERY_PILOT_REMOVED"));
    }

    @Test
    void associatedManagerCanManageAndShareChargeHistoryAndUnauthorizedCallersAreDenied() throws Exception {
        String admin = loginAdmin();
        Registered managerA = registerUser();
        Registered managerB = registerUser();
        Registered managerC = registerUser();
        Registered viewer = registerUser();
        setRole(admin, viewer.userId(), "VIEWER");
        String viewerToken = loginUser(viewer.username());
        long pilotA = createPilot(admin, "Battery Owner A");
        long pilotB = createPilot(admin, "Battery Owner B");
        long pilotC = createPilot(admin, "Battery Owner C");
        assignManager(admin, pilotA, managerA.userId());
        assignManager(admin, pilotB, managerB.userId());
        assignManager(admin, pilotC, managerC.userId());

        long batteryId = createBattery(managerA.token(), pilotA, "Manager A pack");
        mockMvc.perform(json(post("/api/batteries"), managerB.token()).content("""
                        {"pilotId":%d,"name":"Denied create","cellCount":2,"capacity":2000,
                         "cRating":20,"purchaseDate":"2025-01-01"}
                        """.formatted(pilotA)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        mockMvc.perform(json(post("/api/batteries/{id}/pilots", batteryId), admin)
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isOk());

        String updateBody = """
                {"name":"Shared manager pack","cellCount":2,"capacity":2100,"cRating":25,
                 "purchaseDate":"2025-01-01"}
                """;
        mockMvc.perform(json(put("/api/batteries/{id}", batteryId), managerB.token()).content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Shared manager pack"))
                .andExpect(jsonPath("$.pilots.length()").value(2));
        String charge = """
                {"chargedAt":"2025-01-02T10:00:00Z","capacityCharged":500,
                 "cellVoltages":[3.7,3.8]}
                """;
        mockMvc.perform(json(post("/api/batteries/{id}/charges", batteryId), managerB.token()).content(charge))
                .andExpect(status().isCreated());
        String afterCharge = getBattery(managerA.token(), batteryId);
        assertEquals(1, ((Number) JsonPath.read(afterCharge, "$.cycles")).intValue());
        String chargePage = mockMvc.perform(json(get("/api/batteries/{id}/charges", batteryId), managerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andReturn().getResponse().getContentAsString();
        assertEquals(1, ((Number) JsonPath.read(chargePage, "$.totalElements")).intValue());

        for (String denied : List.of(managerC.token(), viewerToken)) {
            mockMvc.perform(json(put("/api/batteries/{id}", batteryId), denied).content(updateBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(json(post("/api/batteries/{id}/charges", batteryId), denied).content(charge))
                    .andExpect(status().isForbidden());
            mockMvc.perform(json(post("/api/batteries/{id}/retire", batteryId), denied))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(json(post("/api/batteries/{id}/retire", batteryId), managerB.token()))
                .andExpect(status().isNoContent());
        assertEquals("RETIRED", JsonPath.read(getBattery(viewerToken, batteryId), "$.status"));
    }

    @Test
    void removalPreservesHistoryFlightsAndReadAccessButRevokesRemovedManagerMutation() throws Exception {
        String admin = loginAdmin();
        Registered managerA = registerUser();
        Registered managerB = registerUser();
        long pilotA = createPilot(admin, "History Owner A");
        long pilotB = createPilot(admin, "History Owner B");
        assignManager(admin, pilotA, managerA.userId());
        assignManager(admin, pilotB, managerB.userId());
        long modelA = createModel(admin, pilotA, "History model A");
        long modelB = createModel(admin, pilotB, "History model B");
        long airfieldId = createAirfield(admin);
        long batteryId = createBattery(admin, pilotA, "History pack");
        mockMvc.perform(json(post("/api/batteries/{id}/pilots", batteryId), admin)
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isOk());
        mockMvc.perform(json(post("/api/batteries/{id}/charges", batteryId), managerA.token())
                        .content("""
                                {"chargedAt":"2025-01-03T10:00:00Z","capacityCharged":420,
                                 "cellVoltages":[3.7,3.8]}
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(json(post("/api/batteries/{id}/comments", batteryId), managerA.token())
                        .content("{\"text\":\"Shared battery note\"}"))
                .andExpect(status().isCreated());
        String flightCreated = mockMvc.perform(json(post("/api/flights"), managerB.token())
                        .content(flightBody(pilotB, airfieldId, modelB, batteryId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long flightId = id(flightCreated);
        String chargesBefore = mockMvc.perform(json(get("/api/batteries/{id}/charges", batteryId), managerA.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String commentsBefore = mockMvc.perform(json(get("/api/batteries/{id}/comments", batteryId), managerA.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> auditBefore = auditActions(admin, batteryId);
        String batteryBefore = getBattery(admin, batteryId);

        mockMvc.perform(json(delete("/api/batteries/{id}/pilots/{pilotId}", batteryId, pilotA), admin))
                .andExpect(status().isNoContent());

        String batteryAfter = mockMvc.perform(json(get("/api/batteries/{id}", batteryId), managerA.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals((Object) JsonPath.read(batteryBefore, "$.name"), (Object) JsonPath.read(batteryAfter, "$.name"));
        assertBatteryIdAndPilots(batteryAfter, batteryId, Map.of(pilotB, "History Owner B"));
        Object chargesAfter = JsonPath.parse(mockMvc.perform(
                        json(get("/api/batteries/{id}/charges", batteryId), managerA.token()))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .read("$.content");
        assertEquals((Object) JsonPath.read(chargesBefore, "$.content"), chargesAfter);
        Object commentsAfter = JsonPath.parse(mockMvc.perform(
                        json(get("/api/batteries/{id}/comments", batteryId), managerA.token()))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .read("$.content");
        assertEquals((Object) JsonPath.read(commentsBefore, "$.content"), commentsAfter);
        String flightAfter = mockMvc.perform(json(get("/api/flights/{id}", flightId), managerA.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(List.of(batteryId), requiredLongList(flightAfter, "batteryIds"));
        List<String> auditAfter = auditActions(admin, batteryId);
        assertTrue(auditAfter.containsAll(auditBefore));
        assertTrue(auditAfter.contains("BATTERY_PILOT_REMOVED"));

        mockMvc.perform(json(put("/api/batteries/{id}", batteryId), managerA.token()).content("""
                        {"name":"Denied after removal","cellCount":2,"capacity":2000,"cRating":20,
                         "purchaseDate":"2025-01-01"}
                        """))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/batteries/{id}/charges", batteryId), managerA.token())
                        .content("""
                                {"chargedAt":"2025-01-04T10:00:00Z","capacityCharged":420,
                                 "cellVoltages":[3.7,3.8]}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/batteries/{id}/retire", batteryId), managerA.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(get("/api/batteries/{id}", batteryId), managerA.token()))
                .andExpect(status().isOk());
    }

    @Test
    void flightsRequireBatteryAssociationWithActualPilotAndKeepHistoryAfterRemoval() throws Exception {
        String admin = loginAdmin();
        Registered managerA = registerUser();
        long pilotA = createPilot(admin, "Flight Owner A");
        long pilotB = createPilot(admin, "Flight Owner B");
        long pilotC = createPilot(admin, "Flight Owner C");
        assignManager(admin, pilotA, managerA.userId());
        long modelA = createModel(admin, pilotA, "Flight model A");
        long modelB = createModel(admin, pilotB, "Flight model B");
        long airfieldId = createAirfield(admin);
        long sharedBattery = createBattery(admin, pilotA, "Shared flight pack");
        long foreignBattery = createBattery(admin, pilotC, "Foreign flight pack");
        mockMvc.perform(json(post("/api/batteries/{id}/pilots", sharedBattery), admin)
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isOk());

        long flightA = id(mockMvc.perform(json(post("/api/flights"), admin)
                        .content(flightBody(pilotA, airfieldId, modelA, sharedBattery)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long flightB = id(mockMvc.perform(json(post("/api/flights"), admin)
                        .content(flightBody(pilotB, airfieldId, modelB, sharedBattery)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());

        String countBefore = mockMvc.perform(json(get("/api/flights?size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int totalBefore = ((Number) JsonPath.read(countBefore, "$.totalElements")).intValue();
        mockMvc.perform(json(post("/api/flights"), admin)
                        .content(flightBody(pilotA, airfieldId, modelA, foreignBattery)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        String countAfter = mockMvc.perform(json(get("/api/flights?size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(totalBefore, ((Number) JsonPath.read(countAfter, "$.totalElements")).intValue(),
                "Rejected unassociated battery must not create a flight");
        String flightBefore = mockMvc.perform(json(get("/api/flights/{id}", flightA), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mockMvc.perform(json(put("/api/flights/{id}", flightA), admin)
                        .content(flightBody(pilotA, airfieldId, modelA, foreignBattery)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        assertEquals(flightBefore, mockMvc.perform(json(get("/api/flights/{id}", flightA), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "Rejected correction must not modify the flight");

        mockMvc.perform(json(put("/api/flights/{id}", flightA), admin)
                        .content(flightBody(pilotA, airfieldId, modelA, sharedBattery)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batteryIds[0]").value(sharedBattery));

        mockMvc.perform(json(delete("/api/batteries/{id}/pilots/{pilotId}", sharedBattery, pilotB), admin))
                .andExpect(status().isNoContent());
        String flightBAfter = mockMvc.perform(json(get("/api/flights/{id}", flightB), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(List.of(sharedBattery), requiredLongList(flightBAfter, "batteryIds"));
        mockMvc.perform(json(get("/api/batteries/{id}", sharedBattery), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pilots.length()").value(1))
                .andExpect(jsonPath("$.pilots[0].id").value(pilotA));
        mockMvc.perform(json(post("/api/flights"), admin)
                        .content(flightBody(pilotB, airfieldId, modelB, sharedBattery)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void readsRemainAvailableToAuthenticatedNonAdminCallers() throws Exception {
        String admin = loginAdmin();
        Registered viewer = registerUser();
        setRole(admin, viewer.userId(), "VIEWER");
        String viewerToken = loginUser(viewer.username());
        long pilotA = createPilot(admin, "Read Pilot A");
        long pilotB = createPilot(admin, "Read Pilot B");
        long batteryId = createBattery(admin, pilotA, "Readable shared pack");
        mockMvc.perform(json(post("/api/batteries/{id}/pilots", batteryId), admin)
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isOk());
        mockMvc.perform(json(get("/api/batteries?size=100"), viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id==" + batteryId + ")]").exists());
        assertBatteryIdAndPilots(getBattery(viewerToken, batteryId), batteryId,
                Map.of(pilotA, "Read Pilot A", pilotB, "Read Pilot B"));
        mockMvc.perform(json(get("/api/batteries/{id}/charges", batteryId), viewerToken))
                .andExpect(status().isOk());
        mockMvc.perform(json(get("/api/flight-transfers/references?kind=battery&size=100"), viewerToken))
                .andExpect(status().isOk());
    }

    private void assertAssociationError(String admin, MockHttpServletRequestBuilder request, Long pilotId,
            int expectedStatus, String label) throws Exception {
        mockMvc.perform(json(request, admin).content("{\"pilotId\":" + pilotId + "}"))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.status").value(expectedStatus))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.fieldErrors").exists());
    }

    private long id(String response) {
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private void assertBatteryIdAndPilots(String response, long expectedId, Map<Long, String> expectedPilots) {
        assertEquals(expectedId, ((Number) JsonPath.read(response, "$.id")).longValue());
        Map<String, Object> root = JsonPath.read(response, "$");
        assertFalse(root.containsKey("pilotId"),
                "Battery responses must not expose the singular pilotId property");
        List<Map<String, Object>> summaries = JsonPath.read(response, "$.pilots");
        List<Long> actualIds = new ArrayList<>();
        List<String> actualNames = new ArrayList<>();
        for (Map<String, Object> summary : summaries) {
            assertEquals(java.util.Set.of("id", "name"), summary.keySet());
            assertTrue(summary.get("id") instanceof Number);
            assertTrue(summary.get("name") instanceof String);
            actualIds.add(((Number) summary.get("id")).longValue());
            actualNames.add((String) summary.get("name"));
        }
        List<Long> expectedIds = expectedPilots.keySet().stream().sorted().toList();
        assertEquals(expectedIds, actualIds);
        assertEquals(expectedIds.stream().map(expectedPilots::get).toList(), actualNames);
    }

    private String getBattery(String token, long batteryId) throws Exception {
        return mockMvc.perform(json(get("/api/batteries/{id}", batteryId), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private List<String> auditActions(String token, long batteryId) throws Exception {
        String response = mockMvc.perform(json(get("/api/batteries/{id}/audit?size=100", batteryId), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> entries = JsonPath.read(response, "$.content");
        List<String> actions = new ArrayList<>();
        for (Map<String, Object> entry : entries) {
            actions.add((String) entry.get("action"));
        }
        return actions;
    }

    private int batteryAssociationCount(long batteryId) {
        Integer count = jdbc.queryForObject(
                "select count(*) from battery_pilots where battery_id = ?", Integer.class, batteryId);
        return count == null ? 0 : count;
    }

    private List<Long> requiredLongList(String response, String field) {
        List<?> values = JsonPath.read(response, "$." + field);
        return values.stream().map(value -> ((Number) value).longValue()).toList();
    }

    private long createPilot(String token, String name) throws Exception {
        String response = mockMvc.perform(json(post("/api/pilots"), token)
                        .content("{\"name\":\"" + name + "\",\"description\":\"\",\"registration\":null}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private long createModel(String token, long pilotId, String name) throws Exception {
        String response = mockMvc.perform(json(post("/api/models"), token)
                        .content("{\"pilotId\":" + pilotId + ",\"name\":\"" + name
                                + "\",\"status\":\"READY\",\"type\":\"PLANE\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private long createAirfield(String token) throws Exception {
        String response = mockMvc.perform(json(post("/api/airfields"), token)
                        .content("{\"name\":\"Sharing Field\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private long createBattery(String token, long pilotId, String name) throws Exception {
        String response = mockMvc.perform(json(post("/api/batteries"), token)
                        .content("{\"pilotId\":" + pilotId + ",\"name\":\"" + name
                                + "\",\"cellCount\":2,\"capacity\":2000,\"cRating\":20,"
                                + "\"purchaseDate\":\"2025-01-01\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pilots.length()").value(1))
                .andExpect(jsonPath("$.pilots[0].id").value(pilotId))
                .andExpect(jsonPath("$.pilots[0].name").isString())
                .andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private String flightBody(long pilotId, long airfieldId, long modelId, long batteryId) {
        return "{\"pilotId\":" + pilotId + ",\"airfieldId\":" + airfieldId + ",\"modelId\":" + modelId
                + ",\"batteryIds\":[" + batteryId + "],\"takeoffAt\":\"2025-01-01T10:00:00Z\","
                + "\"durationSeconds\":60}";
    }

    private void assignManager(String admin, long pilotId, long userId) throws Exception {
        mockMvc.perform(json(post("/api/pilots/{id}/managers", pilotId), admin)
                        .content("{\"userId\":" + userId + "}"))
                .andExpect(status().isOk());
    }

    private void setRole(String admin, long userId, String role) throws Exception {
        mockMvc.perform(json(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/users/{id}/role", userId), admin)
                        .content("{\"role\":\"" + role + "\"}"))
                .andExpect(status().isOk());
    }

    private String viewerToken(String admin) throws Exception {
        Registered viewer = registerUser();
        setRole(admin, viewer.userId(), "VIEWER");
        return loginUser(viewer.username());
    }

    private Registered registerUser() throws Exception {
        String username = "battery" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + username + "\",\"username\":\"" + username
                                + "\",\"email\":\"synthetic-" + username
                                + "@example.org\",\"password\":\"PilotPassword123!\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Registered(username, JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue());
    }

    private String loginUser(String username) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"PilotPassword123!\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private String loginAdmin() throws Exception {
        String result = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"test-admin","password":"StrongTestPassword123!"}
                                """))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(result, "$.token");
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private record Registered(String username, String token, Long userId) {
    }
}
