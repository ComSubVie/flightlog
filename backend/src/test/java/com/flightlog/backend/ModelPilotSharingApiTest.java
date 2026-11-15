package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-model-sharing;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class ModelPilotSharingApiTest {
    private static final List<String> TYPES = List.of("PLANE", "HELICOPTER", "DRONE", "OTHER");
    private static final byte[] PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/fXcAAAAASUVORK5CYII=");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void allModelTypesShareOneAssociationAwareRecord() throws Exception {
        String admin = loginAdmin();
        long pilotA = createPilot(admin, "Pilot A");
        long pilotB = createPilot(admin, "Pilot B");
        List<Long> modelIds = new ArrayList<>();

        for (String type : TYPES) {
            long modelId = createModel(admin, pilotA, "Shared " + type, type);
            modelIds.add(modelId);
            assertPilots(getModel(admin, modelId), pilotA);
            String added = mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), admin)
                            .content("{\"pilotId\":" + pilotB + "}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(modelId))
                    .andExpect(jsonPath("$.pilots[0].id").value(Math.min(pilotA, pilotB)))
                    .andExpect(jsonPath("$.pilots[1].id").value(Math.max(pilotA, pilotB)))
                    .andReturn().getResponse().getContentAsString();
            assertPilots(added, pilotA, pilotB);

            String fetched = mockMvc.perform(json(get("/api/models/{id}", modelId), admin))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(modelId))
                    .andReturn().getResponse().getContentAsString();
            assertPilots(fetched, pilotA, pilotB);
            assertFilteredModel(admin, pilotA, modelId, pilotA, pilotB);
            assertFilteredModel(admin, pilotB, modelId, pilotA, pilotB);

            String nextType = TYPES.get((TYPES.indexOf(type) + 1) % TYPES.size());
            String updated = mockMvc.perform(json(put("/api/models/{id}", modelId), admin)
                            .content("""
                                    {"name":"Renamed shared model","buildDate":"2024-01-01","status":"READY","type":"%s"}
                                    """.formatted(nextType)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(modelId))
                    .andExpect(jsonPath("$.type").value(nextType))
                    .andReturn().getResponse().getContentAsString();
            assertPilots(updated, pilotA, pilotB);
            String statusUpdated = mockMvc.perform(json(patch("/api/models/{id}/status", modelId), admin)
                            .content("{\"status\":\"MAINTENANCE_NEEDED\"}"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertPilots(statusUpdated, pilotA, pilotB);
            String imageUploaded = mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                            .file(new MockMultipartFile("file", "model.png", "image/png", PNG))
                            .header("Authorization", "Bearer " + admin))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertPilots(imageUploaded, pilotA, pilotB);
            String imageRemoved = mockMvc.perform(json(delete("/api/models/{id}/image", modelId), admin))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertPilots(imageRemoved, pilotA, pilotB);
            assertPilots(getModel(admin, modelId), pilotA, pilotB);
        }

        mockMvc.perform(json(get("/api/models?pilotId={id}&size=100", pilotA), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(4));
        String unfiltered = mockMvc.perform(json(get("/api/models?size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<?> unfilteredIds = JsonPath.read(unfiltered, "$.content[*].id");
        for (Long modelId : modelIds) {
            assertEquals(1, unfilteredIds.stream().filter(value -> ((Number) value).longValue() == modelId).count());
        }
        mockMvc.perform(json(get("/api/models?pilotId=9223372036854775807"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(json(get("/api/models?pilotId=bad"), admin))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void pilotModelFilterReturnsExactMembershipAndPreservesUnfilteredPagination() throws Exception {
        String admin = loginAdmin();
        long pilotA = createPilot(admin, "Filter Pilot A");
        long pilotB = createPilot(admin, "Filter Pilot B");
        long pilotAOnlyModel = createModel(admin, pilotA, "A-only model", "PLANE");
        long sharedModel = createModel(admin, pilotA, "Shared filter model", "DRONE");
        mockMvc.perform(json(post("/api/models/{id}/pilots", sharedModel), admin)
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isOk());

        assertModelPageIds(admin, "/api/models?pilotId=" + pilotA + "&size=1&page=0",
                List.of(pilotAOnlyModel));
        assertModelPageIds(admin, "/api/models?pilotId=" + pilotA + "&size=1&page=1",
                List.of(sharedModel));
        assertModelPageIds(admin, "/api/models?pilotId=" + pilotB + "&size=100",
                List.of(sharedModel));
        String pilotBPage = mockMvc.perform(json(get("/api/models?pilotId={id}&size=100", pilotB), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<?> pilotBIds = JsonPath.read(pilotBPage, "$.content[*].id");
        assertFalse(pilotBIds.stream().anyMatch(value -> ((Number) value).longValue() == pilotAOnlyModel));
        assertEquals(1, pilotBIds.stream().filter(value -> ((Number) value).longValue() == sharedModel).count());

        String unfiltered = mockMvc.perform(json(get("/api/models?size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<?> allRawIds = JsonPath.read(unfiltered, "$.content[*].id");
        List<Long> allIds = allRawIds.stream().map(value -> ((Number) value).longValue()).toList();
        assertEquals(1, allIds.stream().filter(id -> id == pilotAOnlyModel).count());
        assertEquals(1, allIds.stream().filter(id -> id == sharedModel).count());
        int expectedPages = allIds.size();
        String unfilteredFirst = mockMvc.perform(json(get("/api/models?size=1&page=0"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(allIds.size()))
                .andExpect(jsonPath("$.totalPages").value(expectedPages)).andExpect(jsonPath("$.content.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        String unfilteredSecond = mockMvc.perform(json(get("/api/models?size=1&page=1"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(allIds.size()))
                .andExpect(jsonPath("$.totalPages").value(expectedPages)).andExpect(jsonPath("$.content.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        assertEquals(allIds.get(0), ((Number) JsonPath.read(unfilteredFirst, "$.content[0].id")).longValue());
        assertEquals(allIds.get(1), ((Number) JsonPath.read(unfilteredSecond, "$.content[0].id")).longValue());
    }

    @Test
    void associationOperationsEnforceAdminOnlyAndInvariant() throws Exception {
        String admin = loginAdmin();
        Registered managerA = registerUser();
        Registered managerB = registerUser();
        Registered unlinked = registerUser();
        Registered viewerRegistration = registerUser();
        setRole(admin, viewerRegistration.userId(), "VIEWER");
        Registered viewer = new Registered(viewerRegistration.username(), loginUser(viewerRegistration.username()),
                viewerRegistration.userId());
        long pilotA = createPilot(admin, "Owner A");
        long pilotB = createPilot(admin, "Owner B");
        long pilotC = createPilot(admin, "Owner C");
        assignManager(admin, pilotA, managerA.userId());
        assignManager(admin, pilotB, managerB.userId());
        long modelId = createModel(admin, pilotA, "Shared invariant model", "PLANE");
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), admin)
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isOk());
        long airfieldId = id(createAirfield(admin));
        long batteryId = createBattery(admin, pilotB, "Association history battery");
        long flightId = id(mockMvc.perform(json(post("/api/flights"), managerB.token())
                        .content(flightBody(pilotB, airfieldId, modelId, batteryId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long maintenanceId = id(mockMvc.perform(json(post("/api/models/{id}/maintenance", modelId), admin)
                        .content("{\"date\":\"2025-01-02\",\"testEntry\":false}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                        .file(new MockMultipartFile("file", "history.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
        byte[] imageBeforeRemoval = getImage(modelId, admin);
        String createdComment = mockMvc.perform(json(post("/api/models/{id}/comments", modelId), admin)
                        .content("{\"text\":\"retained note\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long commentId = id(createdComment);

        List<?> auditBeforeDuplicate = auditEntries(admin, modelId);
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), admin)
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pilots.length()").value(2));
        assertEquals(auditBeforeDuplicate, auditEntries(admin, modelId));

        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), managerA.token())
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(delete("/api/models/{id}/pilots/{pilotId}", modelId, pilotA), managerB.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), unlinked.token())
                        .content("{\"pilotId\":" + pilotA + "}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), viewer.token())
                        .content("{\"pilotId\":" + pilotA + "}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(delete("/api/models/{id}/pilots/{pilotId}", modelId, pilotA), viewer.token()))
                .andExpect(status().isForbidden());

        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), admin).content("{\"pilotId\":null}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.pilotId").exists());
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), admin).content("{"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/models/{id}/pilots", "bad"), admin).content("{\"pilotId\":1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(delete("/api/models/{id}/pilots/{pilotId}", modelId, "bad"), admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), admin)
                        .content("{\"pilotId\":" + Long.MAX_VALUE + "}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(post("/api/models/{id}/pilots", Long.MAX_VALUE), admin)
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(delete("/api/models/{id}/pilots/{pilotId}", modelId, Long.MAX_VALUE), admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(delete("/api/models/{id}/pilots/{pilotId}", modelId, pilotC), admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/models/{id}/pilots", modelId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/models/{id}/pilots/{pilotId}", modelId, pilotB))
                .andExpect(status().isUnauthorized());
        assertEquals(auditBeforeDuplicate, auditEntries(admin, modelId));

        mockMvc.perform(json(delete("/api/models/{id}/pilots/{pilotId}", modelId, pilotA), admin))
                .andExpect(status().isNoContent());
        String afterRemoval = getModel(admin, modelId);
        assertPilots(afterRemoval, pilotB);
        assertEquals(1, total(get("/api/flights?modelId={id}", modelId), admin));
        mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.modelId").value(modelId))
                .andExpect(jsonPath("$.pilotId").value(pilotB));
        mockMvc.perform(json(get("/api/models/{id}/maintenance", modelId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(maintenanceId));
        byte[] retainedImage = mockMvc.perform(get("/api/models/{id}/image", modelId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(imageBeforeRemoval, retainedImage);
        List<?> auditAfterRemoval = auditEntries(admin, modelId);
        mockMvc.perform(json(delete("/api/models/{id}/pilots/{pilotId}", modelId, pilotB), admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
        assertEquals(afterRemoval, getModel(admin, modelId));
        assertEquals(auditAfterRemoval, auditEntries(admin, modelId));
        mockMvc.perform(json(delete("/api/models/{id}/pilots/{pilotId}", modelId, pilotA), admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/models/{id}/comments", modelId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(commentId));
        mockMvc.perform(json(get("/api/models/{id}/audit", modelId), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.action=='MODEL_PILOT_ADDED')]").isArray())
                .andExpect(jsonPath("$.content[?(@.action=='MODEL_PILOT_REMOVED')]").isArray());
        assertAuditAction(admin, modelId, "MODEL_PILOT_ADDED", "test-admin");
        assertAuditAction(admin, modelId, "MODEL_PILOT_REMOVED", "test-admin");
        mockMvc.perform(json(get("/api/models/{id}", modelId), managerA.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(modelId));
        mockMvc.perform(json(put("/api/models/{id}", modelId), managerA.token())
                        .content("{\"name\":\"No longer manageable\",\"status\":\"READY\",\"type\":\"PLANE\"}"))
                .andExpect(status().isForbidden());
        assertEquals("Shared invariant model", JsonPath.read(getModel(admin, modelId), "$.name"));
        assertNotEquals(auditBeforeDuplicate, auditEntries(admin, modelId));
    }

    @Test
    void linkedPilotManagerCanUseSharedModelAndUnlinkedManagerCannotMutateIt() throws Exception {
        String admin = loginAdmin();
        Registered managerA = registerUser();
        Registered managerB = registerUser();
        Registered unrelated = registerUser();
        Registered viewerRegistration = registerUser();
        setRole(admin, viewerRegistration.userId(), "VIEWER");
        Registered viewer = new Registered(viewerRegistration.username(), loginUser(viewerRegistration.username()),
                viewerRegistration.userId());
        long pilotA = createPilot(admin, "Manager A pilot");
        long pilotB = createPilot(admin, "Manager B pilot");
        long pilotC = createPilot(admin, "Unrelated pilot");
        assignManager(admin, pilotA, managerA.userId());
        assignManager(admin, pilotB, managerB.userId());
        assignManager(admin, pilotC, unrelated.userId());
        long modelId = createModel(admin, pilotA, "Manager shared model", "PLANE");
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), admin)
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isOk());

        mockMvc.perform(json(get("/api/models/{id}", modelId), managerB.token())).andExpect(status().isOk());
        mockMvc.perform(json(get("/api/models?pilotId={id}", pilotB), managerB.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(modelId));
        mockMvc.perform(get("/api/models/{id}/image", modelId).header("Authorization", "Bearer " + managerB.token()))
                .andExpect(status().isOk());
        mockMvc.perform(json(get("/api/models/{id}/maintenance", modelId), managerB.token()))
                .andExpect(status().isOk());
        mockMvc.perform(json(put("/api/models/{id}", modelId), managerB.token())
                        .content("{\"name\":\"Updated by B\",\"status\":\"READY\",\"type\":\"DRONE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pilots.length()").value(2));
        mockMvc.perform(json(get("/api/models?pilotId={id}", pilotA), managerA.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].name").value("Updated by B"));
        mockMvc.perform(json(get("/api/models?pilotId={id}", pilotB), managerB.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].name").value("Updated by B"));

        mockMvc.perform(json(patch("/api/models/{id}/status", modelId), managerB.token())
                        .content("{\"status\":\"MAINTENANCE_NEEDED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("MAINTENANCE_NEEDED"))
                .andExpect(jsonPath("$.pilots.length()").value(2));
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                        .file(new MockMultipartFile("file", "manager.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + managerB.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pilots.length()").value(2));
        mockMvc.perform(delete("/api/models/{id}/image", modelId)
                        .header("Authorization", "Bearer " + managerB.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pilots.length()").value(2));
        long maintenanceId = createMaintenance(managerB.token(), modelId);
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                        .file(new MockMultipartFile("file", "baseline.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
        mockMvc.perform(json(get("/api/models/{id}/maintenance", modelId), managerB.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(maintenanceId));

        String maintenanceBeforeCorrection = mockMvc.perform(json(get("/api/models/{modelId}/maintenance", modelId),
                        admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<?> maintenanceAuditBeforeCorrection = auditEntries(admin, "maintenance", maintenanceId);
        mockMvc.perform(json(put("/api/maintenance/{id}", maintenanceId), managerB.token())
                        .content("{\"date\":\"2025-03-04\",\"testEntry\":true}"))
                .andExpect(status().isForbidden());
        assertEquals(maintenanceBeforeCorrection, mockMvc.perform(json(
                        get("/api/models/{modelId}/maintenance", modelId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(maintenanceAuditBeforeCorrection, auditEntries(admin, "maintenance", maintenanceId));

        String sharedBeforeDenied = getModel(admin, modelId);
        byte[] imageBeforeDenied = getImage(modelId, admin);
        List<?> modelAuditBeforeDenied = auditEntries(admin, modelId);
        long maintenanceCountBeforeDenied = total(get("/api/models/{id}/maintenance", modelId), admin);
        long flightCountBeforeDenied = total(get("/api/flights?modelId={id}", modelId), admin);
        assertDeniedModelMutations(modelId, unrelated.token());
        assertDeniedModelMutations(modelId, viewer.token());
        assertEquals((String) JsonPath.read(sharedBeforeDenied, "$.name"),
                (String) JsonPath.read(getModel(admin, modelId), "$.name"));
        assertEquals((String) JsonPath.read(sharedBeforeDenied, "$.status"),
                (String) JsonPath.read(getModel(admin, modelId), "$.status"));
        assertArrayEquals(imageBeforeDenied, getImage(modelId, admin));
        assertEquals(maintenanceCountBeforeDenied, total(get("/api/models/{id}/maintenance", modelId), admin));
        assertEquals(flightCountBeforeDenied, total(get("/api/flights?modelId={id}", modelId), admin));
        assertEquals(modelAuditBeforeDenied, auditEntries(admin, modelId));
        mockMvc.perform(json(get("/api/models/{id}", modelId), unrelated.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(modelId));
        mockMvc.perform(json(get("/api/models/{id}", modelId), viewer.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(modelId));

        List<?> modelIdsBeforeCreateDenials = modelIds(admin);
        mockMvc.perform(json(post("/api/models"), managerB.token())
                        .content(modelBody(pilotA, "Not managed by B")))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/models"), viewer.token())
                        .content(modelBody(pilotB, "Viewer cannot create")))
                .andExpect(status().isForbidden());
        assertEquals(modelIdsBeforeCreateDenials, modelIds(admin));

        long managerCreated = createModel(managerB.token(), pilotB, "Managed initial model", "OTHER");
        assertPilots(getModel(admin, managerCreated), pilotB);
        mockMvc.perform(json(get("/api/models/{id}/audit", managerCreated), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].action").value("MODEL_CREATED"));
    }

    @Test
    void flightsRequireModelAssociationWithActualPilot() throws Exception {
        String admin = loginAdmin();
        Registered managerA = registerUser();
        Registered managerB = registerUser();
        long pilotA = createPilot(admin, "Flight Pilot A");
        long pilotB = createPilot(admin, "Flight Pilot B");
        assignManager(admin, pilotA, managerA.userId());
        assignManager(admin, pilotB, managerB.userId());
        long sharedModel = createModel(admin, pilotA, "Flight shared model", "PLANE");
        long unsharedModel = createModel(admin, pilotA, "A-only model", "OTHER");
        mockMvc.perform(json(post("/api/models/{id}/pilots", sharedModel), admin)
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isOk());
        String field = createAirfield(admin);
        long batteryB = createBattery(managerB.token(), pilotB, "B battery");
        long batteryA = createBattery(managerA.token(), pilotA, "A battery");
        String body = flightBody(pilotB, id(field), sharedModel, batteryB);
        String flight = mockMvc.perform(json(post("/api/flights"), managerB.token()).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.pilotId").value(pilotB))
                .andExpect(jsonPath("$.modelId").value(sharedModel)).andReturn().getResponse().getContentAsString();
        long flightId = id(flight);
        String corrected = mockMvc.perform(json(put("/api/flights/{id}", flightId), admin)
                        .content(flightBody(pilotA, id(field), sharedModel, batteryA)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pilotId").value(pilotA))
                .andExpect(jsonPath("$.modelId").value(sharedModel))
                .andReturn().getResponse().getContentAsString();
        assertEquals(sharedModel, ((Number) JsonPath.read(corrected, "$.modelId")).longValue());
        long flightCountForUnsharedModel = total(get("/api/flights?modelId={id}", unsharedModel), admin);
        List<?> flightAuditBeforeRejectedCorrections = auditEntries(admin, "flights", flightId);
        long auditBefore = total(get("/api/flights/{id}/audit", flightId), admin);

        mockMvc.perform(json(post("/api/flights"), managerB.token())
                        .content(flightBody(pilotB, id(field), unsharedModel, batteryB)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/flights"), managerB.token())
                        .content(flightBody(pilotB, id(field), sharedModel, batteryA)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(put("/api/flights/{id}", flightId), admin)
                        .content(flightBody(pilotB, id(field), unsharedModel, batteryB)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(put("/api/flights/{id}", flightId), admin)
                        .content(flightBody(pilotB, id(field), sharedModel, batteryA)))
                .andExpect(status().isBadRequest());
        assertEquals(flightCountForUnsharedModel, total(get("/api/flights?modelId={id}", unsharedModel), admin));
        assertEquals(auditBefore, total(get("/api/flights/{id}/audit", flightId), admin));
        assertEquals(flightAuditBeforeRejectedCorrections, auditEntries(admin, "flights", flightId));
        mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.modelId").value(sharedModel))
                .andExpect(jsonPath("$.pilotId").value(pilotA));
    }

    private long createPilot(String token, String name) throws Exception {
        String result = mockMvc.perform(json(post("/api/pilots"), token)
                        .content("{\"name\":\"" + name + "\",\"description\":\"\",\"registration\":null}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(result);
    }

    private long createModel(String token, long pilotId, String name, String type) throws Exception {
        String result = mockMvc.perform(json(post("/api/models"), token)
                        .content("{\"pilotId\":" + pilotId + ",\"name\":\"" + name
                                + "\",\"buildDate\":\"2024-01-01\",\"status\":\"READY\",\"type\":\"" + type + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertPilots(result, pilotId);
        return id(result);
    }

    private String getModel(String token, long modelId) throws Exception {
        return mockMvc.perform(json(get("/api/models/{id}", modelId), token)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private void assertPilots(String modelJson, long... pilotIds) {
        List<?> actualIds = JsonPath.read(modelJson, "$.pilots[*].id");
        List<Long> actual = actualIds.stream().map(value -> ((Number) value).longValue()).toList();
        assertEquals(java.util.Arrays.stream(pilotIds).sorted().boxed().toList(), actual);
        List<?> names = JsonPath.read(modelJson, "$.pilots[*].name");
        assertEquals(actualIds.size(), names.size());
        assertTrue(names.stream().allMatch(name -> name instanceof String value && !value.isBlank()));
    }

    private void assertFilteredModel(String token, long pilotId, long modelId, long... associatedPilotIds)
            throws Exception {
        String response = mockMvc.perform(json(get("/api/models?pilotId={id}&size=100", pilotId), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> matches = JsonPath.read(response,
                "$.content[?(@.id==" + modelId + ")]");
        assertEquals(1, matches.size());
        Map<?, ?> model = matches.getFirst();
        List<?> pilots = (List<?>) model.get("pilots");
        List<Long> actualIds = pilots.stream().map(pilot -> ((Number) ((Map<?, ?>) pilot).get("id")).longValue())
                .toList();
        assertEquals(java.util.Arrays.stream(associatedPilotIds).sorted().boxed().toList(), actualIds);
    }

    private void assertModelPageIds(String token, String path, List<Long> expectedIds) throws Exception {
        String response = mockMvc.perform(json(get(path), token)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<?> rawIds = JsonPath.read(response, "$.content[*].id");
        List<Long> actualIds = rawIds.stream().map(value -> ((Number) value).longValue()).toList();
        assertEquals(expectedIds, actualIds);
        assertEquals(actualIds.size(), actualIds.stream().distinct().count());
    }

    private void assertDeniedModelMutations(long modelId, String token) throws Exception {
        mockMvc.perform(json(put("/api/models/{id}", modelId), token)
                        .content("{\"name\":\"Denied update\",\"status\":\"READY\",\"type\":\"OTHER\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(patch("/api/models/{id}/status", modelId), token)
                        .content("{\"status\":\"CRASHED\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                        .file(new MockMultipartFile("file", "denied.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/models/{id}/image", modelId).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/models/{id}/maintenance", modelId), token)
                        .content("{\"date\":\"2025-05-06\",\"testEntry\":true}"))
                .andExpect(status().isForbidden());
    }

    private long createMaintenance(String token, long modelId) throws Exception {
        String response = mockMvc.perform(json(post("/api/models/{id}/maintenance", modelId), token)
                        .content("{\"date\":\"2025-01-02\",\"testEntry\":false}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private byte[] getImage(long modelId, String token) throws Exception {
        return mockMvc.perform(get("/api/models/{id}/image", modelId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    }

    private List<?> auditEntries(String token, long modelId) throws Exception {
        return auditEntries(token, "models", modelId);
    }

    private List<?> auditEntries(String token, String entityType, long entityId) throws Exception {
        String response = mockMvc.perform(json(get("/api/{entityType}/{entityId}/audit", entityType, entityId), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.content");
    }

    private void assertAuditAction(String token, long modelId, String action, String actor) throws Exception {
        List<?> entries = auditEntries(token, modelId);
        assertTrue(entries.stream().map(entry -> (Map<?, ?>) entry)
                .anyMatch(entry -> action.equals(entry.get("action")) && actor.equals(entry.get("actorUsername"))));
    }

    private List<Long> modelIds(String token) throws Exception {
        String response = mockMvc.perform(json(get("/api/models?size=100"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<?> ids = JsonPath.read(response, "$.content[*].id");
        return ids.stream().map(value -> ((Number) value).longValue()).toList();
    }

    private String modelBody(long pilotId, String name) {
        return "{\"pilotId\":" + pilotId + ",\"name\":\"" + name + "\",\"status\":\"READY\",\"type\":\"OTHER\"}";
    }

    private void setRole(String admin, long userId, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), admin)
                        .content("{\"role\":\"" + role + "\"}"))
                .andExpect(status().isOk());
    }

    private String createAirfield(String token) throws Exception {
        return mockMvc.perform(json(post("/api/airfields"), token)
                        .content("{\"name\":\"Shared field\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private long createBattery(String token, long pilotId, String name) throws Exception {
        String response = mockMvc.perform(json(post("/api/batteries"), token)
                        .content("{\"pilotId\":" + pilotId + ",\"name\":\"" + name
                                + "\",\"cellCount\":2,\"capacity\":2000,\"cRating\":20,"
                                + "\"purchaseDate\":\"2024-01-01\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private long total(MockHttpServletRequestBuilder request, String token) throws Exception {
        String response = mockMvc.perform(json(request, token)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.totalElements")).longValue();
    }

    private void assignManager(String admin, long pilotId, long userId) throws Exception {
        mockMvc.perform(json(post("/api/pilots/{id}/managers", pilotId), admin)
                        .content("{\"userId\":" + userId + "}"))
                .andExpect(status().isOk());
    }

    private Registered registerUser() throws Exception {
        String username = "sharing" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"PilotPassword123!\"}"))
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

    private long id(String response) {
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private String flightBody(long pilotId, long airfieldId, long modelId, long batteryId) {
        return "{\"pilotId\":" + pilotId + ",\"airfieldId\":" + airfieldId + ",\"modelId\":" + modelId
                + ",\"batteryIds\":[" + batteryId + "],\"takeoffAt\":\"2025-01-01T10:00:00Z\","
                + "\"durationSeconds\":60}";
    }

    private record Registered(String username, String token, Long userId) {
    }
}
