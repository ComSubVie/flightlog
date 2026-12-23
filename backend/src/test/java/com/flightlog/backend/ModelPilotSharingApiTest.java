package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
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
            String created = createModelResponse(admin, pilotA, "Shared " + type, type);
            long modelId = id(created);
            modelIds.add(modelId);
            Map<Long, String> pilotASummary = Map.of(pilotA, "Pilot A");
            Map<Long, String> bothPilotSummaries = Map.of(pilotA, "Pilot A", pilotB, "Pilot B");
            assertModelIdAndPilots(created, modelId, pilotASummary);
            assertModelIdAndPilots(getModel(admin, modelId), modelId, pilotASummary);
            String added = mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), admin)
                            .content("{\"pilotId\":" + pilotB + "}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(modelId))
                    .andExpect(jsonPath("$.pilots[0].id").value(Math.min(pilotA, pilotB)))
                    .andExpect(jsonPath("$.pilots[1].id").value(Math.max(pilotA, pilotB)))
                    .andReturn().getResponse().getContentAsString();
            assertModelIdAndPilots(added, modelId, bothPilotSummaries);

            String fetched = mockMvc.perform(json(get("/api/models/{id}", modelId), admin))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(modelId))
                    .andReturn().getResponse().getContentAsString();
            assertModelIdAndPilots(fetched, modelId, bothPilotSummaries);
            assertFilteredModel(admin, pilotA, modelId, bothPilotSummaries);
            assertFilteredModel(admin, pilotB, modelId, bothPilotSummaries);

            String nextType = TYPES.get((TYPES.indexOf(type) + 1) % TYPES.size());
            String updated = mockMvc.perform(json(put("/api/models/{id}", modelId), admin)
                            .content("""
                                    {"name":"Renamed shared model","buildDate":"2024-01-01","status":"READY","type":"%s"}
                                    """.formatted(nextType)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(modelId))
                    .andExpect(jsonPath("$.type").value(nextType))
                    .andReturn().getResponse().getContentAsString();
            assertModelIdAndPilots(updated, modelId, bothPilotSummaries);
            String statusUpdated = mockMvc.perform(json(patch("/api/models/{id}/status", modelId), admin)
                            .content("{\"status\":\"MAINTENANCE_NEEDED\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(modelId))
                    .andReturn().getResponse().getContentAsString();
            assertModelIdAndPilots(statusUpdated, modelId, bothPilotSummaries);
            String imageUploaded = mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                            .file(new MockMultipartFile("file", "model.png", "image/png", PNG))
                            .header("Authorization", "Bearer " + admin))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(modelId))
                    .andReturn().getResponse().getContentAsString();
            assertModelIdAndPilots(imageUploaded, modelId, bothPilotSummaries);
            String imageRemoved = mockMvc.perform(json(delete("/api/models/{id}/image", modelId), admin))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(modelId))
                    .andReturn().getResponse().getContentAsString();
            assertModelIdAndPilots(imageRemoved, modelId, bothPilotSummaries);
            assertModelIdAndPilots(getModel(admin, modelId), modelId, bothPilotSummaries);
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

        String pilotAAll = mockMvc.perform(json(get("/api/models?pilotId={id}&size=100", pilotA), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(1)).andReturn().getResponse().getContentAsString();
        assertPageIds(pilotAAll, List.of(pilotAOnlyModel, sharedModel));
        assertModelPage(admin, "/api/models?pilotId=" + pilotA + "&size=1&page=0",
                List.of(pilotAOnlyModel), 2, 2);
        assertModelPage(admin, "/api/models?pilotId=" + pilotA + "&size=1&page=1",
                List.of(sharedModel), 2, 2);
        assertModelPage(admin, "/api/models?pilotId=" + pilotA + "&size=1&page=2",
                List.of(), 2, 2);
        assertModelPage(admin, "/api/models?pilotId=" + pilotB + "&size=100",
                List.of(sharedModel), 1, 1);
        assertModelPage(admin, "/api/models?pilotId=" + pilotB + "&size=1&page=1",
                List.of(), 1, 1);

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

        String flightBeforeRemoval = mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<?> maintenanceBeforeRemoval = allPageContents(admin,
                "/api/models/" + modelId + "/maintenance");
        assertTrue(maintenanceBeforeRemoval.stream().map(entry -> (Map<?, ?>) entry)
                .anyMatch(entry -> ((Number) entry.get("id")).longValue() == maintenanceId));
        List<?> commentsBeforeRemoval = allPageContents(admin,
                "/api/models/" + modelId + "/comments");
        List<?> auditBeforeRemoval = allPageContents(admin, "/api/models/" + modelId + "/audit");
        mockMvc.perform(json(delete("/api/models/{id}/pilots/{pilotId}", modelId, pilotA), admin))
                .andExpect(status().isNoContent());
        String afterRemoval = getModel(admin, modelId);
        assertPilots(afterRemoval, pilotB);
        assertEquals(1, total(get("/api/flights?modelId={id}", modelId), admin));
        String flightAfterRemoval = mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(flightBeforeRemoval, flightAfterRemoval);
        assertEquals(maintenanceBeforeRemoval,
                allPageContents(admin, "/api/models/" + modelId + "/maintenance"));
        byte[] retainedImage = mockMvc.perform(get("/api/models/{id}/image", modelId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(imageBeforeRemoval, retainedImage);
        List<?> commentsAfterRemoval = allPageContents(admin, "/api/models/" + modelId + "/comments");
        assertEquals(commentsBeforeRemoval, commentsAfterRemoval);
        assertEquals(commentId, ((Number) ((Map<?, ?>) commentsAfterRemoval.getFirst()).get("id")).longValue());
        List<?> auditAfterRemoval = allPageContents(admin, "/api/models/" + modelId + "/audit");
        List<?> newRemovalEvents = auditAfterRemoval.stream()
                .filter(entry -> !auditBeforeRemoval.contains(entry)).toList();
        assertEquals(1, newRemovalEvents.size());
        Map<?, ?> removalEvent = (Map<?, ?>) newRemovalEvents.getFirst();
        assertEquals("MODEL_PILOT_REMOVED", removalEvent.get("action"));
        assertEquals("test-admin", removalEvent.get("actorUsername"));
        assertTrue(removalEvent.get("summary") instanceof String summary && !summary.isBlank());
        List<?> preservedAuditEntries = auditAfterRemoval.stream()
                .filter(entry -> !entry.equals(removalEvent)).toList();
        assertEquals(auditBeforeRemoval, preservedAuditEntries);
        mockMvc.perform(json(delete("/api/models/{id}/pilots/{pilotId}", modelId, pilotB), admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
        assertEquals(afterRemoval, getModel(admin, modelId));
        assertEquals(auditAfterRemoval, allPageContents(admin, "/api/models/" + modelId + "/audit"));
        mockMvc.perform(json(delete("/api/models/{id}/pilots/{pilotId}", modelId, pilotA), admin))
                .andExpect(status().isNotFound());
        assertEquals(commentsAfterRemoval, allPageContents(admin, "/api/models/" + modelId + "/comments"));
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
    void retiredModelStatusApiKeepsAuditTransitionsAndAuthorization() throws Exception {
        String admin = loginAdmin();
        Registered manager = registerUser();
        Registered unrelated = registerUser();
        long pilot = createPilot(admin, "Retired status pilot");
        long unrelatedPilot = createPilot(admin, "Unrelated retired status pilot");
        assignManager(admin, pilot, manager.userId());
        assignManager(admin, unrelatedPilot, unrelated.userId());

        String adminCreated = mockMvc.perform(json(post("/api/models"), admin)
                        .content("{\"pilotId\":" + pilot + ",\"name\":\"Admin retired model\","
                                + "\"status\":\"RETIRED\",\"type\":\"PLANE\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RETIRED"))
                .andReturn().getResponse().getContentAsString();
        long adminRetiredId = id(adminCreated);
        assertAuditEntry(admin, adminRetiredId, "MODEL_CREATED", "Model created", "test-admin");

        String managerCreated = mockMvc.perform(json(post("/api/models"), manager.token())
                        .content("{\"pilotId\":" + pilot + ",\"name\":\"Manager retired model\","
                                + "\"status\":\"RETIRED\",\"type\":\"DRONE\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RETIRED"))
                .andReturn().getResponse().getContentAsString();
        long managerRetiredId = id(managerCreated);
        assertAuditEntry(admin, managerRetiredId, "MODEL_CREATED", "Model created", manager.username());

        long adminUpdateId = createModel(admin, pilot, "Admin update model", "PLANE");
        mockMvc.perform(json(put("/api/models/{id}", adminUpdateId), admin)
                        .content("{\"name\":\"Admin updated retired\",\"status\":\"RETIRED\",\"type\":\"PLANE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RETIRED"));
        assertAuditEntry(admin, adminUpdateId, "MODEL_UPDATED", "Model updated", "test-admin");

        long managerUpdateId = createModel(admin, pilot, "Manager update model", "OTHER");
        mockMvc.perform(json(put("/api/models/{id}", managerUpdateId), manager.token())
                        .content("{\"name\":\"Manager updated retired\",\"status\":\"RETIRED\",\"type\":\"OTHER\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RETIRED"));
        assertAuditEntry(admin, managerUpdateId, "MODEL_UPDATED", "Model updated", manager.username());

        long statusModelId = createModel(admin, pilot, "Status transition model", "HELICOPTER");
        mockMvc.perform(json(patch("/api/models/{id}/status", statusModelId), admin)
                        .content("{\"status\":\"RETIRED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RETIRED"));
        assertAuditEntry(admin, statusModelId, "MODEL_STATUS_CHANGED",
                "Model status changed to RETIRED", "test-admin");
        for (String nextStatus : List.of("READY", "BUILDING", "MAINTENANCE_NEEDED", "CRASHED")) {
            mockMvc.perform(json(patch("/api/models/{id}/status", statusModelId), manager.token())
                            .content("{\"status\":\"" + nextStatus + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(nextStatus));
            assertAuditEntry(admin, statusModelId, "MODEL_STATUS_CHANGED",
                    "Model status changed to " + nextStatus, manager.username());
            mockMvc.perform(json(patch("/api/models/{id}/status", statusModelId), manager.token())
                            .content("{\"status\":\"RETIRED\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RETIRED"));
            assertAuditEntry(admin, statusModelId, "MODEL_STATUS_CHANGED",
                    "Model status changed to RETIRED", manager.username());
        }

        String beforeDenied = getModel(admin, adminRetiredId);
        List<?> auditBeforeDenied = auditEntries(admin, adminRetiredId);
        long totalBeforeDenied = total(get("/api/models"), admin);
        mockMvc.perform(json(post("/api/models"), unrelated.token())
                        .content("{\"pilotId\":" + pilot + ",\"name\":\"Unrelated retired create\","
                                + "\"status\":\"RETIRED\",\"type\":\"PLANE\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put("/api/models/{id}", adminRetiredId), unrelated.token())
                        .content("{\"name\":\"Unrelated update\",\"status\":\"RETIRED\",\"type\":\"PLANE\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(patch("/api/models/{id}/status", adminRetiredId), unrelated.token())
                        .content("{\"status\":\"READY\"}"))
                .andExpect(status().isForbidden());
        assertEquals(beforeDenied, getModel(admin, adminRetiredId));
        assertEquals(auditBeforeDenied, auditEntries(admin, adminRetiredId));
        assertEquals(totalBeforeDenied, total(get("/api/models"), admin));

        String beforeInvalid = getModel(admin, adminRetiredId);
        List<?> auditBeforeInvalid = auditEntries(admin, adminRetiredId);
        long totalBeforeInvalid = total(get("/api/models"), admin);
        assertStandardBadRequest(json(post("/api/models"), admin)
                        .content("{\"pilotId\":" + pilot + ",\"name\":\"Invalid create\","
                                + "\"status\":\"FLYING\",\"type\":\"PLANE\"}"),
                "Request could not be parsed", false);
        assertStandardBadRequest(json(post("/api/models"), admin)
                        .content("{\"pilotId\":" + pilot + ",\"name\":\"Missing create\",\"type\":\"PLANE\"}"),
                "Request validation failed", true);
        assertStandardBadRequest(json(put("/api/models/{id}", adminRetiredId), admin)
                        .content("{\"name\":\"Invalid update\",\"status\":\"FLYING\",\"type\":\"PLANE\"}"),
                "Request could not be parsed", false);
        assertStandardBadRequest(json(put("/api/models/{id}", adminRetiredId), admin)
                        .content("{\"name\":\"Missing update\",\"type\":\"PLANE\"}"),
                "Request validation failed", true);
        assertStandardBadRequest(json(patch("/api/models/{id}/status", adminRetiredId), admin)
                        .content("{\"status\":\"FLYING\"}"),
                "Request could not be parsed", false);
        assertStandardBadRequest(json(patch("/api/models/{id}/status", adminRetiredId), admin)
                        .content("{}"),
                "Request validation failed", true);
        assertEquals(beforeInvalid, getModel(admin, adminRetiredId));
        assertEquals(auditBeforeInvalid, auditEntries(admin, adminRetiredId));
        assertEquals(totalBeforeInvalid, total(get("/api/models"), admin));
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
        List<Long> relevantModelIds = List.of(sharedModel, unsharedModel);
        FlightStateSnapshot beforeUnmanagedActualPilotCorrection = snapshotFlightState(admin, relevantModelIds);
        String batteryAState = mockMvc.perform(json(get("/api/batteries/{id}", batteryA), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String batteryBState = mockMvc.perform(json(get("/api/batteries/{id}", batteryB), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mockMvc.perform(json(put("/api/flights/{id}", flightId), managerA.token())
                        .content(flightBody(pilotB, id(field), sharedModel, batteryB)))
                .andExpect(status().isForbidden());
        assertEquals(beforeUnmanagedActualPilotCorrection, snapshotFlightState(admin, relevantModelIds),
                "Managing another pilot associated with a shared model does not permit correction");
        assertEquals(batteryAState, mockMvc.perform(json(get("/api/batteries/{id}", batteryA), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(batteryBState, mockMvc.perform(json(get("/api/batteries/{id}", batteryB), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String flightBeforeAdminReassignment = mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<?> flightAuditBeforeAdminReassignment =
                allPageContents(admin, "/api/flights/" + flightId + "/audit");
        String batteryAStateBeforeAdminReassignment = mockMvc.perform(json(get("/api/batteries/{id}", batteryA), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String batteryBStateBeforeAdminReassignment = mockMvc.perform(json(get("/api/batteries/{id}", batteryB), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String corrected = mockMvc.perform(json(put("/api/flights/{id}", flightId), admin)
                        .content(flightBody(pilotA, id(field), sharedModel, batteryA)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(flightId))
                .andExpect(jsonPath("$.pilotId").value(pilotA))
                .andExpect(jsonPath("$.airfieldId").value(id(field)))
                .andExpect(jsonPath("$.modelId").value(sharedModel))
                .andExpect(jsonPath("$.batteryIds").isArray())
                .andExpect(jsonPath("$.batteryIds.length()").value(1))
                .andExpect(jsonPath("$.batteryIds[0]").value(batteryA))
                .andReturn().getResponse().getContentAsString();
        assertEquals(id(flightBeforeAdminReassignment), id(corrected),
                "ADMIN reassignment retains the original flight identity");
        String flightAfterAdminReassignment = mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals((Object) JsonPath.read(corrected, "$"), (Object) JsonPath.read(flightAfterAdminReassignment, "$"),
                "The full ADMIN correction response is persisted for the authoritative detail read");
        assertEquals(sharedModel, ((Number) JsonPath.read(corrected, "$.modelId")).longValue());
        assertEquals(List.of(batteryA), ((List<?>) JsonPath.read(corrected, "$.batteryIds")).stream()
                .map(value -> ((Number) value).longValue()).toList(),
                "ADMIN reassignment stores exactly the destination pilot's battery");
        assertEquals(batteryAStateBeforeAdminReassignment,
                mockMvc.perform(json(get("/api/batteries/{id}", batteryA), admin))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "ADMIN correction does not increment destination battery cycles");
        assertEquals(batteryBStateBeforeAdminReassignment,
                mockMvc.perform(json(get("/api/batteries/{id}", batteryB), admin))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "ADMIN correction does not increment the removed battery's cycles");
        List<?> flightAuditAfterAdminReassignment =
                allPageContents(admin, "/api/flights/" + flightId + "/audit");
        assertEquals(flightAuditBeforeAdminReassignment.size() + 1, flightAuditAfterAdminReassignment.size(),
                "ADMIN correction creates exactly one flight audit entry");
        List<?> newAdminCorrectionEntries = flightAuditAfterAdminReassignment.stream()
                .filter(entry -> !flightAuditBeforeAdminReassignment.contains(entry)).toList();
        assertEquals(1, newAdminCorrectionEntries.size(),
                "Exactly one new audit entry is produced by the ADMIN correction");
        assertTrue(newAdminCorrectionEntries.stream().map(entry -> (Map<?, ?>) entry)
                .anyMatch(entry -> "FLIGHT_CORRECTED".equals(entry.get("action"))
                        && "test-admin".equals(entry.get("actorUsername"))),
                "ADMIN correction audit records the authenticated administrator");
        FlightStateSnapshot beforeUnassociatedCreate = snapshotFlightState(admin, relevantModelIds);
        mockMvc.perform(json(post("/api/flights"), managerB.token())
                        .content(flightBody(pilotB, id(field), unsharedModel, batteryB)))
                .andExpect(status().isBadRequest());
        assertEquals(beforeUnassociatedCreate, snapshotFlightState(admin, relevantModelIds));

        FlightStateSnapshot beforeWrongBatteryCreate = snapshotFlightState(admin, relevantModelIds);
        mockMvc.perform(json(post("/api/flights"), managerB.token())
                        .content(flightBody(pilotB, id(field), sharedModel, batteryA)))
                .andExpect(status().isBadRequest());
        assertEquals(beforeWrongBatteryCreate, snapshotFlightState(admin, relevantModelIds));

        FlightStateSnapshot beforeUnassociatedCorrection = snapshotFlightState(admin, relevantModelIds);
        mockMvc.perform(json(put("/api/flights/{id}", flightId), admin)
                        .content(flightBody(pilotB, id(field), unsharedModel, batteryB)))
                .andExpect(status().isBadRequest());
        assertEquals(beforeUnassociatedCorrection, snapshotFlightState(admin, relevantModelIds));

        FlightStateSnapshot beforeWrongBatteryCorrection = snapshotFlightState(admin, relevantModelIds);
        mockMvc.perform(json(put("/api/flights/{id}", flightId), admin)
                        .content(flightBody(pilotB, id(field), sharedModel, batteryA)))
                .andExpect(status().isBadRequest());
        assertEquals(beforeWrongBatteryCorrection, snapshotFlightState(admin, relevantModelIds));
        mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.modelId").value(sharedModel))
                .andExpect(jsonPath("$.pilotId").value(pilotA));
    }

    @Test
    void batteryGuideWeightAndConnectionModeRoundTripWithoutChangingResourceIdentity() throws Exception {
        String admin = loginAdmin();
        long pilotId = createPilot(admin, "Guide roundtrip pilot");
        String modelBody = """
                {"pilotId":%d,"name":"Guide roundtrip model","status":"READY","type":"PLANE",
                 "batteryCompatibility":{"minCells":6,"maxCells":6,"minCapacity":2200,
                 "maxCapacity":4400,"minWeightGrams":300.25,"maxWeightGrams":400.75}}
                """.formatted(pilotId);
        String createdModel = mockMvc.perform(json(post("/api/models"), admin).content(modelBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.batteryCompatibility.minCells").value(6))
                .andExpect(jsonPath("$.batteryCompatibility.maxCells").value(6))
                .andExpect(jsonPath("$.batteryCompatibility.minCapacity").value(2200))
                .andExpect(jsonPath("$.batteryCompatibility.maxCapacity").value(4400))
                .andExpect(jsonPath("$.batteryCompatibility.minWeightGrams").value(300.25))
                .andExpect(jsonPath("$.batteryCompatibility.maxWeightGrams").value(400.75))
                .andReturn().getResponse().getContentAsString();
        long modelId = id(createdModel);
        Map<String, Object> completeGuide = Map.of("minCells", 6, "maxCells", 6, "minCapacity", 2200,
                "maxCapacity", 4400, "minWeightGrams", 300.25, "maxWeightGrams", 400.75);
        assertGuide(createdModel, "$.batteryCompatibility", completeGuide);
        mockMvc.perform(json(get("/api/models/{id}", modelId), admin))
                .andExpect(status().isOk()).andDo(result ->
                        assertGuide(result.getResponse().getContentAsString(), "$.batteryCompatibility", completeGuide));
        mockMvc.perform(json(get("/api/models?pilotId={id}", pilotId), admin))
                .andExpect(status().isOk()).andDo(result ->
                        assertGuide(result.getResponse().getContentAsString(), "$.content[0].batteryCompatibility", completeGuide));
        mockMvc.perform(json(patch("/api/models/{id}/status", modelId), admin)
                        .content("{\"status\":\"READY\"}"))
                .andExpect(status().isOk()).andDo(result ->
                        assertGuide(result.getResponse().getContentAsString(), "$.batteryCompatibility", completeGuide));
        long secondPilot = createPilot(admin, "Guide shared pilot");
        mockMvc.perform(json(post("/api/models/{id}/pilots", modelId), admin)
                        .content("{\"pilotId\":" + secondPilot + "}"))
                .andExpect(status().isOk()).andDo(result ->
                        assertGuide(result.getResponse().getContentAsString(), "$.batteryCompatibility", completeGuide));
        Map<Long, String> associatedPilots = Map.of(pilotId, "Guide roundtrip pilot",
                secondPilot, "Guide shared pilot");
        assertModelIdAndPilots(mockMvc.perform(json(get("/api/models/{id}", modelId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), modelId, associatedPilots);
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                        .file(new MockMultipartFile("file", "guide.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andDo(result ->
                        assertGuide(result.getResponse().getContentAsString(), "$.batteryCompatibility", completeGuide));
        mockMvc.perform(json(delete("/api/models/{id}/image", modelId), admin))
                .andExpect(status().isOk()).andDo(result ->
                        assertGuide(result.getResponse().getContentAsString(), "$.batteryCompatibility", completeGuide));

        String partialGuideUpdate = """
                {"name":"Guide roundtrip model","status":"READY","type":"PLANE",
                 "batteryCompatibility":{"minCells":3,"maxCells":null,"minCapacity":null,
                 "maxCapacity":2200,"minWeightGrams":null,"maxWeightGrams":null}}
                """;
        mockMvc.perform(json(put("/api/models/{id}", modelId), admin).content(partialGuideUpdate))
                .andExpect(status().isOk()).andDo(result ->
                        assertGuideModelFields(result.getResponse().getContentAsString(), modelId, associatedPilots))
                .andExpect(jsonPath("$.batteryCompatibility.minCells").value(3))
                .andExpect(jsonPath("$.batteryCompatibility.maxCells").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.batteryCompatibility.minCapacity").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.batteryCompatibility.maxCapacity").value(2200))
                .andExpect(jsonPath("$.batteryCompatibility.minWeightGrams").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.batteryCompatibility.maxWeightGrams").value(org.hamcrest.Matchers.nullValue()));
        String clearedGuide = """
                {"name":"Guide roundtrip model","status":"READY","type":"PLANE","batteryCompatibility":null}
                """;
        mockMvc.perform(json(put("/api/models/{id}", modelId), admin).content(clearedGuide))
                .andExpect(status().isOk()).andDo(result ->
                        assertGuideModelFields(result.getResponse().getContentAsString(), modelId, associatedPilots))
                .andExpect(jsonPath("$.batteryCompatibility").value(org.hamcrest.Matchers.nullValue()));
        assertClearedGuideOnAllSurfaces(admin, pilotId, modelId, associatedPilots);

        mockMvc.perform(json(put("/api/models/{id}", modelId), admin).content(partialGuideUpdate))
                .andExpect(status().isOk()).andExpect(jsonPath("$.batteryCompatibility.minCells").value(3));
        mockMvc.perform(json(put("/api/models/{id}", modelId), admin)
                        .content("{\"name\":\"Guide roundtrip model\",\"status\":\"READY\",\"type\":\"PLANE\"}"))
                .andExpect(status().isOk()).andDo(result ->
                        assertGuideModelFields(result.getResponse().getContentAsString(), modelId, associatedPilots))
                .andExpect(jsonPath("$.batteryCompatibility").value(org.hamcrest.Matchers.nullValue()));
        assertClearedGuideOnAllSurfaces(admin, pilotId, modelId, associatedPilots);

        mockMvc.perform(json(put("/api/models/{id}", modelId), admin).content(partialGuideUpdate))
                .andExpect(status().isOk()).andExpect(jsonPath("$.batteryCompatibility.minCells").value(3));
        mockMvc.perform(json(put("/api/models/{id}", modelId), admin)
                        .content("{\"name\":\"Guide roundtrip model\",\"status\":\"READY\",\"type\":\"PLANE\","
                                + "\"batteryCompatibility\":{\"minCells\":null,\"maxCells\":null,"
                                + "\"minCapacity\":null,\"maxCapacity\":null,\"minWeightGrams\":null,"
                                + "\"maxWeightGrams\":null}}"))
                .andExpect(status().isOk()).andDo(result ->
                        assertGuideModelFields(result.getResponse().getContentAsString(), modelId, associatedPilots))
                .andExpect(jsonPath("$.batteryCompatibility").value(org.hamcrest.Matchers.nullValue()));
        assertClearedGuideOnAllSurfaces(admin, pilotId, modelId, associatedPilots);
        for (String type : List.of("HELICOPTER", "DRONE", "OTHER")) {
            String typeBody = "{\"pilotId\":" + pilotId + ",\"name\":\"Guide type " + type
                    + "\",\"status\":\"READY\",\"type\":\"" + type
                    + "\",\"batteryCompatibility\":{\"minCells\":6,\"maxCells\":6,\"minCapacity\":2200,"
                    + "\"maxCapacity\":4400,\"minWeightGrams\":300.25,\"maxWeightGrams\":400.75}}";
            String typed = mockMvc.perform(json(post("/api/models"), admin).content(typeBody))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            long typedId = id(typed);
            assertGuide(typed, "$.batteryCompatibility", completeGuide);
            String clearedTyped = "{\"name\":\"Guide type " + type
                    + "\",\"status\":\"READY\",\"type\":\"" + type + "\",\"batteryCompatibility\":null}";
            mockMvc.perform(json(put("/api/models/{id}", typedId), admin).content(clearedTyped))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.batteryCompatibility").value(org.hamcrest.Matchers.nullValue()))
                    .andExpect(jsonPath("$.type").value(type))
                    .andExpect(jsonPath("$.pilots[0].id").value(pilotId));
        }

        long firstBattery = createBatteryWithWeight(admin, pilotId, "Guide battery one", 3, 2200, "180.25");
        long secondBattery = createBatteryWithWeight(admin, pilotId, "Guide battery two", 4, 2000, "190.5");
        String batteryBeforeClear = mockMvc.perform(json(get("/api/batteries/{id}", firstBattery), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.weightGrams").value(180.25))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(json(get("/api/batteries?size=100"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[?(@.id=="
                        + firstBattery + ")].weightGrams").value(org.hamcrest.Matchers.hasItem(180.25)));
        mockMvc.perform(json(put("/api/batteries/{id}", firstBattery), admin)
                        .content(batteryBody(pilotId, "Guide battery one", 3, 2200, "null")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.weightGrams").value(org.hamcrest.Matchers.nullValue()));
        assertTrue(JsonPath.read(batteryBeforeClear, "$.weightGrams") instanceof Number);
        mockMvc.perform(json(get("/api/batteries/{id}", firstBattery), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.weightGrams").value(org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(json(put("/api/batteries/{id}", firstBattery), admin)
                        .content(batteryBody(pilotId, "Guide battery one", 3, 2200, "180.25")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.weightGrams").value(180.25));
        mockMvc.perform(json(put("/api/batteries/{id}", firstBattery), admin)
                        .content(batteryBodyWithoutWeight(pilotId, "Guide battery one", 3, 2200)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.weightGrams").value(org.hamcrest.Matchers.nullValue()));
        String afterWeightOmission = mockMvc.perform(json(get("/api/batteries/{id}", firstBattery), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Map<String, Object> omittedWeightRecord = JsonPath.read(afterWeightOmission, "$");
        assertTrue(omittedWeightRecord.containsKey("weightGrams"));
        assertEquals(null, omittedWeightRecord.get("weightGrams"));
        String batteryPageAfterOmission = mockMvc.perform(json(get("/api/batteries?size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> batteryPageMatches = JsonPath.read(batteryPageAfterOmission,
                "$.content[?(@.id==" + firstBattery + ")]");
        assertEquals(1, batteryPageMatches.size());
        assertTrue(batteryPageMatches.getFirst().containsKey("weightGrams"));
        assertEquals(null, batteryPageMatches.getFirst().get("weightGrams"));

        String airfield = createAirfield(admin);
        String baseFlight = "{\"pilotId\":" + pilotId + ",\"airfieldId\":" + id(airfield)
                + ",\"modelId\":" + modelId + ",\"batteryIds\":[" + firstBattery + "," + secondBattery
                + "],\"takeoffAt\":\"2025-01-01T10:00:00Z\",\"durationSeconds\":60";
        mockMvc.perform(json(put("/api/models/{id}", modelId), admin)
                        .content("{\"name\":\"Guide roundtrip model\",\"status\":\"READY\",\"type\":\"PLANE\","
                                + "\"batteryCompatibility\":{\"minCells\":8,\"maxCells\":8,"
                                + "\"minCapacity\":3000,\"maxCapacity\":4000,"
                                + "\"minWeightGrams\":500,\"maxWeightGrams\":600}}"))
                .andExpect(status().isOk());
        String series = mockMvc.perform(json(post("/api/flights"), admin)
                        .content(baseFlight + ",\"batteryConnectionMode\":\"SERIES\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.batteryConnectionMode").value("SERIES"))
                .andReturn().getResponse().getContentAsString();
        long flightId = id(series);
        String legacy = mockMvc.perform(json(post("/api/flights"), admin)
                        .content(baseFlight.replace("2025-01-01T10:00:00Z", "2025-01-01T10:01:00Z") + "}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.batteryConnectionMode").value(org.hamcrest.Matchers.nullValue()))
                .andReturn().getResponse().getContentAsString();
        long legacyFlightId = id(legacy);
        mockMvc.perform(json(post("/api/flights"), admin)
                        .content(baseFlight.replace("2025-01-01T10:00:00Z", "2025-01-01T10:02:00Z")
                                + ",\"batteryConnectionMode\":null}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.batteryConnectionMode").value(org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(json(put("/api/flights/{id}", flightId), admin)
                        .content(baseFlight + ",\"batteryConnectionMode\":\"PARALLEL\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(flightId))
                .andExpect(jsonPath("$.batteryConnectionMode").value("PARALLEL"));
        mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.batteryConnectionMode").value("PARALLEL"));
        String flightPage = mockMvc.perform(json(get("/api/flights?size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> legacyFlights = JsonPath.read(flightPage,
                "$.content[?(@.id==" + legacyFlightId + ")]");
        assertEquals(1, legacyFlights.size());
        assertTrue(legacyFlights.getFirst().containsKey("batteryConnectionMode"));
        assertEquals(null, legacyFlights.getFirst().get("batteryConnectionMode"));
        mockMvc.perform(json(post("/api/flights"), admin)
                        .content(baseFlight + ",\"batteryConnectionMode\":\"UNKNOWN\"}"))
                .andExpect(status().isBadRequest());
        String flightBeforeGuideChange = mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<?> flightAuditBeforeGuideChange = allPageContents(admin, "/api/flights/" + flightId + "/audit");
        List<?> modelAuditBeforeGuideChange = auditEntries(admin, modelId);
        List<?> batteryAuditBeforeGuideChange = auditEntries(admin, "batteries", firstBattery);
        String batteryBeforeGuideChange = mockMvc.perform(json(get("/api/batteries/{id}", firstBattery), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mockMvc.perform(json(put("/api/models/{id}", modelId), admin)
                        .content("{\"name\":\"Guide roundtrip model\",\"status\":\"READY\",\"type\":\"PLANE\","
                                + "\"batteryCompatibility\":{\"minCells\":7,\"maxCells\":null,"
                                + "\"minCapacity\":null,\"maxCapacity\":null,"
                                + "\"minWeightGrams\":null,\"maxWeightGrams\":null}}"))
                .andExpect(status().isOk());
        mockMvc.perform(json(put("/api/batteries/{id}", firstBattery), admin)
                        .content(batteryBody(pilotId, "Guide battery one", 3, 2200, "210.5")))
                .andExpect(status().isOk());
        String flightAfterGuideChange = mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals((Object) JsonPath.read(flightBeforeGuideChange, "$"),
                (Object) JsonPath.read(flightAfterGuideChange, "$"));
        assertEquals(flightAuditBeforeGuideChange, allPageContents(admin, "/api/flights/" + flightId + "/audit"));
        assertTrue(auditEntries(admin, modelId).containsAll(modelAuditBeforeGuideChange));
        assertTrue(auditEntries(admin, "batteries", firstBattery).containsAll(batteryAuditBeforeGuideChange));
        assertEquals((Object) JsonPath.read(batteryBeforeGuideChange, "$.cycles"),
                JsonPath.read(mockMvc.perform(json(get("/api/batteries/{id}", firstBattery), admin))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.cycles"));
    }

    @Test
    void acceptedDecimalGuideBoundsAndBatteryWeightsRoundTripExactlyThroughHttp() throws Exception {
        String admin = loginAdmin();
        long pilotId = createPilot(admin, "Decimal guide pilot");
        String createModelBody = """
                {"pilotId":%d,"name":"Decimal guide model","status":"READY","type":"PLANE",
                 "batteryCompatibility":{"minCapacity":0.015,"maxCapacity":0.025,
                 "minWeightGrams":0.0000001,"maxWeightGrams":0.0000002}}
                """.formatted(pilotId);
        Map<String, Object> initialGuide = new java.util.LinkedHashMap<>();
        initialGuide.put("minCells", null);
        initialGuide.put("maxCells", null);
        initialGuide.put("minCapacity", new java.math.BigDecimal("0.015"));
        initialGuide.put("maxCapacity", new java.math.BigDecimal("0.025"));
        initialGuide.put("minWeightGrams", new java.math.BigDecimal("0.0000001"));
        initialGuide.put("maxWeightGrams", new java.math.BigDecimal("0.0000002"));
        String createdModel = mockMvc.perform(json(post("/api/models"), admin).content(createModelBody))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long modelId = id(createdModel);
        assertGuide(createdModel, "$.batteryCompatibility", initialGuide);
        assertDecimal(createdModel, "$.batteryCompatibility.minCapacity", "0.015");
        assertDecimal(createdModel, "$.batteryCompatibility.minWeightGrams", "0.0000001");
        assertGuide(getModel(admin, modelId), "$.batteryCompatibility", initialGuide);
        String initialModelPage = mockMvc.perform(json(get("/api/models?pilotId={id}&size=100", pilotId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertGuide(initialModelPage, "$.content[0].batteryCompatibility", initialGuide);

        String updateModelBody = """
                {"name":"Decimal guide model","status":"READY","type":"PLANE",
                 "batteryCompatibility":{"minCapacity":0.035,"maxCapacity":0.045,
                 "minWeightGrams":0.0000003,"maxWeightGrams":0.0000004}}
                """;
        Map<String, Object> updatedGuide = new java.util.LinkedHashMap<>();
        updatedGuide.put("minCells", null);
        updatedGuide.put("maxCells", null);
        updatedGuide.put("minCapacity", new java.math.BigDecimal("0.035"));
        updatedGuide.put("maxCapacity", new java.math.BigDecimal("0.045"));
        updatedGuide.put("minWeightGrams", new java.math.BigDecimal("0.0000003"));
        updatedGuide.put("maxWeightGrams", new java.math.BigDecimal("0.0000004"));
        String updatedModel = mockMvc.perform(json(put("/api/models/{id}", modelId), admin)
                        .content(updateModelBody))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertGuide(updatedModel, "$.batteryCompatibility", updatedGuide);
        assertDecimal(updatedModel, "$.batteryCompatibility.minCapacity", "0.035");
        assertDecimal(updatedModel, "$.batteryCompatibility.minWeightGrams", "0.0000003");
        assertGuide(getModel(admin, modelId), "$.batteryCompatibility", updatedGuide);
        String updatedModelPage = mockMvc.perform(json(get("/api/models?pilotId={id}&size=100", pilotId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertGuide(updatedModelPage, "$.content[0].batteryCompatibility", updatedGuide);

        String createdBattery = mockMvc.perform(json(post("/api/batteries"), admin)
                        .content(batteryBody(pilotId, "Decimal guide pack", 1, 1500, "0.0000001")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long batteryId = id(createdBattery);
        assertDecimal(createdBattery, "$.weightGrams", "0.0000001");
        assertDecimal(mockMvc.perform(json(get("/api/batteries/{id}", batteryId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.weightGrams", "0.0000001");
        String batteryPage = mockMvc.perform(json(get("/api/batteries?size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertDecimalInPage(batteryPage, batteryId, "weightGrams", "0.0000001");

        String updatedBattery = mockMvc.perform(json(put("/api/batteries/{id}", batteryId), admin)
                        .content(batteryBody(pilotId, "Decimal guide pack", 1, 1500, "0.0000002")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertDecimal(updatedBattery, "$.weightGrams", "0.0000002");
        assertDecimal(mockMvc.perform(json(get("/api/batteries/{id}", batteryId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.weightGrams", "0.0000002");
        String updatedBatteryPage = mockMvc.perform(json(get("/api/batteries?size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertDecimalInPage(updatedBatteryPage, batteryId, "weightGrams", "0.0000002");
    }

    @Test
    void guideAndWeightValidationRejectInvalidValuesOnCreateAndUpdate() throws Exception {
        String admin = loginAdmin();
        long pilotId = createPilot(admin, "Guide validation pilot");
        long modelId = createModel(admin, pilotId, "Guide validation model", "PLANE");
        Map<String, Object> initialGuide = Map.of("minCells", 3, "maxCells", 6,
                "minCapacity", 2200, "maxCapacity", 4400, "minWeightGrams", 100, "maxWeightGrams", 500);
        String initialGuideJson = "{\"minCells\":3,\"maxCells\":6,\"minCapacity\":2200,\"maxCapacity\":4400,"
                + "\"minWeightGrams\":100,\"maxWeightGrams\":500}";
        mockMvc.perform(json(put("/api/models/{id}", modelId), admin)
                        .content("{\"name\":\"Guide validation model\",\"status\":\"READY\",\"type\":\"PLANE\","
                                + "\"batteryCompatibility\":" + initialGuideJson + "}"))
                .andExpect(status().isOk());
        List<?> modelAuditBefore = auditEntries(admin, modelId);
        long batteryId = createBatteryWithWeight(admin, pilotId, "Guide validation battery", 3, 2200, "180.25");
        List<?> batteryAuditBefore = auditEntries(admin, "batteries", batteryId);
        List<String[]> invalidGuides = List.of(
                new String[]{"{\"minCells\":0}", "batteryCompatibility.minCells"},
                new String[]{"{\"minCells\":1.5}", "batteryCompatibility.minCells"},
                new String[]{"{\"minCells\":2147483648}", "batteryCompatibility.minCells"},
                new String[]{"{\"maxCells\":2147483648}", "batteryCompatibility.maxCells"},
                new String[]{"{\"maxCells\":0}", "batteryCompatibility.maxCells"},
                new String[]{"{\"maxCells\":1.5}", "batteryCompatibility.maxCells"},
                new String[]{"{\"minCapacity\":0.009}", "batteryCompatibility.minCapacity"},
                new String[]{"{\"maxCapacity\":0.009}", "batteryCompatibility.maxCapacity"},
                new String[]{"{\"minWeightGrams\":0}", "batteryCompatibility.minWeightGrams"},
                new String[]{"{\"maxWeightGrams\":0}", "batteryCompatibility.maxWeightGrams"},
                new String[]{"{\"minWeightGrams\":-1}", "batteryCompatibility.minWeightGrams"},
                new String[]{"{\"maxWeightGrams\":-1}", "batteryCompatibility.maxWeightGrams"},
                new String[]{"{\"minCells\":7,\"maxCells\":6}", "batteryCompatibility.minCells"},
                new String[]{"{\"minCapacity\":4400,\"maxCapacity\":2200}", "batteryCompatibility.minCapacity"},
                new String[]{"{\"minWeightGrams\":500,\"maxWeightGrams\":100}",
                        "batteryCompatibility.minWeightGrams"});
        for (String[] invalid : invalidGuides) {
            String guide = invalid[0];
            String expectedField = invalid[1];
            String body = "{\"pilotId\":" + pilotId + ",\"name\":\"Invalid guide\",\"status\":\"READY\","
                    + "\"type\":\"PLANE\",\"batteryCompatibility\":" + guide + "}";
            var createResult = mockMvc.perform(json(post("/api/models"), admin).content(body)).andReturn();
            assertEquals(400, createResult.getResponse().getStatus(),
                    "Create accepted invalid guide " + guide);
            assertTrue(JsonPath.<Map<String, Object>>read(createResult.getResponse().getContentAsString(),
                    "$.fieldErrors").containsKey(expectedField), "Create field error: " + expectedField);
            var updateResult = mockMvc.perform(json(put("/api/models/{id}", modelId), admin)
                            .content("{\"name\":\"Guide validation model\",\"status\":\"READY\","
                                    + "\"type\":\"PLANE\",\"batteryCompatibility\":" + guide + "}"))
                    .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
            assertTrue(JsonPath.<Map<String, Object>>read(updateResult, "$.fieldErrors").containsKey(expectedField),
                    "Update field error: " + expectedField);
            String unchanged = mockMvc.perform(json(get("/api/models/{id}", modelId), admin))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertGuide(unchanged, "$.batteryCompatibility", initialGuide);
            assertEquals(modelAuditBefore, auditEntries(admin, modelId));
        }
        for (String weight : List.of("0", "-1")) {
            String createBody = batteryBody(pilotId, "Invalid battery", 3, 2200, weight);
            String createError = mockMvc.perform(json(post("/api/batteries"), admin).content(createBody))
                    .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
            assertTrue(JsonPath.<Map<String, Object>>read(createError, "$.fieldErrors").containsKey("weightGrams"));
            String updateError = mockMvc.perform(json(put("/api/batteries/{id}", batteryId), admin).content(createBody))
                    .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
            assertTrue(JsonPath.<Map<String, Object>>read(updateError, "$.fieldErrors").containsKey("weightGrams"));
            mockMvc.perform(json(get("/api/batteries/{id}", batteryId), admin))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.weightGrams").value(180.25));
            assertEquals(batteryAuditBefore, auditEntries(admin, "batteries", batteryId));
        }
    }

    @Test
    void flightConnectionModesRoundTripAcrossCreateCorrectGetAndListWithStableAudit() throws Exception {
        String admin = loginAdmin();
        long pilotId = createPilot(admin, "Mode matrix pilot");
        long modelId = createModel(admin, pilotId, "Mode matrix model", "DRONE");
        long batteryOne = createBatteryWithWeight(admin, pilotId, "Mode matrix pack one", 3, 2200, "180");
        long batteryTwo = createBatteryWithWeight(admin, pilotId, "Mode matrix pack two", 3, 2200, "190");
        String airfield = createAirfield(admin);
        long airfieldId = id(airfield);
        List<String> modes = List.of("SERIES", "PARALLEL", "null");
        Map<String, Long> flightIds = new java.util.LinkedHashMap<>();

        for (String mode : modes) {
            String body = modeFlightBody(pilotId, airfieldId, modelId, batteryOne, batteryTwo, mode, mode);
            String created = mockMvc.perform(json(post("/api/flights"), admin).content(body))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            assertConnectionMode(created, mode);
            long flightId = id(created);
            flightIds.put(mode, flightId);
            String fetched = mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertConnectionMode(fetched, mode);

            String otherMode = "null".equals(mode) ? "SERIES" : "null";
            mockMvc.perform(json(put("/api/flights/{id}", flightId), admin)
                            .content(modeFlightBody(pilotId, airfieldId, modelId, batteryOne, batteryTwo, otherMode, mode)))
                    .andExpect(status().isOk());
            List<?> auditBeforeCorrection = allPageContents(admin, "/api/flights/" + flightId + "/audit");
            var corrected = mockMvc.perform(json(put("/api/flights/{id}", flightId), admin).content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(flightId))
                    .andReturn().getResponse().getContentAsString();
            assertConnectionMode(corrected, mode);
            assertEquals(flightId, id(corrected), "Correction preserves identity for " + mode);
            List<?> correctionAudit = allPageContents(admin, "/api/flights/" + flightId + "/audit");
            assertEquals(auditBeforeCorrection.size() + 1, correctionAudit.size());
            List<?> newAudit = correctionAudit.stream().filter(entry -> !auditBeforeCorrection.contains(entry)).toList();
            assertEquals(1, newAudit.size(), "One new correction audit for " + mode);
            Map<?, ?> correctionEntry = (Map<?, ?>) newAudit.getFirst();
            assertEquals("FLIGHT_CORRECTED", correctionEntry.get("action"));
            assertEquals("test-admin", correctionEntry.get("actorUsername"));
            fetched = mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertConnectionMode(fetched, mode);
        }

        String flightPage = mockMvc.perform(json(get("/api/flights?size=100"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (String mode : modes) {
            long flightId = flightIds.get(mode);
            List<Map<String, Object>> records = JsonPath.read(flightPage,
                    "$.content[?(@.id==" + flightId + ")]");
            assertEquals(1, records.size(), "List result for " + mode);
            assertTrue(records.getFirst().containsKey("batteryConnectionMode"));
            assertEquals("null".equals(mode) ? null : mode, records.getFirst().get("batteryConnectionMode"));
        }

        long seriesId = flightIds.get("SERIES");
        String beforeInvalid = mockMvc.perform(json(get("/api/flights/{id}", seriesId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<?> auditBeforeInvalid = allPageContents(admin, "/api/flights/" + seriesId + "/audit");
        FlightStateSnapshot beforeInvalidState = snapshotFlightState(admin, List.of(modelId));
        mockMvc.perform(json(post("/api/flights"), admin)
                        .content(modeFlightBody(pilotId, airfieldId, modelId, batteryOne, batteryTwo, "UNKNOWN")))
                .andExpect(status().isBadRequest());
        assertEquals(beforeInvalidState, snapshotFlightState(admin, List.of(modelId)));
        mockMvc.perform(json(put("/api/flights/{id}", seriesId), admin)
                        .content(modeFlightBody(pilotId, airfieldId, modelId, batteryOne, batteryTwo, "UNKNOWN")))
                .andExpect(status().isBadRequest());
        String afterInvalid = mockMvc.perform(json(get("/api/flights/{id}", seriesId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(beforeInvalid, afterInvalid);
        assertEquals(auditBeforeInvalid, allPageContents(admin, "/api/flights/" + seriesId + "/audit"));
        assertEquals(beforeInvalidState, snapshotFlightState(admin, List.of(modelId)));
        for (long batteryId : List.of(batteryOne, batteryTwo)) {
            mockMvc.perform(json(get("/api/batteries/{id}", batteryId), admin))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.cycles").value(0));
        }
    }

    @Test
    void independentlyOptionalGuideBoundsAndInt32EqualityPersistThroughCreateAndUpdate() throws Exception {
        String admin = loginAdmin();
        long pilotId = createPilot(admin, "Independent guide bounds pilot");
        for (Map.Entry<String, Number> bound : Map.<String, Number>of(
                "minCells", 2147483647, "maxCells", 2147483647, "minCapacity", 0.01,
                "maxCapacity", 0.01, "minWeightGrams", 0.1, "maxWeightGrams", 0.1).entrySet()) {
            String guide = "{\"" + bound.getKey() + "\":" + bound.getValue() + "}";
            String created = mockMvc.perform(json(post("/api/models"), admin)
                            .content("{\"pilotId\":" + pilotId + ",\"name\":\"One bound\","
                                    + "\"status\":\"READY\",\"type\":\"OTHER\",\"batteryCompatibility\":" + guide + "}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            long modelId = id(created);
            Map<String, Object> expected = new java.util.LinkedHashMap<>();
            for (String field : List.of("minCells", "maxCells", "minCapacity", "maxCapacity",
                    "minWeightGrams", "maxWeightGrams")) expected.put(field, null);
            expected.put(bound.getKey(), bound.getValue());
            assertGuide(created, "$.batteryCompatibility", expected);
            assertGuide(getModel(admin, modelId), "$.batteryCompatibility", expected);
            mockMvc.perform(json(put("/api/models/{id}", modelId), admin)
                            .content("{\"name\":\"One bound\",\"status\":\"READY\",\"type\":\"OTHER\","
                                    + "\"batteryCompatibility\":" + guide + "}"))
                    .andExpect(status().isOk());
            assertGuide(getModel(admin, modelId), "$.batteryCompatibility", expected);
        }
    }

    private void assertGuideModelFields(String json, long modelId, Map<Long, String> pilots) {
        assertModelIdAndPilots(json, modelId, pilots);
        Map<String, Object> model = JsonPath.read(json, "$");
        assertEquals("Guide roundtrip model", model.get("name"));
        assertEquals("PLANE", model.get("type"));
        assertEquals("READY", model.get("status"));
        assertTrue(model.containsKey("buildDate"));
        assertEquals(null, model.get("buildDate"));
        assertEquals("/api/models/" + modelId + "/image", model.get("imageUrl"));
    }

    private void assertClearedGuideOnAllSurfaces(String admin, long pilotId, long modelId,
            Map<Long, String> associatedPilots) throws Exception {
        String detail = getModel(admin, modelId);
        assertGuideModelFields(detail, modelId, associatedPilots);
        assertNullGuide(detail);

        String page = mockMvc.perform(json(get("/api/models?pilotId={id}&size=100", pilotId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> matches = JsonPath.read(page, "$.content[?(@.id==" + modelId + ")]");
        assertEquals(1, matches.size());
        Map<?, ?> model = matches.getFirst();
        assertNullGuide(model);
        assertEquals("Guide roundtrip model", model.get("name"));
        assertEquals("PLANE", model.get("type"));
        assertEquals("READY", model.get("status"));
        assertModelIdAndPilots(JsonPath.parse(model).jsonString(), modelId, associatedPilots);
    }

    private void assertNullGuide(String json) {
        Map<?, ?> model = JsonPath.read(json, "$");
        assertNullGuide(model);
    }

    private void assertNullGuide(Map<?, ?> model) {
        assertTrue(model.containsKey("batteryCompatibility"));
        assertEquals(null, model.get("batteryCompatibility"));
    }

    @Test
    void guideAndWeightMutationsKeepExistingManagerBoundaries() throws Exception {
        String admin = loginAdmin();
        Registered manager = registerUser();
        Registered unrelatedManager = registerUser();
        Registered viewerRegistration = registerUser();
        setRole(admin, viewerRegistration.userId(), "VIEWER");
        Registered viewer = new Registered(viewerRegistration.username(),
                loginUser(viewerRegistration.username()), viewerRegistration.userId());
        long managedPilot = createPilot(admin, "Managed guide owner");
        long otherPilot = createPilot(admin, "Unrelated guide owner");
        assignManager(admin, managedPilot, manager.userId());
        assignManager(admin, otherPilot, unrelatedManager.userId());
        String guide = "{\"minCells\":3,\"maxCells\":6,\"minCapacity\":2200,\"maxCapacity\":4400,"
                + "\"minWeightGrams\":100,\"maxWeightGrams\":500}";
        String model = mockMvc.perform(json(post("/api/models"), manager.token())
                        .content("{\"pilotId\":" + managedPilot + ",\"name\":\"Managed guide model\","
                                + "\"status\":\"READY\",\"type\":\"PLANE\",\"batteryCompatibility\":" + guide + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long modelId = id(model);
        long batteryId = createBatteryWithWeight(manager.token(), managedPilot, "Managed weighted battery",
                3, 2200, "180.25");
        String modelUpdate = "{\"name\":\"Manager guide update\",\"status\":\"READY\",\"type\":\"PLANE\","
                + "\"batteryCompatibility\":{\"minCells\":4,\"maxCells\":7,\"minCapacity\":2300,"
                + "\"maxCapacity\":4500,\"minWeightGrams\":120,\"maxWeightGrams\":550}}";
        mockMvc.perform(json(put("/api/models/{id}", modelId), manager.token()).content(modelUpdate))
                .andExpect(status().isOk()).andExpect(jsonPath("$.batteryCompatibility.minCells").value(4));
        mockMvc.perform(json(put("/api/batteries/{id}", batteryId), manager.token())
                        .content(batteryBody(managedPilot, "Managed weighted battery", 3, 2200, "181.5")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.weightGrams").value(181.5));

        String modelBeforeDenied = getModel(admin, modelId);
        String batteryBeforeDenied = mockMvc.perform(json(get("/api/batteries/{id}", batteryId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<?> modelAuditBeforeDenied = auditEntries(admin, modelId);
        List<?> batteryAuditBeforeDenied = auditEntries(admin, "batteries", batteryId);
        for (String deniedToken : List.of(unrelatedManager.token(), viewer.token())) {
            mockMvc.perform(json(put("/api/models/{id}", modelId), deniedToken).content(modelUpdate))
                    .andExpect(status().isForbidden());
            mockMvc.perform(json(put("/api/batteries/{id}", batteryId), deniedToken)
                            .content(batteryBody(managedPilot, "Denied battery update", 3, 2200, "250")))
                    .andExpect(status().isForbidden());
        }
        assertEquals(modelBeforeDenied, getModel(admin, modelId));
        assertEquals(batteryBeforeDenied, mockMvc.perform(json(get("/api/batteries/{id}", batteryId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(modelAuditBeforeDenied, auditEntries(admin, modelId));
        assertEquals(batteryAuditBeforeDenied, auditEntries(admin, "batteries", batteryId));
        mockMvc.perform(json(get("/api/models/{id}", modelId), viewer.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.batteryCompatibility.minCells").value(4));
    }

    private long createPilot(String token, String name) throws Exception {
        String result = mockMvc.perform(json(post("/api/pilots"), token)
                        .content("{\"name\":\"" + name + "\",\"description\":\"\",\"registration\":null}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(result);
    }

    private String createModelResponse(String token, long pilotId, String name, String type) throws Exception {
        return mockMvc.perform(json(post("/api/models"), token)
                        .content("{\"pilotId\":" + pilotId + ",\"name\":\"" + name
                                + "\",\"buildDate\":\"2024-01-01\",\"status\":\"READY\",\"type\":\"" + type + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private long createModel(String token, long pilotId, String name, String type) throws Exception {
        String result = createModelResponse(token, pilotId, name, type);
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

    private void assertGuide(String json, String path, Map<String, Object> expected) {
        Map<?, ?> actual = JsonPath.read(json, path);
        assertEquals(expected.keySet(), actual.keySet(), "Guide properties at " + path);
        expected.forEach((field, value) -> {
            Object actualValue = actual.get(field);
            if (value instanceof Number expectedNumber && actualValue instanceof Number actualNumber) {
                assertEquals(0, new java.math.BigDecimal(actualNumber.toString())
                        .compareTo(new java.math.BigDecimal(expectedNumber.toString())), field + " at " + path);
            } else {
                assertEquals(value, actualValue, field + " at " + path);
            }
        });
    }

    private void assertDecimal(String json, String path, String expected) {
        Object value = JsonPath.read(json, path);
        assertTrue(value instanceof Number, path + " must be a JSON number");
        assertEquals(0, new java.math.BigDecimal(value.toString())
                .compareTo(new java.math.BigDecimal(expected)), path);
    }

    private void assertDecimalInPage(String json, long id, String field, String expected) {
        List<Map<String, Object>> records = JsonPath.read(json, "$.content[?(@.id==" + id + ")]");
        assertEquals(1, records.size(), "Expected record " + id + " on the page");
        assertTrue(records.getFirst().containsKey(field), field + " must be present");
        Object value = records.getFirst().get(field);
        assertTrue(value instanceof Number, field + " must be a JSON number");
        assertEquals(0, new java.math.BigDecimal(value.toString())
                .compareTo(new java.math.BigDecimal(expected)), field);
    }

    private void assertConnectionMode(String json, String expected) {
        Map<?, ?> flight = JsonPath.read(json, "$");
        assertTrue(flight.containsKey("batteryConnectionMode"));
        assertEquals("null".equals(expected) ? null : expected, flight.get("batteryConnectionMode"));
    }

    private void assertModelIdAndPilots(String modelJson, long expectedModelId, Map<Long, String> expectedPilots) {
        assertEquals(expectedModelId, ((Number) JsonPath.read(modelJson, "$.id")).longValue());
        List<?> summaries = JsonPath.read(modelJson, "$.pilots");
        List<Long> actualIds = new ArrayList<>();
        List<String> actualNames = new ArrayList<>();
        for (Object summary : summaries) {
            Map<?, ?> fields = (Map<?, ?>) summary;
            assertEquals(java.util.Set.of("id", "name"), fields.keySet());
            assertTrue(fields.get("id") instanceof Number);
            assertTrue(fields.get("name") instanceof String);
            actualIds.add(((Number) fields.get("id")).longValue());
            actualNames.add((String) fields.get("name"));
        }
        List<Long> expectedIds = expectedPilots.keySet().stream().sorted().toList();
        assertEquals(expectedIds, actualIds);
        assertEquals(expectedIds.stream().map(expectedPilots::get).toList(), actualNames);
    }

    private void assertFilteredModel(String token, long pilotId, long modelId, Map<Long, String> expectedPilots)
            throws Exception {
        String response = mockMvc.perform(json(get("/api/models?pilotId={id}&size=100", pilotId), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> matches = JsonPath.read(response,
                "$.content[?(@.id==" + modelId + ")]");
        assertEquals(1, matches.size());
        Map<?, ?> model = matches.getFirst();
        assertModelIdAndPilots(JsonPath.parse(model).jsonString(), modelId, expectedPilots);
    }

    private void assertModelPage(String token, String path, List<Long> expectedIds, int expectedTotal,
            int expectedPages) throws Exception {
        String response = mockMvc.perform(json(get(path), token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(expectedTotal))
                .andExpect(jsonPath("$.totalPages").value(expectedPages))
                .andReturn().getResponse().getContentAsString();
        assertPageIds(response, expectedIds);
    }

    private void assertPageIds(String response, List<Long> expectedIds) {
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

    private List<?> allPageContents(String token, String path) throws Exception {
        List<Object> contents = new ArrayList<>();
        int page = 0;
        int totalPages;
        do {
            String separator = path.contains("?") ? "&" : "?";
            String response = mockMvc.perform(json(get(path + separator + "page=" + page + "&size=100"), token))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            contents.addAll(JsonPath.read(response, "$.content"));
            totalPages = ((Number) JsonPath.read(response, "$.totalPages")).intValue();
            page++;
        } while (page < totalPages);
        return contents;
    }

    private FlightStateSnapshot snapshotFlightState(String token, List<Long> modelIds) throws Exception {
        List<?> flightCollection = allPageContents(token, "/api/flights?size=100");
        Map<Long, String> flightRecords = new java.util.LinkedHashMap<>();
        Map<Long, List<?>> flightAudits = new java.util.LinkedHashMap<>();
        for (Object value : flightCollection) {
            long flightId = ((Number) ((Map<?, ?>) value).get("id")).longValue();
            String record = mockMvc.perform(json(get("/api/flights/{id}", flightId), token))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            flightRecords.put(flightId, record);
            flightAudits.put(flightId, allPageContents(token, "/api/flights/" + flightId + "/audit"));
        }
        Map<Long, List<?>> modelAudits = new java.util.LinkedHashMap<>();
        for (Long modelId : modelIds) {
            modelAudits.put(modelId, allPageContents(token, "/api/models/" + modelId + "/audit"));
        }
        return new FlightStateSnapshot(flightCollection, flightRecords, flightAudits, modelAudits);
    }

    private void assertAuditAction(String token, long modelId, String action, String actor) throws Exception {
        List<?> entries = auditEntries(token, modelId);
        assertTrue(entries.stream().map(entry -> (Map<?, ?>) entry)
                .anyMatch(entry -> action.equals(entry.get("action")) && actor.equals(entry.get("actorUsername"))));
    }

    private void assertAuditEntry(String token, long modelId, String action, String summary, String actor)
            throws Exception {
        List<?> entries = auditEntries(token, modelId);
        assertTrue(entries.stream().map(entry -> (Map<?, ?>) entry)
                        .anyMatch(entry -> action.equals(entry.get("action"))
                                && summary.equals(entry.get("summary"))
                                && actor.equals(entry.get("actorUsername"))),
                "Missing audit entry " + action + " / " + summary + " / " + actor);
    }

    private void assertStandardBadRequest(MockHttpServletRequestBuilder request, String expectedMessage,
            boolean expectsStatusFieldError) throws Exception {
        var result = mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").isString())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value(expectedMessage))
                .andExpect(jsonPath("$.fieldErrors").isMap());
        if (expectsStatusFieldError) {
            result.andExpect(jsonPath("$.fieldErrors.status").exists());
        }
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

    private long createBatteryWithWeight(String token, long pilotId, String name, int cells, int capacity,
            String weight) throws Exception {
        String response = mockMvc.perform(json(post("/api/batteries"), token)
                        .content(batteryBody(pilotId, name, cells, capacity, weight)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.weightGrams").value(Double.parseDouble(weight)))
                .andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private String batteryBody(long pilotId, String name, int cells, int capacity, String weight) {
        String weightValue = "null".equals(weight) ? "null" : weight;
        return "{\"pilotId\":" + pilotId + ",\"name\":\"" + name + "\",\"cellCount\":" + cells
                + ",\"capacity\":" + capacity + ",\"cRating\":20,\"purchaseDate\":\"2024-01-01\","
                + "\"weightGrams\":" + weightValue + "}";
    }

    private String batteryBodyWithoutWeight(long pilotId, String name, int cells, int capacity) {
        return "{\"pilotId\":" + pilotId + ",\"name\":\"" + name + "\",\"cellCount\":" + cells
                + ",\"capacity\":" + capacity + ",\"cRating\":20,\"purchaseDate\":\"2024-01-01\"}";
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
                        .content("{\"name\":\"" + username + "\",\"username\":\"" + username
                                + "\",\"email\":\"synthetic-" + username + "@example.org\",\"password\":\"PilotPassword123!\"}"))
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

    private String modeFlightBody(long pilotId, long airfieldId, long modelId, long firstBattery,
            long secondBattery, String mode) {
        return modeFlightBody(pilotId, airfieldId, modelId, firstBattery, secondBattery, mode, mode);
    }

    private String modeFlightBody(long pilotId, long airfieldId, long modelId, long firstBattery,
            long secondBattery, String mode, String takeoffMode) {
        String suffix = "null".equals(mode) ? ",\"batteryConnectionMode\":null"
                : "UNKNOWN".equals(mode) ? ",\"batteryConnectionMode\":\"UNKNOWN\""
                    : ",\"batteryConnectionMode\":\"" + mode + "\"";
        return "{\"pilotId\":" + pilotId + ",\"airfieldId\":" + airfieldId + ",\"modelId\":" + modelId
                + ",\"batteryIds\":[" + firstBattery + "," + secondBattery
                + "],\"takeoffAt\":\"2025-01-01T10:"
                + ("SERIES".equals(takeoffMode) ? "00" : "PARALLEL".equals(takeoffMode) ? "01" : "02")
                + ":00Z\",\"durationSeconds\":60" + suffix + "}";
    }

    private record Registered(String username, String token, Long userId) {
    }

    private record FlightStateSnapshot(List<?> flights, Map<Long, String> flightRecords,
            Map<Long, List<?>> flightAudits, Map<Long, List<?>> modelAudits) {
    }
}
