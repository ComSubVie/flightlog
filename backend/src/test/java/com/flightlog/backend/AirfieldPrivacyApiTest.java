package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.comment.CommentRepository;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.flight.FlightImportFixtures;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipInputStream;
import org.springframework.data.domain.PageRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=privacy-admin",
        "flightlog.bootstrap-admin.password=StrongPrivacyPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-airfield-privacy;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class AirfieldPrivacyApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();
    private static final String PASSWORD = "PrivacyPilot2026!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AirfieldRepository airfields;

    @Autowired
    private FlightRepository flights;

    @Autowired
    private PilotRepository pilots;

    @Autowired
    private AircraftModelRepository models;

    @Autowired
    private AuditEntryRepository audits;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CommentRepository comments;

    @AfterEach
    void clearAirfieldPrivacyFixtures() {
        flights.deleteAll();
        comments.deleteAll();
        airfields.deleteAll();
        audits.deleteAll();
    }

    @Test
    void airfieldPilotIdListsRespectRoleAndFallbackVisibility() throws Exception {
        String admin = login("privacy-admin", "StrongPrivacyPassword123!");
        Account manager = register("pilot-id-filter-manager");
        Account viewer = register("pilot-id-filter-viewer");
        Account pilotWithoutProfiles = register("pilot-id-filter-empty");
        Account outsideOwner = register("pilot-id-filter-outside");
        role(admin, manager.userId(), "PILOT");
        role(admin, viewer.userId(), "VIEWER");
        role(admin, pilotWithoutProfiles.userId(), "PILOT");
        role(admin, outsideOwner.userId(), "PILOT");
        String managerToken = login(manager.username(), PASSWORD);
        String viewerToken = login(viewer.username(), PASSWORD);
        String emptyPilotToken = login(pilotWithoutProfiles.username(), PASSWORD);
        String outsideOwnerToken = login(outsideOwner.username(), PASSWORD);

        long managedPilotA = createPilot(admin, "Pilot ID filter managed A");
        long managedPilotB = createPilot(admin, "Pilot ID filter managed B");
        long outsidePilot = createPilot(outsideOwnerToken, "Pilot ID filter outside scope");
        assign(admin, managedPilotA, manager.userId());
        assign(admin, managedPilotB, manager.userId());

        long publicFieldA = id(createAirfield(admin, "Pilot ID filter public A", null, "PUBLIC"));
        long publicFieldB = id(createAirfield(admin, "Pilot ID filter public B", null, "PUBLIC"));
        long ownerFieldA = id(createAirfield(admin, "Pilot ID filter owner A", managedPilotA, "PRIVATE"));
        long sharedFieldA = id(createAirfield(admin, "Pilot ID filter shared A", outsidePilot, "PRIVATE"));
        long ownerFieldB = id(createAirfield(admin, "Pilot ID filter owner B", managedPilotB, "PRIVATE"));
        long sharedFieldB = id(createAirfield(admin, "Pilot ID filter shared B", outsidePilot, "PRIVATE"));
        long outsidePrivateField = id(createAirfield(
                admin, "Pilot ID filter private outside scope", outsidePilot, "PRIVATE"));
        mockMvc.perform(json(post("/api/airfields/{id}/shares", sharedFieldA), admin)
                        .content("{\"pilotId\":" + managedPilotA + "}"))
                .andExpect(status().isOk());
        mockMvc.perform(json(post("/api/airfields/{id}/shares", sharedFieldB), admin)
                        .content("{\"pilotId\":" + managedPilotB + "}"))
                .andExpect(status().isOk());

        Set<Long> allAirfields = Set.of(publicFieldA, publicFieldB, ownerFieldA, sharedFieldA,
                ownerFieldB, sharedFieldB, outsidePrivateField);
        Set<Long> publicAirfields = Set.of(publicFieldA, publicFieldB);
        Set<Long> selectedPilotAirfields = Set.of(publicFieldA, publicFieldB, ownerFieldA, sharedFieldA);
        Set<Long> managedProfilesAirfields = Set.of(publicFieldA, publicFieldB, ownerFieldA, sharedFieldA,
                ownerFieldB, sharedFieldB);
        long unknownPilotId = Long.MAX_VALUE;

        assertAirfieldList(admin, null, allAirfields);
        assertAirfieldList(admin, managedPilotA, allAirfields);
        assertAirfieldList(admin, outsidePilot, allAirfields);
        assertAirfieldList(admin, unknownPilotId, allAirfields);

        assertAirfieldList(viewerToken, null, publicAirfields);
        assertAirfieldList(viewerToken, managedPilotA, publicAirfields);
        assertAirfieldList(viewerToken, outsidePilot, publicAirfields);
        assertAirfieldList(viewerToken, unknownPilotId, publicAirfields);

        assertAirfieldList(managerToken, managedPilotA, selectedPilotAirfields);
        assertAirfieldList(managerToken, null, managedProfilesAirfields);
        assertAirfieldList(managerToken, outsidePilot, managedProfilesAirfields);
        assertAirfieldList(managerToken, unknownPilotId, managedProfilesAirfields);

        assertAirfieldList(emptyPilotToken, null, publicAirfields);
        assertAirfieldList(emptyPilotToken, managedPilotA, publicAirfields);
        assertAirfieldList(emptyPilotToken, outsidePilot, publicAirfields);
        assertAirfieldList(emptyPilotToken, unknownPilotId, publicAirfields);
        assertFalse(selectedPilotAirfields.contains(ownerFieldB));
        assertFalse(selectedPilotAirfields.contains(sharedFieldB));
        assertFalse(managedProfilesAirfields.contains(outsidePrivateField));
    }

    @Test
    void sharedPrivateFieldAuthorizesActualPilotNotAnotherManagedProfile() throws Exception {
        String admin = login("privacy-admin", "StrongPrivacyPassword123!");
        Account manager = register("share-dual-manager");
        long owner = createPilot(admin, "Flight field owner");
        long pilotA = createPilot(admin, "Shared flight pilot A");
        long pilotB = createPilot(admin, "Unshared flight pilot B");
        assign(admin, pilotA, manager.userId());
        assign(admin, pilotB, manager.userId());
        long field = id(createAirfield(admin, "Flight shared field", owner, "PRIVATE"));
        long publicField = id(createAirfield(admin, "Flight public field", null, "PUBLIC"));
        long modelA = createModel(manager.token(), pilotA, "Shared flight model A");
        long modelB = createModel(manager.token(), pilotB, "Shared flight model B");
        mockMvc.perform(json(post("/api/airfields/{id}/shares", field), admin)
                        .content("{\"pilotId\":" + pilotA + "}")).andExpect(status().isOk());
        long allowed = createFlight(manager.token(), pilotA, field, modelA);
        long control = createFlight(manager.token(), pilotB, publicField, modelB);
        mockMvc.perform(json(put("/api/flights/{id}", allowed), manager.token())
                        .content(flightCorrectionBody(pilotA, field, modelA, "Shared correction")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(field));
        long flightCount = flights.count();
        long auditCount = audits.count();
        mockMvc.perform(json(post("/api/flights"), manager.token())
                        .content(flightCorrectionBody(pilotB, field, modelB, "Denied create")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(put("/api/flights/{id}", control), manager.token())
                        .content(flightCorrectionBody(pilotB, field, modelB, "Denied correction")))
                .andExpect(status().isBadRequest());
        assertEquals(flightCount, flights.count());
        assertEquals(auditCount, audits.count());
        assertEquals(publicField, flights.findWithAssociationsById(control).orElseThrow().getAirfield().getId());
        mockMvc.perform(json(delete("/api/airfields/{id}/shares/{pilotId}", field, pilotA), admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(json(get("/api/flights/{id}", allowed), manager.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(json(put("/api/flights/{id}", allowed), manager.token())
                        .content(flightCorrectionBody(pilotA, null, modelA, "Hidden edge preserved")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(org.hamcrest.Matchers.nullValue()));
        assertEquals(field, flights.findWithAssociationsById(allowed).orElseThrow().getAirfield().getId());
    }

    @Test
    void sharedActualPilotTransferFormatsBindAuthorizationAndRedactAfterRevocation() throws Exception {
        String admin = login("privacy-admin", "StrongPrivacyPassword123!");
        Account manager = register("transfer-dual-manager");
        Account ownerManager = register("transfer-owner-manager");
        long ownerPilot = createPilot(admin, "Transfer owning profile");
        long pilotA = createPilot(admin, "Transfer shared pilot A");
        long pilotB = createPilot(admin, "Transfer unshared pilot B");
        long unrelatedOwner = createPilot(admin, "Transfer unrelated private owner");
        assign(admin, ownerPilot, ownerManager.userId());
        assign(admin, pilotA, manager.userId());
        assign(admin, pilotB, manager.userId());
        long privateField = id(createAirfield(admin, "Transfer shared private field", ownerPilot, "PRIVATE"));
        long publicField = id(createAirfield(admin, "Transfer public control field", null, "PUBLIC"));
        long unrelatedPrivate = id(createAirfield(admin, "Transfer unrelated private field", unrelatedOwner, "PRIVATE"));
        String privateKey = airfields.findById(privateField).orElseThrow().getTransferKey();
        String publicKey = airfields.findById(publicField).orElseThrow().getTransferKey();
        long modelA = createModel(manager.token(), pilotA, "Transfer model A");
        long modelB = createModel(manager.token(), pilotB, "Transfer model B");
        long ownerModel = createModel(ownerManager.token(), ownerPilot, "Transfer owner model");
        mockMvc.perform(json(post("/api/airfields/{id}/shares", privateField), admin)
                        .content("{\"pilotId\":" + pilotA + "}"))
                .andExpect(status().isOk());

        String actualPilotList = mockMvc.perform(json(get("/api/airfields").param("size", "100")
                        .param("pilotId", Long.toString(pilotA)), manager.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Integer> actualPilotFieldIds = JsonPath.read(actualPilotList, "$.content[*].id");
        assertTrue(actualPilotFieldIds.contains((int) privateField));
        assertFalse(actualPilotFieldIds.contains((int) unrelatedPrivate));
        String references = mockMvc.perform(json(get("/api/flight-transfers/references")
                        .param("kind", "airfield").param("size", "100"), manager.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> referenceKeys = JsonPath.read(references, "$.content[*].key");
        assertTrue(referenceKeys.contains(privateKey));
        assertTrue(referenceKeys.contains(publicKey));
        assertFalse(referenceKeys.contains(airfields.findById(unrelatedPrivate).orElseThrow().getTransferKey()));

        long sharedFlight = createFlight(manager.token(), pilotA, privateField, modelA);
        for (String format : List.of("csv", "xlsx")) {
            String dateBase = format.equals("csv") ? "2036-01-" : "2036-02-";
            runAllowedTransfer(admin, manager.token(), format, "Shared A " + format, pilotA, privateKey,
                    modelA, dateBase + "01T10:00:00Z");
            runAllowedTransfer(admin, manager.token(), format, "Public B " + format, pilotB,
                    publicKey, modelB, dateBase + "02T10:00:00Z");
            runAllowedTransfer(admin, ownerManager.token(), format, "Owner " + format, ownerPilot,
                    privateKey, ownerModel, dateBase + "03T10:00:00Z");
            runAllowedTransfer(admin, admin, format, "ADMIN " + format, pilotB, privateKey,
                    modelB, dateBase + "04T10:00:00Z");

            List<String> denied = transferRow("denied-b-" + UUID.randomUUID(),
                    pilots.findById(pilotB).orElseThrow().getTransferKey(), privateKey,
                    models.findById(modelB).orElseThrow().getTransferKey(),
                        (format.equals("csv") ? "2036-01-05T10:00:00Z" : "2036-02-05T10:00:00Z"),
                        "Denied B private");
            JsonNode beforeDenied = stateSnapshot(admin);
            long auditsBeforeDenied = audits.count();
            mockMvc.perform(transferPreview(manager.token(), format, denied))
                    .andExpect(status().isBadRequest());
            assertEquals(beforeDenied, stateSnapshot(admin), format + " denied B preview leaves complete state");
            assertEquals(auditsBeforeDenied, audits.count(), format + " denied B preview leaves audits");
            mockMvc.perform(transferImport(manager.token(), format, denied, "synthetic-preview-token"))
                    .andExpect(status().isBadRequest());
            assertEquals(beforeDenied, stateSnapshot(admin), format + " denied B commit leaves complete state");
            assertEquals(auditsBeforeDenied, audits.count(), format + " denied B commit leaves audits");
        }

        // A's share is revoked while B's remains, so the field stays readable to this manager.
        mockMvc.perform(json(post("/api/airfields/{id}/shares", privateField), admin)
                        .content("{\"pilotId\":" + pilotB + "}"))
                .andExpect(status().isOk());
        List<List<String>> staleRows = List.of(transferRow("relationship-only-" + UUID.randomUUID(),
                pilots.findById(pilotA).orElseThrow().getTransferKey(), privateKey,
                models.findById(modelA).orElseThrow().getTransferKey(),
                "2036-03-06T10:00:00Z", "Relationship-only stale import"));
        MockMultipartFile staleFile = transferFile("csv", staleRows);
        JsonNode stalePreview = MAPPER.readTree(mockMvc.perform(multipart(HttpMethod.POST,
                        "/api/flight-transfers/preview").file(staleFile).param("format", "csv").param("mode", "merge")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        Long versionBeforeRevoke = airfields.findById(privateField).orElseThrow().getVersion();
        long auditsBeforeRelationshipMutation = audits.count();
        assertEquals(1, jdbcTemplate.update(
                "delete from airfield_shared_pilots where airfield_id = ? and pilot_id = ?", privateField, pilotA),
                "controlled relationship-only mutation removes A while B remains shared");
        assertEquals(versionBeforeRevoke, airfields.findById(privateField).orElseThrow().getVersion(),
                "relationship-only mutation leaves all entity versions unchanged");
        expectField(manager.token(), privateField, 200);
        JsonNode afterRevoke = stateSnapshot(admin);
        long auditsAfterRevoke = audits.count();
        assertEquals(auditsBeforeRelationshipMutation, auditsAfterRevoke,
                "the relationship-only fixture mutation adds no audit");
        assertEquals(List.of(pilots.findById(pilotB).orElseThrow().getTransferKey()),
                snapshotShareKeys(afterRevoke, privateKey));
        mockMvc.perform(multipart(HttpMethod.POST, "/api/flight-transfers/import")
                        .file(staleFile).param("format", "csv").param("mode", "merge")
                        .param("previewToken", stalePreview.path("previewToken").asText())
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isConflict());
        assertEquals(afterRevoke, stateSnapshot(admin),
                "relationship-only stale commit preserves complete flight/share/audit snapshot");
        assertEquals(auditsAfterRevoke, audits.count());

        mockMvc.perform(json(delete("/api/airfields/{id}/shares/{pilotId}", privateField, pilotB), admin))
                .andExpect(status().isNoContent());
        String hiddenDetail = mockMvc.perform(json(get("/api/flights/{id}", sharedFlight), manager.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(MAPPER.readTree(hiddenDetail).path("airfieldId").isNull());
        String listBody = mockMvc.perform(json(get("/api/flights").param("size", "100"), manager.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode listedFlight = MAPPER.readTree(listBody).path("content").findValues("id").stream()
                .filter(node -> node.asLong() == sharedFlight).findFirst().orElseThrow();
        assertTrue(listedFlight.isNumber());
        JsonNode listedRow = MAPPER.readTree(listBody).path("content").findParents("id").stream()
                .filter(node -> node.path("id").asLong() == sharedFlight).findFirst().orElseThrow();
        assertTrue(listedRow.path("airfieldId").isNull());
        for (String format : List.of("csv", "xlsx")) {
            byte[] exported = mockMvc.perform(json(get("/api/flight-transfers/export")
                            .param("format", format), manager.token())
                            .accept(format.equals("csv") ? "text/csv; charset=UTF-8"
                                    : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
            List<List<String>> rows = FlightImportFixtures.readExport(exported, format);
            List<String> headers = rows.get(0);
            List<String> hiddenRow = rows.stream().skip(1).filter(row -> row.get(0)
                    .equals(flights.findWithAssociationsById(sharedFlight).orElseThrow().getTransferKey()))
                    .findFirst().orElseThrow();
            assertEquals("", hiddenRow.get(headers.indexOf("airfieldKey")), format + " hidden key redaction");
            assertEquals("", hiddenRow.get(headers.indexOf("airfieldName")), format + " hidden name redaction");
        }
        mockMvc.perform(json(put("/api/flights/{id}", sharedFlight), manager.token())
                        .content(flightCorrectionBody(pilotA, null, modelA, "Redacted history correction")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(org.hamcrest.Matchers.nullValue()));
        assertEquals(privateField, flights.findWithAssociationsById(sharedFlight).orElseThrow().getAirfield().getId());
    }

    @Test
    void sharesFollowCurrentManagersAndKeepPrivateTargetsHidden() throws Exception {
        String admin = login("privacy-admin", "StrongPrivacyPassword123!");
        Account owner = register("share-owner");
        Account shared = register("share-recipient");
        Account unrelated = register("share-unrelated");
        Account viewerAccount = register("share-viewer");
        role(admin, viewerAccount.userId(), "VIEWER");
        String viewer = login(viewerAccount.username(), PASSWORD);
        long ownerPilot = createPilot(admin, "Share owner");
        long recipient = createPilot(admin, "Share recipient without manager");
        long second = createPilot(admin, "Second share recipient");
        assign(admin, ownerPilot, owner.userId());
        long field = id(createAirfield(owner.token(), "Share private", ownerPilot, "PRIVATE"));
        long publicField = id(createAirfield(admin, "Share public", null, "PUBLIC"));
        String key = airfields.findById(field).orElseThrow().getTransferKey();
        long before = audits.count();
        JsonNode deniedBefore = stateSnapshot(admin);

        for (String token : List.of(shared.token(), unrelated.token(), viewer)) {
            mockMvc.perform(json(get("/api/airfields/{id}/shares", field), token))
                    .andExpect(status().isNotFound());
            mockMvc.perform(json(post("/api/airfields/{id}/shares", field), token)
                            .content("{\"pilotId\":" + recipient + "}"))
                    .andExpect(status().isNotFound());
            mockMvc.perform(json(delete("/api/airfields/{id}/shares/{pilotId}", field, recipient), token))
                    .andExpect(status().isNotFound());
            mockMvc.perform(json(get("/api/airfields/{id}/shares", publicField), token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(json(post("/api/airfields/{id}/shares", publicField), token)
                            .content("{\"pilotId\":" + recipient + "}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(json(delete("/api/airfields/{id}/shares/{pilotId}", publicField, recipient), token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(json(get("/api/airfields/{id}/shares", Long.MAX_VALUE), token))
                    .andExpect(status().isNotFound());
            mockMvc.perform(json(post("/api/airfields/{id}/shares", Long.MAX_VALUE), token)
                            .content("{\"pilotId\":" + recipient + "}"))
                    .andExpect(status().isNotFound());
            mockMvc.perform(json(delete("/api/airfields/{id}/shares/{pilotId}", Long.MAX_VALUE, recipient), token))
                    .andExpect(status().isNotFound());
        }
        mockMvc.perform(get("/api/airfields/{id}/shares", field)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/airfields/{id}/shares", field).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pilotId\":" + recipient + "}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/airfields/{id}/shares/{pilotId}", field, recipient))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(json(get("/api/airfields/{id}/shares", Long.MAX_VALUE), owner.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(post("/api/airfields/{id}/shares", Long.MAX_VALUE), owner.token())
                        .content("{\"pilotId\":" + recipient + "}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(delete("/api/airfields/{id}/shares/{pilotId}", Long.MAX_VALUE, recipient), owner.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(post("/api/airfields/{id}/shares", field), owner.token()).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/airfields/{id}/shares", field), owner.token())
                        .content("{\"pilotId\":" + Long.MAX_VALUE + "}"))
                .andExpect(status().isNotFound());
        assertEquals(before, audits.count());
        assertEquals(deniedBefore, stateSnapshot(admin), "denied and invalid share operations are no-write");

        mockMvc.perform(json(post("/api/airfields/{id}/shares", field), owner.token())
                        .content("{\"pilotId\":" + recipient + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pilotId").value(recipient))
                .andExpect(jsonPath("$.pilotName").value("Share recipient without manager"));
        long grantedAuditCount = audits.count();
        assertEquals(before + 1, grantedAuditCount);
        assertTrue(audits.findAll().stream().anyMatch(entry -> entry.getEntityType() == EntityType.AIRFIELD
                && entry.getEntityId().equals(field) && entry.getAction().equals("AIRFIELD_SHARE_GRANTED")
                && entry.getActorUsername().equals(owner.username())));
        mockMvc.perform(json(post("/api/airfields/{id}/shares", field), admin)
                        .content("{\"pilotId\":" + recipient + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pilotId").value(recipient));
        assertEquals(grantedAuditCount, audits.count());
        mockMvc.perform(json(post("/api/airfields/{id}/shares", field), owner.token())
                        .content("{\"pilotId\":" + second + "}")).andExpect(status().isOk());
        mockMvc.perform(json(get("/api/airfields/{id}/shares", field).param("size", "1").param("page", "0"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].pilotId").value(recipient))
                .andExpect(jsonPath("$.content[0].pilotName").value("Share recipient without manager"));
        mockMvc.perform(json(get("/api/airfields/{id}/shares", field).param("size", "1").param("page", "1"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].pilotId").value(second))
                .andExpect(jsonPath("$.content[0].pilotName").value("Second share recipient"));
        mockMvc.perform(json(get("/api/airfields/{id}/shares", field).param("size", "1").param("page", "2"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.content").isEmpty());
        for (String[] boundary : List.of(new String[] {"page", "-1"}, new String[] {"size", "0"},
                new String[] {"size", "101"})) {
            mockMvc.perform(json(get("/api/airfields/{id}/shares", field)
                    .param(boundary[0], boundary[1]), owner.token())).andExpect(status().isBadRequest());
        }
        assign(admin, recipient, shared.userId());
        expectField(shared.token(), field, 200);
        assertReference(shared.token(), key, true);
        String sharedList = mockMvc.perform(json(get("/api/airfields").param("size", "100"), shared.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String unrelatedList = mockMvc.perform(json(get("/api/airfields").param("size", "100"), unrelated.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String viewerList = mockMvc.perform(json(get("/api/airfields").param("size", "100"), viewer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(JsonPath.<List<Integer>>read(sharedList, "$.content[*].id").contains((int) field));
        assertFalse(JsonPath.<List<Integer>>read(unrelatedList, "$.content[*].id").contains((int) field));
        assertFalse(JsonPath.<List<Integer>>read(viewerList, "$.content[*].id").contains((int) field));
        assertTrue(JsonPath.<List<String>>read(sharedList, "$.content[*].name").contains("Share private"));
        assertFalse(JsonPath.<List<String>>read(unrelatedList, "$.content[*].name").contains("Share private"));
        assertFalse(JsonPath.<List<String>>read(viewerList, "$.content[*].name").contains("Share private"));
        mockMvc.perform(json(get("/api/airfields/{id}/comments", field), shared.token())).andExpect(status().isOk());
        mockMvc.perform(json(get("/api/airfields/{id}/audit", field), shared.token())).andExpect(status().isOk());
        mockMvc.perform(json(get("/api/airfields/{id}/comments", field), unrelated.token())).andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/airfields/{id}/audit", field), viewer)).andExpect(status().isNotFound());
        mockMvc.perform(json(delete("/api/pilots/{id}/managers/{userId}", recipient, shared.userId()), admin))
                .andExpect(status().isNoContent());
        expectField(shared.token(), field, 404);
        assign(admin, recipient, shared.userId());
        expectField(shared.token(), field, 200);
        List<Long> exactShareIds = List.of(recipient, second).stream().sorted().toList();
        for (String visibility : List.of("PUBLIC", "PRIVATE")) {
            mockMvc.perform(json(put("/api/airfields/{id}", field), owner.token())
                            .content("{\"name\":\"Share private\",\"latitude\":12,\"longitude\":34,"
                                    + "\"visibility\":\"" + visibility + "\"}")).andExpect(status().isOk());
            mockMvc.perform(json(get("/api/airfields/{id}/shares", field), owner.token()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
            String shares = mockMvc.perform(json(get("/api/airfields/{id}/shares", field)
                            .param("page", "0").param("size", "100"), owner.token()))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertEquals(exactShareIds, JsonPath.<List<Integer>>read(shares, "$.content[*].pilotId").stream()
                    .map(Integer::longValue).toList());
        }
        mockMvc.perform(json(get("/api/airfields/{id}/shares", field), shared.token()))
                .andExpect(status().isForbidden());
        JsonNode beforeSharedManagerDenial = stateSnapshot(admin);
        long auditsBeforeSharedManagerDenial = audits.count();
        mockMvc.perform(json(put("/api/airfields/{id}", field), shared.token())
                        .content("{\"name\":\"forbidden\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/airfields/{id}/shares", field), shared.token())
                        .content("{\"pilotId\":" + ownerPilot + "}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(delete("/api/airfields/{id}/shares/{pilotId}", field, recipient), shared.token()))
                .andExpect(status().isForbidden());
        assertEquals(auditsBeforeSharedManagerDenial, audits.count());
        assertEquals(beforeSharedManagerDenial, stateSnapshot(admin),
                "shared managers cannot edit or further share and denials write no state");

        JsonNode beforeAdminRemoval = stateSnapshot(admin);
        long auditsBeforeAdminRemoval = audits.count();
        mockMvc.perform(json(delete("/api/airfields/{id}/shares/{pilotId}", field, second), admin))
                .andExpect(status().isNoContent())
                .andExpect(result -> assertEquals(0, result.getResponse().getContentAsByteArray().length));
        assertEquals(auditsBeforeAdminRemoval + 1, audits.count(), "ADMIN removal emits one audit");
        assertTrue(audits.findAll().stream().anyMatch(entry -> entry.getEntityType() == EntityType.AIRFIELD
                && entry.getEntityId().equals(field) && entry.getAction().equals("AIRFIELD_SHARE_REVOKED")
                && entry.getActorUsername().equals("privacy-admin")));
        assertEquals(List.of(recipient), JsonPath.<List<Integer>>read(
                mockMvc.perform(json(get("/api/airfields/{id}/shares", field).param("size", "100"), admin))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.content[*].pilotId").stream().map(Number::longValue).toList());
        assertFalse(beforeAdminRemoval.equals(stateSnapshot(admin)), "ADMIN removal changes the share set");

        mockMvc.perform(json(delete("/api/airfields/{id}/shares/{pilotId}", field, recipient), owner.token()))
                .andExpect(status().isNoContent()).andExpect(result -> assertEquals(0,
                        result.getResponse().getContentAsByteArray().length));
        assertTrue(audits.findAll().stream().anyMatch(entry -> entry.getEntityType() == EntityType.AIRFIELD
                && entry.getEntityId().equals(field) && entry.getAction().equals("AIRFIELD_SHARE_REVOKED")
                && entry.getActorUsername().equals(owner.username())));
        expectField(shared.token(), field, 404);
        assertReference(shared.token(), key, false);

        JsonNode beforeMissingRemoval = stateSnapshot(admin);
        long auditsBeforeMissingRemoval = audits.count();
        mockMvc.perform(json(delete("/api/airfields/{id}/shares/{pilotId}", field, recipient), admin))
                .andExpect(status().isNotFound());
        assertEquals(beforeMissingRemoval, stateSnapshot(admin), "missing share removal is a no-write 404");
        assertEquals(auditsBeforeMissingRemoval, audits.count(), "missing share removal emits no audit");

        mockMvc.perform(get("/api/airfields").param("size", "100"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void airfieldRoutesEnforceProfileOwnershipVisibilityAndNotFoundRedaction() throws Exception {
        String admin = login("privacy-admin", "StrongPrivacyPassword123!");
        Account ownerA = register("privacy-owner-a");
        Account ownerASecond = register("privacy-owner-a-second");
        Account ownerB = register("privacy-owner-b");
        Account unrelatedPilot = register("privacy-unrelated");
        Account viewerCandidate = register("privacy-viewer");
        role(admin, viewerCandidate.userId(), "VIEWER");
        Account viewer = new Account(viewerCandidate.username(), login(viewerCandidate.username(), PASSWORD),
                viewerCandidate.userId());
        long pilotA = createPilot(admin, "Owner profile Alpha");
        long pilotB = createPilot(admin, "Owner profile Beta");
        assign(admin, pilotA, ownerA.userId());
        assign(admin, pilotA, ownerASecond.userId());
        assign(admin, pilotB, ownerB.userId());

        String privateResponse = createAirfield(ownerA.token(), "Private alpha field", pilotA, null);
        long privateId = id(privateResponse);
        String privateTransferKey = airfields.findById(privateId).orElseThrow().getTransferKey();
        assertEquals("PRIVATE", JsonPath.read(privateResponse, "$.visibility"));
        assertEquals(pilotA, ((Number) JsonPath.read(privateResponse, "$.ownerPilotId")).longValue());
        assertEquals(true, JsonPath.read(privateResponse, "$.canEdit"));

        mockMvc.perform(json(put("/api/airfields/{id}", privateId), admin)
                        .content("{\"name\":\"Legacy ADMIN update\",\"latitude\":12,\"longitude\":34}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerPilotId").value(pilotA))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"));
        Airfield afterLegacyAdminUpdate = airfields.findById(privateId).orElseThrow();
        assertEquals(pilotA, afterLegacyAdminUpdate.getOwnerPilot().getId());
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE, afterLegacyAdminUpdate.getVisibility());

        long noManagerPilot = createPilot(admin, "Owner profile without managers");
        String noManagerPrivateResponse = createAirfield(
                admin, "Private field with no owner-profile managers", noManagerPilot, "PRIVATE");
        long noManagerPrivateId = id(noManagerPrivateResponse);
        assertEquals(noManagerPilot, ((Number) JsonPath.read(noManagerPrivateResponse, "$.ownerPilotId")).longValue());
        assertEquals("PRIVATE", JsonPath.read(noManagerPrivateResponse, "$.visibility"));
        expectField(admin, noManagerPrivateId, 200);
        expectField(unrelatedPilot.token(), noManagerPrivateId, 404);
        expectField(viewer.token(), noManagerPrivateId, 404);
        assertReference(admin, airfields.findById(noManagerPrivateId).orElseThrow().getTransferKey(), true);
        assertReference(unrelatedPilot.token(),
                airfields.findById(noManagerPrivateId).orElseThrow().getTransferKey(), false);
        assertReference(viewer.token(),
                airfields.findById(noManagerPrivateId).orElseThrow().getTransferKey(), false);
        mockMvc.perform(json(put("/api/airfields/{id}", noManagerPrivateId), admin)
                        .content("{\"name\":\"Admin managed without profile managers\",\"latitude\":12,\"longitude\":34,"
                                + "\"ownerPilotId\":" + noManagerPilot + ",\"visibility\":\"PRIVATE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerPilotId").value(noManagerPilot))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"));
        Airfield noManagerBeforeDeniedUpdate = airfields.findById(noManagerPrivateId).orElseThrow();
        long noManagerAuditsBeforeDeniedUpdate = audits.count();
        mockMvc.perform(json(put("/api/airfields/{id}", noManagerPrivateId), unrelatedPilot.token())
                        .content("{\"name\":\"must remain hidden\",\"latitude\":9,\"longitude\":8}"))
                .andExpect(status().isNotFound());
        Airfield noManagerAfterDeniedUpdate = airfields.findById(noManagerPrivateId).orElseThrow();
        assertEquals(noManagerBeforeDeniedUpdate.getName(), noManagerAfterDeniedUpdate.getName());
        assertEquals(noManagerBeforeDeniedUpdate.getLatitude(), noManagerAfterDeniedUpdate.getLatitude());
        assertEquals(noManagerBeforeDeniedUpdate.getLongitude(), noManagerAfterDeniedUpdate.getLongitude());
        assertEquals(noManagerPilot, noManagerAfterDeniedUpdate.getOwnerPilot().getId());
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE, noManagerAfterDeniedUpdate.getVisibility());
        assertEquals(noManagerAuditsBeforeDeniedUpdate, audits.count());
        mockMvc.perform(json(put("/api/airfields/{id}", noManagerPrivateId), viewer.token())
                        .content("{\"name\":\"viewer cannot manage hidden field\",\"latitude\":7,\"longitude\":8}"))
                .andExpect(status().isForbidden());
        Airfield afterViewerNoManagerUpdate = airfields.findById(noManagerPrivateId).orElseThrow();
        assertEquals("Admin managed without profile managers", afterViewerNoManagerUpdate.getName());
        assertEquals(noManagerPilot, afterViewerNoManagerUpdate.getOwnerPilot().getId());
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE, afterViewerNoManagerUpdate.getVisibility());
        assertEquals(noManagerAuditsBeforeDeniedUpdate, audits.count());

        String pilotCreatedPublicResponse = createAirfield(
                ownerA.token(), "Explicitly public pilot-created field", pilotA, "PUBLIC");
        long pilotCreatedPublicId = id(pilotCreatedPublicResponse);
        assertEquals("PUBLIC", JsonPath.read(pilotCreatedPublicResponse, "$.visibility"));
        assertEquals(pilotA, ((Number) JsonPath.read(pilotCreatedPublicResponse, "$.ownerPilotId")).longValue());
        expectField(unrelatedPilot.token(), pilotCreatedPublicId, 200);
        mockMvc.perform(json(get("/api/airfields/{id}", pilotCreatedPublicId), unrelatedPilot.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.ownerPilotId").value(pilotA))
                .andExpect(jsonPath("$.canEdit").value(false));

        String publicResponse = createAirfield(admin, "Default public field", null, null);
        long publicId = id(publicResponse);
        assertEquals("PUBLIC", JsonPath.read(publicResponse, "$.visibility"));
        assertNull(JsonPath.read(publicResponse, "$.ownerPilotId"));

        expectField(admin, privateId, 200);
        expectField(ownerA.token(), privateId, 200);
        expectField(ownerASecond.token(), privateId, 200);
        expectField(ownerB.token(), privateId, 404);
        expectField(unrelatedPilot.token(), privateId, 404);
        expectField(viewer.token(), privateId, 404);
        String hiddenError = mockMvc.perform(json(get("/api/airfields/{id}", privateId), unrelatedPilot.token()))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String unknownError = mockMvc.perform(json(get("/api/airfields/{id}", Long.MAX_VALUE), unrelatedPilot.token()))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String hiddenMessage = JsonPath.read(hiddenError, "$.message");
        String unknownMessage = JsonPath.read(unknownError, "$.message");
        assertEquals(hiddenMessage, unknownMessage);
        expectField(admin, publicId, 200);
        expectField(unrelatedPilot.token(), publicId, 200);
        expectField(viewer.token(), publicId, 200);
        mockMvc.perform(json(get("/api/airfields/not-a-long"), admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(get("/api/airfields/{id}", publicId), unrelatedPilot.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canEdit").value(false));
        mockMvc.perform(get("/api/airfields/{id}", privateId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/airfields"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/airfields/{id}/comments", privateId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/airfields/{id}/audit", privateId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/airfields/{id}/comments", privateId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"anonymous denied\"}"))
                .andExpect(status().isUnauthorized());

        page(admin, 4, List.of(privateId, noManagerPrivateId, pilotCreatedPublicId, publicId));
        page(ownerA.token(), 3, List.of(privateId, pilotCreatedPublicId, publicId));
        page(ownerASecond.token(), 3, List.of(privateId, pilotCreatedPublicId, publicId));
        page(ownerB.token(), 2, List.of(pilotCreatedPublicId, publicId));
        page(unrelatedPilot.token(), 2, List.of(pilotCreatedPublicId, publicId));
        page(viewer.token(), 2, List.of(pilotCreatedPublicId, publicId));
        assertReference(admin, privateTransferKey, true);
        assertReference(ownerA.token(), privateTransferKey, true);
        assertReference(unrelatedPilot.token(), privateTransferKey, false);
        assertReference(viewer.token(), privateTransferKey, false);
        mockMvc.perform(get("/api/flight-transfers/references").param("kind", "airfield"))
                .andExpect(status().isUnauthorized());
        long fieldsBeforeInvalidCreates = airfields.count();
        long auditsBeforeInvalidCreates = audits.count();
        mockMvc.perform(json(post("/api/airfields"), admin)
                        .content("{\"name\":\"Null visibility\",\"latitude\":1,\"longitude\":2,\"visibility\":null}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/api/airfields"), admin)
                        .content("{\"name\":\"Missing owner target\",\"latitude\":1,\"longitude\":2,"
                                + "\"ownerPilotId\":" + Long.MAX_VALUE + "}"))
                .andExpect(status().isBadRequest());
        assertEquals(fieldsBeforeInvalidCreates, airfields.count());
        assertEquals(auditsBeforeInvalidCreates, audits.count());

        for (int index = 0; index < 21; index++) {
            createAirfield(admin, "Paged public field " + index, null, null);
        }
        pageSegment(admin, 0, 20, 25, 20);
        pageSegment(admin, 1, 20, 25, 5);
        pageSegment(ownerA.token(), 1, 20, 24, 4);
        pageSegment(ownerB.token(), 1, 20, 23, 3);
        pageSegment(unrelatedPilot.token(), 1, 20, 23, 3);
        pageSegment(viewer.token(), 1, 20, 23, 3);

        long auditCount = audits.count();
        mockMvc.perform(json(post("/api/airfields/{id}/comments", privateId), ownerA.token())
                        .content("{\"text\":\"synthetic private note\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(json(get("/api/airfields/{id}/comments", privateId), ownerASecond.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(json(get("/api/airfields/{id}/audit", privateId), ownerA.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(org.hamcrest.Matchers.greaterThan(0)));
        mockMvc.perform(json(get("/api/airfields/{id}/comments", privateId), unrelatedPilot.token()))
                .andExpect(status().isNotFound());
        String hiddenCommentsError = mockMvc.perform(json(
                        get("/api/airfields/{id}/comments", privateId), unrelatedPilot.token()))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String unknownCommentsError = mockMvc.perform(json(
                        get("/api/airfields/{id}/comments", Long.MAX_VALUE), unrelatedPilot.token()))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String hiddenCommentsMessage = JsonPath.read(hiddenCommentsError, "$.message");
        String unknownCommentsMessage = JsonPath.read(unknownCommentsError, "$.message");
        assertEquals(hiddenCommentsMessage, unknownCommentsMessage);
        long commentsBeforeDeniedPosts = comments.findByEntityTypeAndEntityId(
                EntityType.AIRFIELD, privateId, PageRequest.of(0, 100)).getTotalElements();
        long auditsBeforeDeniedPosts = audits.count();
        mockMvc.perform(json(post("/api/airfields/{id}/comments", privateId), unrelatedPilot.token())
                        .content("{\"text\":\"must not persist\"}"))
                .andExpect(status().isNotFound());
        String hiddenCommentPostError = mockMvc.perform(json(
                        post("/api/airfields/{id}/comments", privateId), unrelatedPilot.token())
                        .content("{\"text\":\"hidden and unknown targets match\"}"))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        long commentsBeforeUnknownPost = comments.findByEntityTypeAndEntityId(
                EntityType.AIRFIELD, privateId, PageRequest.of(0, 100)).getTotalElements();
        long auditsBeforeUnknownPost = audits.count();
        String unknownCommentPostError = mockMvc.perform(json(
                        post("/api/airfields/{id}/comments", Long.MAX_VALUE), unrelatedPilot.token())
                        .content("{\"text\":\"hidden and unknown targets match\"}"))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertEquals(JsonPath.<String>read(hiddenCommentPostError, "$.message"),
                JsonPath.<String>read(unknownCommentPostError, "$.message"));
        assertEquals(commentsBeforeUnknownPost, comments.findByEntityTypeAndEntityId(
                EntityType.AIRFIELD, privateId, PageRequest.of(0, 100)).getTotalElements());
        assertEquals(auditsBeforeUnknownPost, audits.count());
        mockMvc.perform(json(get("/api/airfields/{id}/audit", privateId), viewer.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/airfields/{id}/comments", privateId), viewer.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(post("/api/airfields/{id}/comments", privateId), viewer.token())
                        .content("{\"text\":\"viewer denied\"}"))
                .andExpect(status().isNotFound());
        assertEquals(commentsBeforeDeniedPosts, comments.findByEntityTypeAndEntityId(
                EntityType.AIRFIELD, privateId, PageRequest.of(0, 100)).getTotalElements(),
                "denied comments must not persist");
        assertEquals(auditsBeforeDeniedPosts, audits.count(), "denied comments must not add audit entries");
        assertEquals(auditCount + 1, auditsBeforeDeniedPosts, "only the successful comment is audited");

        mockMvc.perform(json(put("/api/airfields/{id}", privateId), ownerA.token())
                        .content("{\"name\":\"Owner manager update\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Owner manager update"))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.ownerPilotId").value(pilotA));
        Airfield beforeHiddenPilotUpdate = airfields.findById(privateId).orElseThrow();
        long auditsBeforeHiddenPilotUpdate = audits.count();
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), unrelatedPilot.token())
                        .content("{\"name\":\"hidden target\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isNotFound());
        Airfield afterHiddenPilotUpdate = airfields.findById(privateId).orElseThrow();
        assertEquals(beforeHiddenPilotUpdate.getName(), afterHiddenPilotUpdate.getName());
        assertEquals(beforeHiddenPilotUpdate.getLatitude(), afterHiddenPilotUpdate.getLatitude());
        assertEquals(beforeHiddenPilotUpdate.getLongitude(), afterHiddenPilotUpdate.getLongitude());
        assertEquals(pilotA, afterHiddenPilotUpdate.getOwnerPilot().getId());
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE, afterHiddenPilotUpdate.getVisibility());
        assertEquals(auditsBeforeHiddenPilotUpdate, audits.count());
        long auditsBeforeDeniedUpdates = audits.count();
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), admin)
                        .content("{\"name\":\"Null visibility update\",\"latitude\":1,\"longitude\":2,"
                                + "\"visibility\":null}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), ownerA.token())
                        .content("{\"name\":\"owner takeover\",\"latitude\":1,\"longitude\":2,"
                                + "\"ownerPilotId\":" + pilotB + "}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(get("/api/airfields/{id}", privateId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Owner manager update"))
                .andExpect(jsonPath("$.ownerPilotId").value(pilotA))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"));
        assertEquals("Owner manager update", airfields.findById(privateId).orElseThrow().getName());
        Airfield beforeViewerUpdate = airfields.findById(privateId).orElseThrow();
        long auditsBeforeViewerUpdate = audits.count();
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), viewer.token())
                        .content("{\"name\":\"viewer target\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isForbidden());
        Airfield afterViewerUpdate = airfields.findById(privateId).orElseThrow();
        assertEquals(beforeViewerUpdate.getName(), afterViewerUpdate.getName());
        assertEquals(beforeViewerUpdate.getLatitude(), afterViewerUpdate.getLatitude());
        assertEquals(beforeViewerUpdate.getLongitude(), afterViewerUpdate.getLongitude());
        assertEquals(pilotA, afterViewerUpdate.getOwnerPilot().getId());
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE, afterViewerUpdate.getVisibility());
        assertEquals(auditsBeforeViewerUpdate, audits.count());
        assertEquals(auditsBeforeDeniedUpdates, audits.count(), "denied updates must not write audit entries");

        mockMvc.perform(json(delete("/api/pilots/{id}/managers/{userId}", pilotA, ownerA.userId()), admin))
                .andExpect(status().isNoContent());
        expectField(ownerA.token(), privateId, 404);
        long auditsBeforeRevokedPut = audits.count();
        String revokedHidden = mockMvc.perform(json(put("/api/airfields/{id}", privateId), ownerA.token())
                        .content("{\"name\":\"revoked manager mutation\",\"latitude\":9,\"longitude\":9}"))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String revokedUnknown = mockMvc.perform(json(
                        put("/api/airfields/{id}", Long.MAX_VALUE), ownerA.token())
                        .content("{\"name\":\"unknown target\",\"latitude\":9,\"longitude\":9}"))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertEquals(JsonPath.<String>read(revokedHidden, "$.message"),
                JsonPath.<String>read(revokedUnknown, "$.message"));
        assertEquals("Owner manager update", airfields.findById(privateId).orElseThrow().getName());
        assertEquals(auditsBeforeRevokedPut, audits.count(), "revoked manager update must not be audited");
        expectField(ownerASecond.token(), privateId, 200);
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), ownerASecond.token())
                        .content("{\"name\":\"Public alpha\",\"latitude\":1,\"longitude\":2,\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.visibility").value("PUBLIC"));
        expectField(unrelatedPilot.token(), privateId, 200);
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), ownerASecond.token())
                        .content("{\"name\":\"Public owner edit\",\"latitude\":5,\"longitude\":6}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Public owner edit"));
        long auditsBeforePublicReaderDeniedUpdate = audits.count();
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), unrelatedPilot.token())
                        .content("{\"name\":\"public read is not edit\",\"latitude\":3,\"longitude\":4}"))
                .andExpect(status().isForbidden());
        assertEquals("Public owner edit", airfields.findById(privateId).orElseThrow().getName());
        assertEquals(auditsBeforePublicReaderDeniedUpdate, audits.count());
        mockMvc.perform(json(put("/api/airfields/{id}", publicId), ownerA.token())
                        .content("{\"name\":\"public is not owned\",\"latitude\":3,\"longitude\":4}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(json(put("/api/airfields/{id}", privateId), admin)
                        .content("{\"name\":\"Admin reassignment\",\"latitude\":3,\"longitude\":4,"
                                + "\"ownerPilotId\":" + pilotB + ",\"visibility\":\"PRIVATE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ownerPilotId").value(pilotB))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"));
        expectField(ownerA.token(), privateId, 404);
        expectField(ownerB.token(), privateId, 200);
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), admin)
                        .content("{\"name\":\"ADMIN only\",\"latitude\":3,\"longitude\":4,"
                                + "\"ownerPilotId\":null,\"visibility\":\"PRIVATE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ownerPilotId").value(org.hamcrest.Matchers.nullValue()));
        expectField(ownerB.token(), privateId, 404);
        expectField(unrelatedPilot.token(), privateId, 404);
        expectField(viewer.token(), privateId, 404);
        mockMvc.perform(get("/api/airfields/{id}", privateId))
                .andExpect(status().isUnauthorized());
        assertReference(admin, privateTransferKey, true);
        assertReference(ownerASecond.token(), privateTransferKey, false);
        assertReference(ownerB.token(), privateTransferKey, false);
        assertReference(unrelatedPilot.token(), privateTransferKey, false);
        assertReference(viewer.token(), privateTransferKey, false);
        mockMvc.perform(get("/api/flight-transfers/references").param("kind", "airfield"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(json(post("/api/airfields/{id}/comments", privateId), admin)
                        .content("{\"text\":\"admin private note\"}"))
                .andExpect(status().isCreated());
        long ownerlessCommentCount = comments.findByEntityTypeAndEntityId(
                EntityType.AIRFIELD, privateId, PageRequest.of(0, 100)).getTotalElements();
        mockMvc.perform(json(get("/api/airfields/{id}/comments", privateId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(ownerlessCommentCount));
        mockMvc.perform(json(get("/api/airfields/{id}/audit", privateId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(
                        org.hamcrest.Matchers.greaterThan(0)));
        String hiddenAudit = mockMvc.perform(json(get("/api/airfields/{id}/audit", privateId), unrelatedPilot.token()))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String unknownAudit = mockMvc.perform(json(
                        get("/api/airfields/{id}/audit", Long.MAX_VALUE), unrelatedPilot.token()))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertEquals(JsonPath.<String>read(hiddenAudit, "$.message"),
                JsonPath.<String>read(unknownAudit, "$.message"));
        mockMvc.perform(json(get("/api/airfields/{id}/audit", privateId), viewer.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/airfields/{id}/audit", privateId), ownerASecond.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/airfields/{id}/audit", privateId), ownerB.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/airfields/{id}/audit", privateId))
                .andExpect(status().isUnauthorized());
        long commentsBeforeOwnerlessDenial = comments.findByEntityTypeAndEntityId(
                EntityType.AIRFIELD, privateId, PageRequest.of(0, 100)).getTotalElements();
        long auditsBeforeOwnerlessDenial = audits.count();
        mockMvc.perform(json(post("/api/airfields/{id}/comments", privateId), unrelatedPilot.token())
                        .content("{\"text\":\"ownerless private denial\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/airfields/{id}/comments", privateId), unrelatedPilot.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/airfields/{id}/comments", privateId), viewer.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/airfields/{id}/comments", privateId), ownerASecond.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/airfields/{id}/comments", privateId))
                .andExpect(status().isUnauthorized());
        assertEquals(commentsBeforeOwnerlessDenial, comments.findByEntityTypeAndEntityId(
                EntityType.AIRFIELD, privateId, PageRequest.of(0, 100)).getTotalElements());
        assertEquals(auditsBeforeOwnerlessDenial, audits.count());
        expectField(admin, privateId, 200);

        long fieldsBeforeDeniedCreates = airfields.count();
        long auditsBeforeDeniedCreates = audits.count();
        mockMvc.perform(json(post("/api/airfields"), unrelatedPilot.token())
                        .content("{\"name\":\"No owner\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/airfields"), viewer.token())
                        .content("{\"name\":\"Viewer create\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/airfields").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Anonymous create\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/airfields/{id}", publicId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Anonymous edit\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(json(post("/api/airfields"), ownerA.token())
                        .content("{\"name\":\"Takeover attempt\",\"latitude\":1,\"longitude\":2,"
                                + "\"ownerPilotId\":" + pilotB + "}"))
                .andExpect(status().isForbidden());
        assertEquals(fieldsBeforeDeniedCreates, airfields.count(), "denied creates must not persist airfields");
        assertEquals(auditsBeforeDeniedCreates, audits.count(), "denied creates must not add audit entries");
    }

    @Test
    void hiddenFlightRelationshipsAreRedactedAndExportsAndCorrectionPreserveTheEdge() throws Exception {
        String admin = login("privacy-admin", "StrongPrivacyPassword123!");
        Account managerA = register("flight-owner-a");
        Account managerB = register("flight-owner-b");
        Account managerC = register("flight-owner-c");
        Account dualManager = register("flight-dual-manager");
        Account switchManager = register("flight-switch-manager");
        Account viewerCandidate = register("flight-viewer");
        role(admin, viewerCandidate.userId(), "VIEWER");
        Account viewer = new Account(viewerCandidate.username(), login(viewerCandidate.username(), PASSWORD),
                viewerCandidate.userId());
        long pilotA = createPilot(admin, "Flight actual pilot");
        long pilotB = createPilot(admin, "New airfield owner");
        long pilotC = createPilot(admin, "Unrelated managed pilot");
        assign(admin, pilotA, managerA.userId());
        assign(admin, pilotB, managerB.userId());
        assign(admin, pilotC, managerC.userId());
        assign(admin, pilotB, dualManager.userId());
        assign(admin, pilotC, dualManager.userId());
        assign(admin, pilotA, switchManager.userId());
        assign(admin, pilotC, switchManager.userId());
        long modelA = createModel(admin, pilotA, "Flight privacy model");
        long modelB = createModel(admin, pilotB, "Other pilot model");
        long modelC = createModel(admin, pilotC, "Dual-manager actual pilot model");
        long privateId = id(createAirfield(managerA.token(), "Initially owned airfield", pilotA, null));
        String privateTransferKey = airfields.findById(privateId).orElseThrow().getTransferKey();
        long crossOwnedPrivateId = id(createAirfield(managerB.token(),
                "Private field for other actual pilot", pilotB, null));
        String crossOwnedPrivateKey = airfields.findById(crossOwnedPrivateId).orElseThrow().getTransferKey();
        long publicId = id(createAirfield(admin, "Public control airfield", null, "PUBLIC"));
        long flightId = createFlight(managerA.token(), pilotA, privateId, modelA);
        Flight persisted = flights.findWithAssociationsById(flightId).orElseThrow();
        long originalAirfieldId = persisted.getAirfield().getId();
        String originalAirfieldKey = persisted.getAirfield().getTransferKey();

        mockMvc.perform(json(get("/api/flights/{id}", flightId), managerA.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(privateId));
        long beforeNullWrites = flights.count();
        long auditsBeforeNullWrites = audits.count();
        mockMvc.perform(json(post("/api/flights"), managerA.token())
                        .content(flightCorrectionBody(pilotA, null, modelA, "Null airfield create")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(put("/api/flights/{id}", flightId), managerA.token())
                        .content(flightCorrectionBody(pilotA, null, modelA, "Null readable correction")))
                .andExpect(status().isBadRequest());
        Flight unchangedAfterNullWrites = flights.findWithAssociationsById(flightId).orElseThrow();
        assertEquals(beforeNullWrites, flights.count());
        assertEquals(auditsBeforeNullWrites, audits.count());
        assertEquals(originalAirfieldId, unchangedAfterNullWrites.getAirfield().getId());
        assertEquals("Initial flight", unchangedAfterNullWrites.getEvent());
        mockMvc.perform(json(get("/api/flights/{id}", Long.MAX_VALUE), managerA.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/flights/not-a-long"), managerA.token()))
                .andExpect(status().isBadRequest());
        long beforeAnonymousFlightWrites = flights.count();
        long auditsBeforeAnonymousFlightWrites = audits.count();
        mockMvc.perform(post("/api/flights").contentType(MediaType.APPLICATION_JSON)
                        .content(flightCorrectionBody(pilotA, publicId, modelA, "Anonymous create")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/flights/{id}", flightId).contentType(MediaType.APPLICATION_JSON)
                        .content(flightCorrectionBody(pilotA, publicId, modelA, "Anonymous correction")))
                .andExpect(status().isUnauthorized());
        assertEquals(beforeAnonymousFlightWrites, flights.count());
        assertEquals(auditsBeforeAnonymousFlightWrites, audits.count());
        long beforeUnknownPilotCreate = flights.count();
        long auditsBeforeUnknownPilotCreate = audits.count();
        mockMvc.perform(json(post("/api/flights"), admin)
                        .content(flightCorrectionBody(Long.MAX_VALUE, publicId, modelA, "Unknown pilot")))
                .andExpect(status().isNotFound());
        assertEquals(beforeUnknownPilotCreate, flights.count());
        assertEquals(auditsBeforeUnknownPilotCreate, audits.count());

        long dualManagerControlFlight = createFlight(dualManager.token(), pilotC, publicId, modelC);
        Pilot actualPilot = pilots.findById(pilotC).orElseThrow();
        AircraftModel actualPilotModel = models.findById(modelC).orElseThrow();
        String dualManagerRow = flightCsvRow("dual-manager-private-attempt", actualPilot.getTransferKey(),
                crossOwnedPrivateKey, actualPilotModel.getTransferKey(),
                Instant.parse("2035-02-04T04:05:06Z").toString(), "private airfield denied");
        MockMultipartFile dualManagerFile = flightCsv("dual-manager-private.csv", dualManagerRow);
        long beforeDualManagerDenials = flights.count();
        long auditsBeforeDualManagerDenials = audits.count();
        mockMvc.perform(json(post("/api/flights"), dualManager.token())
                        .content(flightCorrectionBody(pilotC, crossOwnedPrivateId, modelC,
                                "Owner profile does not authorize another pilot's private field")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(put("/api/flights/{id}", dualManagerControlFlight), dualManager.token())
                        .content(flightCorrectionBody(pilotC, crossOwnedPrivateId, modelC,
                                "Cross-owner private correction denied")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart(HttpMethod.POST, "/api/flight-transfers/preview")
                        .file(dualManagerFile).param("format", "csv").param("mode", "merge")
                        .header("Authorization", bearer(dualManager.token())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart(HttpMethod.POST, "/api/flight-transfers/import")
                        .file(dualManagerFile).param("format", "csv").param("mode", "merge")
                        .param("previewToken", "synthetic-token")
                        .header("Authorization", bearer(dualManager.token())))
                .andExpect(status().isBadRequest());
        assertEquals(beforeDualManagerDenials, flights.count());
        assertEquals(auditsBeforeDualManagerDenials, audits.count());
        assertEquals(publicId, flights.findWithAssociationsById(dualManagerControlFlight).orElseThrow()
                .getAirfield().getId());

        Instant adminPrivateTakeoff = Instant.parse("2035-02-04T04:05:06Z");
        long adminPrivateFlight = createFlightAt(
                admin, pilotC, crossOwnedPrivateId, modelC, adminPrivateTakeoff, "ADMIN private airfield flight");
        mockMvc.perform(json(put("/api/flights/{id}", adminPrivateFlight), admin)
                        .content(flightCorrectionBodyAt(pilotC, crossOwnedPrivateId, modelC, adminPrivateTakeoff,
                                "ADMIN private airfield correction")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(crossOwnedPrivateId));
        String adminPrivateCsv = mockMvc.perform(json(get("/api/flight-transfers/export")
                        .param("format", "csv"), admin).accept("text/csv; charset=UTF-8"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(adminPrivateCsv.contains(crossOwnedPrivateKey));
        assertTrue(adminPrivateCsv.contains("Private field for other actual pilot"));
        byte[] adminPrivateXlsx = mockMvc.perform(json(get("/api/flight-transfers/export")
                        .param("format", "xlsx"), admin)
                        .accept("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        String adminPrivateWorksheet = xlsxWorksheet(adminPrivateXlsx);
        assertTrue(adminPrivateWorksheet.contains(crossOwnedPrivateKey));
        assertTrue(adminPrivateWorksheet.contains("Private field for other actual pilot"));
        String ownerPrivateCsv = mockMvc.perform(json(get("/api/flight-transfers/export")
                        .param("format", "csv"), managerB.token()).accept("text/csv; charset=UTF-8"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(ownerPrivateCsv.contains(crossOwnedPrivateKey));
        assertTrue(ownerPrivateCsv.contains("Private field for other actual pilot"));
        assertReference(managerB.token(), crossOwnedPrivateKey, true);
        assertReference(dualManager.token(), crossOwnedPrivateKey, true);
        assertReference(managerC.token(), crossOwnedPrivateKey, false);

        MockMultipartFile adminPrivateFile = flightCsv("admin-private-airfield.csv",
                flightCsvRow("admin-private-airfield-import", actualPilot.getTransferKey(), crossOwnedPrivateKey,
                        actualPilotModel.getTransferKey(), Instant.parse("2035-02-05T04:05:06Z").toString(),
                        "ADMIN private import"));
        JsonNode adminPrivatePreview = MAPPER.readTree(mockMvc.perform(
                        multipart(HttpMethod.POST, "/api/flight-transfers/preview")
                                .file(adminPrivateFile).param("format", "csv").param("mode", "merge")
                                .header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, adminPrivatePreview.path("flights").path("create").intValue());
        JsonNode adminPrivateImport = MAPPER.readTree(mockMvc.perform(multipart(HttpMethod.POST, "/api/flight-transfers/import")
                        .file(adminPrivateFile).param("format", "csv").param("mode", "merge")
                        .param("previewToken", adminPrivatePreview.path("previewToken").asText())
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, adminPrivateImport.path("flights").path("create").intValue());
        Flight importedPrivateFlightRow = flights.findAll().stream()
                .filter(row -> "admin-private-airfield-import".equals(row.getTransferKey()))
                .findFirst().orElseThrow();
        Flight importedPrivateFlight = flights.findWithAssociationsById(importedPrivateFlightRow.getId()).orElseThrow();
        assertEquals(pilotC, importedPrivateFlight.getPilot().getId());
        assertEquals(modelC, importedPrivateFlight.getModel().getId());
        assertEquals(crossOwnedPrivateId, importedPrivateFlight.getAirfield().getId());
        assertEquals(crossOwnedPrivateKey, importedPrivateFlight.getAirfield().getTransferKey());
        mockMvc.perform(json(get("/api/flights/{id}", importedPrivateFlight.getId()), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pilotId").value(pilotC))
                .andExpect(jsonPath("$.modelId").value(modelC))
                .andExpect(jsonPath("$.airfieldId").value(crossOwnedPrivateId));

        mockMvc.perform(json(put("/api/airfields/{id}", privateId), admin)
                        .content("{\"name\":\"Now hidden from actual-pilot manager\",\"latitude\":12,\"longitude\":34,"
                                + "\"ownerPilotId\":" + pilotB + ",\"visibility\":\"PRIVATE\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(json(get("/api/flights/{id}", flightId), managerA.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(flightId))
                .andExpect(jsonPath("$.airfieldId").value(org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(json(get("/api/flights/{id}", flightId), managerC.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(json(get("/api/flights/{id}", flightId), viewer.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(privateId));
        mockMvc.perform(get("/api/flights/{id}", flightId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/flights"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/flight-transfers/export").param("format", "csv"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/flight-transfers/references").param("kind", "airfield"))
                .andExpect(status().isUnauthorized());
        assertFlightListAndAirfieldFilter(admin, flightId, privateId, true);
        assertFlightListAndAirfieldFilter(managerB.token(), flightId, privateId, true);
        assertFlightListAndAirfieldFilter(managerA.token(), flightId, privateId, false);
        assertFlightListAndAirfieldFilter(managerC.token(), flightId, privateId, false);
        assertFlightListAndAirfieldFilter(viewer.token(), flightId, privateId, false);
        mockMvc.perform(json(get("/api/flights").param("airfieldId", Long.toString(privateId)), managerA.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(json(get("/api/flights").param("airfieldId", Long.toString(Long.MAX_VALUE)), managerA.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(json(get("/api/flights/{id}", flightId), managerB.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(privateId));
        String ownerReferences = mockMvc.perform(json(get("/api/flight-transfers/references")
                        .param("kind", "airfield"), managerB.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(JsonPath.<List<String>>read(ownerReferences, "$.content[*].key").contains(privateTransferKey));
        mockMvc.perform(json(get("/api/flight-transfers/references").param("kind", "airfield"), managerA.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Public control airfield"));
        mockMvc.perform(json(get("/api/airfields/{id}/comments", privateId), managerA.token()))
                .andExpect(status().isNotFound());

        String csv = mockMvc.perform(json(get("/api/flight-transfers/export").param("format", "csv"), managerA.token())
                        .accept("text/csv; charset=UTF-8"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<String> csvRows = csv.lines().filter(line -> line.contains(persisted.getTransferKey())).toList();
        assertEquals(1, csvRows.size());
        String[] csvFields = csvRows.getFirst().split(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)", -1);
        assertEquals(15, csvFields.length);
        assertEquals("\"\"", csvFields[2], "hidden airfield key must be blank in CSV");
        assertEquals("\"\"", csvFields[12], "hidden airfield name must be blank in CSV");
        assertFalse(csvRows.getFirst().contains(originalAirfieldKey));
        assertFalse(csvRows.getFirst().contains("Now hidden from actual-pilot manager"));
        String hiddenFilterExport = mockMvc.perform(json(get("/api/flight-transfers/export")
                        .param("format", "csv").param("airfieldId", Long.toString(privateId)), managerA.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String unknownFilterExport = mockMvc.perform(json(get("/api/flight-transfers/export")
                        .param("format", "csv").param("airfieldId", Long.toString(Long.MAX_VALUE)), managerA.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(unknownFilterExport, hiddenFilterExport);
        assertEquals(1, hiddenFilterExport.lines().count(), "inaccessible filters return the header only");

        byte[] xlsx = mockMvc.perform(json(get("/api/flight-transfers/export").param("format", "xlsx"), managerA.token())
                        .accept("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        String worksheet = xlsxWorksheet(xlsx);
        String hiddenFlightXlsxRow = xlsxRowForTransferKey(worksheet, persisted.getTransferKey());
        int hiddenFlightRowNumber = Integer.parseInt(hiddenFlightXlsxRow.substring(
                "<row r=\"".length(), hiddenFlightXlsxRow.indexOf('"', "<row r=\"".length())));
        assertTrue(hiddenFlightXlsxRow.contains(
                "r=\"C" + hiddenFlightRowNumber + "\" t=\"inlineStr\"><is><t xml:space=\"preserve\"></t></is></c>"));
        assertTrue(hiddenFlightXlsxRow.contains(
                "r=\"M" + hiddenFlightRowNumber + "\" t=\"inlineStr\"><is><t xml:space=\"preserve\"></t></is></c>"));
        assertFalse(worksheet.contains(originalAirfieldKey));
        assertFalse(worksheet.contains("Now hidden from actual-pilot manager"));

        long writesBeforeUnavailableAirfield = flights.count();
        long auditsBeforeUnavailableAirfield = audits.count();
        mockMvc.perform(json(post("/api/flights"), managerA.token())
                        .content(flightCorrectionBody(pilotA, privateId, modelA, "Explicit hidden creation")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart(HttpMethod.POST, "/api/flight-transfers/preview")
                        .file(new MockMultipartFile("file", "anonymous.csv", "text/csv", new byte[0]))
                        .param("format", "csv").param("mode", "merge"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(multipart(HttpMethod.POST, "/api/flight-transfers/import")
                        .file(new MockMultipartFile("file", "anonymous.csv", "text/csv", new byte[0]))
                        .param("format", "csv").param("mode", "merge")
                        .param("previewToken", "synthetic-token"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(json(put("/api/flights/{id}", flightId), managerA.token())
                        .content(flightCorrectionBody(pilotA, privateId, modelA, "Explicit hidden correction")))
                .andExpect(status().isBadRequest());
        assertEquals(writesBeforeUnavailableAirfield, flights.count());
        assertEquals(auditsBeforeUnavailableAirfield, audits.count());

        long auditCount = audits.count();
        mockMvc.perform(json(get("/api/flights/{id}/audit", flightId), admin))
                .andExpect(status().isOk());
        Flight beforeAuthorizedNullWithPilotChange = flights.findWithAssociationsById(flightId).orElseThrow();
        long auditsBeforeAuthorizedNullWithPilotChange = audits.count();
        mockMvc.perform(json(put("/api/flights/{id}", flightId), switchManager.token())
                        .content(flightCorrectionBody(pilotC, null, modelC,
                                "Cannot preserve an inaccessible field while changing the actual pilot")))
                .andExpect(status().isBadRequest());
        Flight afterAuthorizedNullWithPilotChange = flights.findWithAssociationsById(flightId).orElseThrow();
        assertEquals(beforeAuthorizedNullWithPilotChange.getPilot().getId(),
                afterAuthorizedNullWithPilotChange.getPilot().getId());
        assertEquals(beforeAuthorizedNullWithPilotChange.getAirfield().getId(),
                afterAuthorizedNullWithPilotChange.getAirfield().getId());
        assertEquals(beforeAuthorizedNullWithPilotChange.getTransferKey(),
                afterAuthorizedNullWithPilotChange.getTransferKey());
        assertEquals(beforeAuthorizedNullWithPilotChange.getTakeoffAt(),
                afterAuthorizedNullWithPilotChange.getTakeoffAt());
        assertEquals(beforeAuthorizedNullWithPilotChange.getEvent(),
                afterAuthorizedNullWithPilotChange.getEvent());
        assertEquals(auditsBeforeAuthorizedNullWithPilotChange, audits.count());
        mockMvc.perform(json(put("/api/flights/{id}", flightId), managerA.token())
                        .content(flightCorrectionBody(pilotA, null, modelA, "Preserved hidden airfield")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(
                        org.hamcrest.Matchers.nullValue()));
        Flight corrected = flights.findWithAssociationsById(flightId).orElseThrow();
        assertEquals(originalAirfieldId, corrected.getAirfield().getId());
        assertEquals(originalAirfieldKey, corrected.getAirfield().getTransferKey());
        assertEquals(auditCount + 1, audits.count(), "one allowed correction adds exactly one audit row");
        mockMvc.perform(json(put("/api/flights/{id}", flightId), managerA.token())
                        .content(flightCorrectionBody(pilotB, null, modelB, "Cannot change actual pilot")))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put("/api/flights/{id}", flightId), managerA.token())
                        .content(flightCorrectionBody(pilotA, publicId, modelA, "Explicit replacement")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(publicId));
        Flight replaced = flights.findWithAssociationsById(flightId).orElseThrow();
        assertEquals(publicId, replaced.getAirfield().getId());

        long noWriteCount = flights.count();
        long auditBeforeDenied = audits.count();
        String guessedRow = String.join(",", List.of(
                "guessed-hidden-flight", persisted.getPilot().getTransferKey(), originalAirfieldKey,
                persisted.getModel().getTransferKey(), "[]", "2035-02-03T04:05:06Z",
                "60", "1", "", "true", "", "Pilot", "hidden airfield", "Model", "[]"));
        MockMultipartFile file = new MockMultipartFile("file", "hidden.csv", "text/csv",
                ("key,pilotKey,airfieldKey,modelKey,batteryKeys,takeoffAt,durationSeconds,"
                        + "takeoffLandingCount,event,eventIsNull,batteryConnectionMode,pilotName,airfieldName,"
                        + "modelName,batteryNames\r\n" + guessedRow + "\r\n").getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart(HttpMethod.POST, "/api/flight-transfers/preview")
                        .file(file).param("format", "csv").param("mode", "merge")
                        .header("Authorization", bearer(managerA.token())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart(HttpMethod.POST, "/api/flight-transfers/import")
                        .file(file).param("format", "csv").param("mode", "merge")
                        .param("previewToken", "synthetic-token")
                        .header("Authorization", bearer(managerA.token())))
                .andExpect(status().isBadRequest());
        assertEquals(noWriteCount, flights.count());
        assertEquals(auditBeforeDenied, audits.count());

        mockMvc.perform(json(get("/api/flights/{id}", flightId), managerB.token()))
                .andExpect(status().isOk());
        mockMvc.perform(json(post("/api/flights"), managerB.token())
                        .content(flightCorrectionBody(pilotA, privateId, modelA, "different actual pilot")))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/flights"), managerC.token())
                        .content(flightCorrectionBody(pilotA, privateId, modelA, "unrelated actual pilot")))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/flights"), viewer.token())
                        .content(flightCorrectionBody(pilotA, publicId, modelA, "viewer flight create")))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put("/api/flights/{id}", flightId), viewer.token())
                        .content(flightCorrectionBody(pilotA, publicId, modelA, "viewer flight correction")))
                .andExpect(status().isForbidden());
        assertEquals(originalAirfieldId, privateId);
        String adminFlight = mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(publicId, ((Number) JsonPath.read(adminFlight, "$.airfieldId")).longValue());
    }

    @Test
    void demotedOwnerProfileManagerKeepsAssignmentButLosesPrivateAirfieldAccess() throws Exception {
        String admin = login("privacy-admin", "StrongPrivacyPassword123!");
        Account demotedManagerCandidate = register("demoted-airfield-manager");
        Account activeManager = register("active-airfield-manager");
        Account viewerCandidate = register("airfield-viewer-control");
        role(admin, viewerCandidate.userId(), "VIEWER");
        Account viewer = new Account(viewerCandidate.username(), login(viewerCandidate.username(), PASSWORD),
                viewerCandidate.userId());

        long ownerPilot = createPilot(admin, "Demotion privacy owner profile");
        assign(admin, ownerPilot, demotedManagerCandidate.userId());
        assign(admin, ownerPilot, activeManager.userId());
        String privateResponse = createAirfield(
                demotedManagerCandidate.token(), "Demotion private airfield", ownerPilot, null);
        long privateId = id(privateResponse);
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), admin)
                        .content("{\"name\":\"Demotion private airfield\",\"latitude\":51.5,\"longitude\":-0.12}"))
                .andExpect(status().isOk());
        Airfield privateField = airfields.findById(privateId).orElseThrow();
        String privateKey = privateField.getTransferKey();
        long publicId = id(createAirfield(admin, "Demotion public control field", null, "PUBLIC"));
        long assignedPublicId = id(createAirfield(
                admin, "Demotion assigned public field", ownerPilot, "PUBLIC"));
        mockMvc.perform(json(get("/api/airfields/{id}", assignedPublicId), demotedManagerCandidate.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.ownerPilotId").value(ownerPilot))
                .andExpect(jsonPath("$.canEdit").value(true));
        mockMvc.perform(json(put("/api/airfields/{id}", assignedPublicId), demotedManagerCandidate.token())
                        .content("{\"name\":\"Demotion assigned public field edited by PILOT\","
                                + "\"latitude\":40.25,\"longitude\":-73.75}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Demotion assigned public field edited by PILOT"))
                .andExpect(jsonPath("$.canEdit").value(true));
        Airfield assignedPublicBeforeDemotion = airfields.findById(assignedPublicId).orElseThrow();
        assertEquals("Demotion assigned public field edited by PILOT", assignedPublicBeforeDemotion.getName());
        assertEquals(ownerPilot, assignedPublicBeforeDemotion.getOwnerPilot().getId());
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PUBLIC,
                assignedPublicBeforeDemotion.getVisibility());
        long modelId = createModel(demotedManagerCandidate.token(), ownerPilot, "Demotion privacy model");
        long flightId = createFlight(demotedManagerCandidate.token(), ownerPilot, privateId, modelId);
        Flight persistedFlight = flights.findWithAssociationsById(flightId).orElseThrow();
        String flightKey = persistedFlight.getTransferKey();
        mockMvc.perform(json(post("/api/airfields/{id}/comments", privateId), activeManager.token())
                        .content("{\"text\":\"retained private engagement\"}"))
                .andExpect(status().isCreated());

        expectField(admin, privateId, 200);
        expectField(demotedManagerCandidate.token(), privateId, 200);
        expectField(activeManager.token(), privateId, 200);
        assertReference(demotedManagerCandidate.token(), privateKey, true);
        assertFlightListAndAirfieldFilter(demotedManagerCandidate.token(), flightId, privateId, true);

        role(admin, demotedManagerCandidate.userId(), "VIEWER");
        String demotedViewer = login(demotedManagerCandidate.username(), PASSWORD);
        Pilot retainedAssignment = pilots.findWithManagersById(ownerPilot).orElseThrow();
        assertTrue(retainedAssignment.getManagers().stream()
                .anyMatch(manager -> manager.getId().equals(demotedManagerCandidate.userId())),
                "role demotion must not remove the pilot-manager assignment");

        String demotedPage = mockMvc.perform(json(get("/api/airfields")
                        .param("page", "0").param("size", "100"), demotedViewer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(JsonPath.<List<Integer>>read(demotedPage, "$.content[*].id")
                .contains(Math.toIntExact(privateId)));
        assertFalse(demotedPage.contains("Demotion private airfield"));
        String demotedReferences = mockMvc.perform(json(get("/api/flight-transfers/references")
                        .param("kind", "airfield").param("size", "100"), demotedViewer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(JsonPath.<List<String>>read(demotedReferences, "$.content[*].key").contains(privateKey));
        assertFalse(demotedReferences.contains("Demotion private airfield"));
        assertFalse(demotedReferences.contains("51.5, -0.12"));

        String hiddenFieldError = mockMvc.perform(json(get("/api/airfields/{id}", privateId), demotedViewer))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String unknownFieldError = mockMvc.perform(json(get("/api/airfields/{id}", Long.MAX_VALUE), demotedViewer))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertEquals(JsonPath.<String>read(hiddenFieldError, "$.message"),
                JsonPath.<String>read(unknownFieldError, "$.message"));
        String hiddenCommentError = mockMvc.perform(
                        json(get("/api/airfields/{id}/comments", privateId), demotedViewer))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String unknownCommentError = mockMvc.perform(
                        json(get("/api/airfields/{id}/comments", Long.MAX_VALUE), demotedViewer))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertEquals(JsonPath.<String>read(hiddenCommentError, "$.message"),
                JsonPath.<String>read(unknownCommentError, "$.message"));
        String hiddenAuditError = mockMvc.perform(
                        json(get("/api/airfields/{id}/audit", privateId), demotedViewer))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String unknownAuditError = mockMvc.perform(
                        json(get("/api/airfields/{id}/audit", Long.MAX_VALUE), demotedViewer))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertEquals(JsonPath.<String>read(hiddenAuditError, "$.message"),
                JsonPath.<String>read(unknownAuditError, "$.message"));

        String publicField = mockMvc.perform(json(get("/api/airfields/{id}", publicId), demotedViewer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.canEdit").value(false))
                .andReturn().getResponse().getContentAsString();
        assertTrue(publicField.contains("Demotion public control field"));
        assertTrue(demotedPage.contains("Demotion public control field"));
        assertTrue(JsonPath.<List<String>>read(demotedReferences, "$.content[*].name")
                .contains("Demotion public control field"));

        mockMvc.perform(json(get("/api/airfields/{id}", assignedPublicId), demotedViewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Demotion assigned public field edited by PILOT"))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.ownerPilotId").value(ownerPilot))
                .andExpect(jsonPath("$.canEdit").value(false));
        Airfield assignedPublicBeforeDeniedUpdate = airfields.findById(assignedPublicId).orElseThrow();
        long auditsBeforeAssignedPublicDeniedUpdate = audits.count();
        mockMvc.perform(json(put("/api/airfields/{id}", assignedPublicId), demotedViewer)
                        .content("{\"name\":\"demoted manager must not edit assigned public field\","
                                + "\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isForbidden());
        Airfield assignedPublicAfterDeniedUpdate = airfields.findById(assignedPublicId).orElseThrow();
        assertEquals(assignedPublicBeforeDeniedUpdate.getName(), assignedPublicAfterDeniedUpdate.getName());
        assertEquals(assignedPublicBeforeDeniedUpdate.getLatitude(), assignedPublicAfterDeniedUpdate.getLatitude());
        assertEquals(assignedPublicBeforeDeniedUpdate.getLongitude(), assignedPublicAfterDeniedUpdate.getLongitude());
        assertEquals(assignedPublicBeforeDeniedUpdate.getTransferKey(),
                assignedPublicAfterDeniedUpdate.getTransferKey());
        assertEquals(assignedPublicBeforeDeniedUpdate.getOwnerPilot().getId(),
                assignedPublicAfterDeniedUpdate.getOwnerPilot().getId());
        assertEquals(assignedPublicBeforeDeniedUpdate.getVisibility(), assignedPublicAfterDeniedUpdate.getVisibility());
        assertEquals(auditsBeforeAssignedPublicDeniedUpdate, audits.count(),
                "denied update of a retained-assignment public field must not add audit entries");

        String flightList = mockMvc.perform(json(get("/api/flights").param("size", "100"), demotedViewer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode listedFlight = null;
        for (JsonNode flight : MAPPER.readTree(flightList).path("content")) {
            if (flight.path("id").asLong() == flightId) {
                listedFlight = flight;
                break;
            }
        }
        assertTrue(listedFlight != null, "the flight remains visible after the airfield manager is demoted");
        assertTrue(listedFlight.path("airfieldId").isNull(), "the hidden airfield ID is serialized as null");
        assertFalse(flightList.contains("Demotion private airfield"));
        assertFalse(flightList.contains(privateKey));
        String hiddenFlightDetail = mockMvc.perform(json(get("/api/flights/{id}", flightId), demotedViewer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(flightId))
                .andExpect(jsonPath("$.airfieldId").value(org.hamcrest.Matchers.nullValue()))
                .andReturn().getResponse().getContentAsString();
        assertFalse(hiddenFlightDetail.contains("Demotion private airfield"));
        assertFalse(hiddenFlightDetail.contains(privateKey));
        for (Long filteredId : List.of(privateId, Long.MAX_VALUE)) {
            mockMvc.perform(json(get("/api/flights").param("airfieldId", filteredId.toString()), demotedViewer))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
                    .andExpect(jsonPath("$.content.length()").value(0));
        }

        long commentsBeforeDenials = comments.findByEntityTypeAndEntityId(
                EntityType.AIRFIELD, privateId, PageRequest.of(0, 100)).getTotalElements();
        long auditsBeforeDenials = audits.count();
        long fieldsBeforeDenials = airfields.count();
        long flightsBeforeDenials = flights.count();
        Airfield privateBeforeDenials = airfields.findById(privateId).orElseThrow();
        String hiddenCommentPostError = mockMvc.perform(json(
                        post("/api/airfields/{id}/comments", privateId), demotedViewer)
                        .content("{\"text\":\"demoted manager must not comment\"}"))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String unknownCommentPostError = mockMvc.perform(json(
                        post("/api/airfields/{id}/comments", Long.MAX_VALUE), demotedViewer)
                        .content("{\"text\":\"demoted manager must not comment\"}"))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertEquals(JsonPath.<String>read(hiddenCommentPostError, "$.message"),
                JsonPath.<String>read(unknownCommentPostError, "$.message"));
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), demotedViewer)
                        .content("{\"name\":\"demoted manager must not edit\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put("/api/airfields/{id}", publicId), demotedViewer)
                        .content("{\"name\":\"viewer cannot edit public field\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/flights"), demotedViewer)
                        .content(flightCorrectionBody(ownerPilot, privateId, modelId, "demoted flight write")))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put("/api/flights/{id}", flightId), demotedViewer)
                        .content(flightCorrectionBody(ownerPilot, privateId, modelId, "demoted flight correction")))
                .andExpect(status().isForbidden());
        assertEquals(commentsBeforeDenials, comments.findByEntityTypeAndEntityId(
                EntityType.AIRFIELD, privateId, PageRequest.of(0, 100)).getTotalElements());
        assertEquals(auditsBeforeDenials, audits.count());
        assertEquals(fieldsBeforeDenials, airfields.count());
        assertEquals(flightsBeforeDenials, flights.count());
        Airfield privateAfterDenials = airfields.findById(privateId).orElseThrow();
        assertEquals(privateBeforeDenials.getName(), privateAfterDenials.getName());
        assertEquals(privateBeforeDenials.getLatitude(), privateAfterDenials.getLatitude());
        assertEquals(privateBeforeDenials.getLongitude(), privateAfterDenials.getLongitude());
        assertEquals(privateBeforeDenials.getOwnerPilot().getId(), privateAfterDenials.getOwnerPilot().getId());
        assertEquals(privateBeforeDenials.getVisibility(), privateAfterDenials.getVisibility());

        String demotedCsv = mockMvc.perform(json(get("/api/flight-transfers/export")
                        .param("format", "csv"), demotedViewer).accept("text/csv; charset=UTF-8"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<String> demotedRows = demotedCsv.lines().filter(line -> line.contains(flightKey)).toList();
        assertEquals(1, demotedRows.size());
        String[] csvFields = demotedRows.getFirst().split(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)", -1);
        assertEquals("\"\"", csvFields[2], "demoted viewer export must blank the hidden airfield key");
        assertEquals("\"\"", csvFields[12], "demoted viewer export must blank the hidden airfield name");
        assertFalse(demotedRows.getFirst().contains(privateKey));
        assertFalse(demotedRows.getFirst().contains("Demotion private airfield"));
        String hiddenFilterExport = mockMvc.perform(json(get("/api/flight-transfers/export")
                        .param("format", "csv").param("airfieldId", Long.toString(privateId)), demotedViewer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String unknownFilterExport = mockMvc.perform(json(get("/api/flight-transfers/export")
                        .param("format", "csv").param("airfieldId", Long.toString(Long.MAX_VALUE)), demotedViewer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(unknownFilterExport, hiddenFilterExport);

        byte[] demotedXlsx = mockMvc.perform(json(get("/api/flight-transfers/export")
                        .param("format", "xlsx"), demotedViewer)
                        .accept("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        String demotedWorksheet = xlsxWorksheet(demotedXlsx);
        String hiddenFlightXlsxRow = xlsxRowForTransferKey(demotedWorksheet, flightKey);
        int rowNumber = Integer.parseInt(hiddenFlightXlsxRow.substring(
                "<row r=\"".length(), hiddenFlightXlsxRow.indexOf('"', "<row r=\"".length())));
        assertTrue(hiddenFlightXlsxRow.contains(
                "r=\"C" + rowNumber + "\" t=\"inlineStr\"><is><t xml:space=\"preserve\"></t></is></c>"));
        assertTrue(hiddenFlightXlsxRow.contains(
                "r=\"M" + rowNumber + "\" t=\"inlineStr\"><is><t xml:space=\"preserve\"></t></is></c>"));
        assertFalse(demotedWorksheet.contains(privateKey));
        assertFalse(demotedWorksheet.contains("Demotion private airfield"));

        expectField(activeManager.token(), privateId, 200);
        assertReference(activeManager.token(), privateKey, true);
        mockMvc.perform(json(get("/api/airfields/{id}", privateId), activeManager.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canEdit").value(true));
        mockMvc.perform(json(get("/api/flights/{id}", flightId), activeManager.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(privateId));
        String activeManagerCsv = mockMvc.perform(json(get("/api/flight-transfers/export")
                        .param("format", "csv"), activeManager.token()).accept("text/csv; charset=UTF-8"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String activeFlightRow = activeManagerCsv.lines().filter(line -> line.contains(flightKey))
                .findFirst().orElseThrow();
        assertTrue(activeFlightRow.contains(privateKey));
        assertTrue(activeFlightRow.contains("Demotion private airfield"));
        mockMvc.perform(json(get("/api/airfields/{id}", privateId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canEdit").value(true));
        assertReference(admin, privateKey, true);
        mockMvc.perform(json(get("/api/flights/{id}", flightId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(privateId));
        String adminCsv = mockMvc.perform(json(get("/api/flight-transfers/export")
                        .param("format", "csv"), admin).accept("text/csv; charset=UTF-8"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String adminFlightRow = adminCsv.lines().filter(line -> line.contains(flightKey))
                .findFirst().orElseThrow();
        assertTrue(adminFlightRow.contains(privateKey));
        assertTrue(adminFlightRow.contains("Demotion private airfield"));
        assertReference(viewer.token(), privateKey, false);
        expectField(viewer.token(), privateId, 404);
        mockMvc.perform(json(get("/api/airfields/{id}", publicId), viewer.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canEdit").value(false));
    }

    private void expectField(String token, long id, int expectedStatus) throws Exception {
        mockMvc.perform(json(get("/api/airfields/{id}", id), token)).andExpect(status().is(expectedStatus));
    }

    private void assertAirfieldList(String token, Long pilotId, Set<Long> expectedIds) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/airfields").param("page", "0").param("size", "100");
        if (pilotId != null) {
            request.param("pilotId", Long.toString(pilotId));
        }
        String response = mockMvc.perform(json(request, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(expectedIds.size()))
                .andReturn().getResponse().getContentAsString();
        JsonNode content = MAPPER.readTree(response).path("content");
        assertTrue(content.isArray(), "airfield list content must be an array");
        assertEquals(expectedIds.size(), content.size(), "complete result count for pilotId " + pilotId);
        Set<Long> actualIds = new HashSet<>();
        for (JsonNode item : content) {
            JsonNode id = item.path("id");
            assertTrue(id.isIntegralNumber(), "each listed airfield must have an integer id");
            actualIds.add(id.longValue());
        }
        assertEquals(expectedIds, actualIds, "complete airfield result set for pilotId " + pilotId);
    }

    private void page(String token, long expected, List<Long> requiredIds) throws Exception {
        String body = mockMvc.perform(json(get("/api/airfields").param("page", "0").param("size", "100"), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(expected))
                .andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(body, "$.content[*].id");
        for (Long requiredId : requiredIds) {
            assertTrue(ids.contains(requiredId.intValue()), "expected visible airfield " + requiredId);
        }
    }

    private void pageSegment(String token, int page, int size, int expectedTotal, int expectedContent) throws Exception {
        mockMvc.perform(json(get("/api/airfields").param("page", Integer.toString(page))
                        .param("size", Integer.toString(size)), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(expectedTotal))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(expectedContent));
    }

    private void assertReference(String token, String key, boolean expected) throws Exception {
        String result = mockMvc.perform(json(get("/api/flight-transfers/references")
                        .param("kind", "airfield").param("size", "100"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> keys = JsonPath.read(result, "$.content[*].key");
        assertEquals(expected, keys.contains(key));
    }

    private void assertFlightListAndAirfieldFilter(
            String token, long flightId, long airfieldId, boolean canReadAirfield) throws Exception {
        String listBody = mockMvc.perform(json(get("/api/flights").param("page", "0").param("size", "100"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        com.fasterxml.jackson.databind.JsonNode content = MAPPER.readTree(listBody).path("content");
        com.fasterxml.jackson.databind.JsonNode matching = null;
        for (com.fasterxml.jackson.databind.JsonNode flight : content) {
            if (flight.path("id").asLong() == flightId) {
                matching = flight;
                break;
            }
        }
        assertTrue(matching != null, "flight remains visible in list for caller");
        if (canReadAirfield) {
            assertEquals(airfieldId, matching.path("airfieldId").asLong());
        } else {
            assertTrue(matching.path("airfieldId").isNull(), "hidden airfield response is required-null");
        }
        MockHttpServletRequestBuilder filter = json(get("/api/flights")
                .param("airfieldId", Long.toString(airfieldId)), token);
        var filtered = mockMvc.perform(filter).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        com.fasterxml.jackson.databind.JsonNode filteredPage = MAPPER.readTree(filtered);
        if (canReadAirfield) {
            assertEquals(1, filteredPage.path("totalElements").asInt());
            assertEquals(flightId, filteredPage.path("content").path(0).path("id").asLong());
        } else {
            assertEquals(0, filteredPage.path("totalElements").asInt());
            assertEquals(0, filteredPage.path("content").size());
        }
    }

    private JsonNode stateSnapshot(String token) throws Exception {
        String content = mockMvc.perform(json(get("/api/data-transfers/backup"), token)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(content);
    }

    private List<String> snapshotShareKeys(JsonNode snapshot, String airfieldKey) {
        for (JsonNode airfield : snapshot.path("airfields")) {
            if (airfieldKey.equals(airfield.path("key").asText())) {
                List<String> keys = new java.util.ArrayList<>();
                airfield.path("sharedPilotKeys").forEach(value -> keys.add(value.asText()));
                return keys;
            }
        }
        throw new AssertionError("Backup snapshot has no airfield " + airfieldKey);
    }

    private void runAllowedTransfer(String adminToken, String token, String format, String label, long pilotId,
            String airfieldKey, long modelId, String takeoffAt) throws Exception {
        String key = "share-transfer-" + UUID.randomUUID();
        List<String> row = transferRow(key, pilots.findById(pilotId).orElseThrow().getTransferKey(), airfieldKey,
                models.findById(modelId).orElseThrow().getTransferKey(), takeoffAt, label);
        MockMultipartFile transfer = transferFile(format, List.of(row));
        JsonNode beforePreview = stateSnapshot(adminToken);
        var previewResult = mockMvc.perform(multipart(HttpMethod.POST, "/api/flight-transfers/preview")
                        .file(transfer).param("format", format).param("mode", "merge")
                        .header("Authorization", bearer(token)))
                .andReturn();
        assertEquals(200, previewResult.getResponse().getStatus(),
                format + " preview failed: " + previewResult.getResponse().getContentAsString());
        String preview = previewResult.getResponse().getContentAsString();
        assertEquals(beforePreview, stateSnapshot(adminToken), format + " preview is read-only");
        assertEquals(1, MAPPER.readTree(preview).path("flights").path("create").intValue(),
                format + " positive preview identifies one new flight");
        var importResult = mockMvc.perform(multipart(HttpMethod.POST, "/api/flight-transfers/import")
                        .file(transfer).param("format", format).param("mode", "merge")
                        .param("previewToken", MAPPER.readTree(preview).path("previewToken").asText())
                        .header("Authorization", bearer(token)))
                .andReturn();
        assertEquals(200, importResult.getResponse().getStatus(),
                format + " commit failed: " + importResult.getResponse().getContentAsString());
        assertEquals(1, MAPPER.readTree(importResult.getResponse().getContentAsString())
                .path("flights").path("create").intValue(), format + " commit reports one created flight");
        Flight persisted = flights.findAll().stream().filter(flight -> key.equals(flight.getTransferKey()))
                .findFirst().orElseThrow(() -> new AssertionError(format + " expected flight key was not persisted"));
        Flight persistedWithRelations = flights.findWithAssociationsById(persisted.getId()).orElseThrow();
        assertEquals(pilotId, persistedWithRelations.getPilot().getId(), format + " imported actual pilot");
        assertEquals(modelId, persistedWithRelations.getModel().getId(), format + " imported model");
        assertEquals(airfields.findAll().stream().filter(field -> airfieldKey.equals(field.getTransferKey()))
                .findFirst().orElseThrow().getId(), persistedWithRelations.getAirfield().getId(),
                format + " imported airfield");
    }

    private MockMultipartFile transferFile(String format, List<List<String>> rows) throws Exception {
        byte[] bytes;
        if (format.equals("csv")) {
            bytes = FlightImportFixtures.csv(rows, false);
        } else {
            bytes = FlightImportFixtures.zip(FlightImportFixtures.workbook(rows, false));
        }
        return new MockMultipartFile("file", "shared-private." + format,
                format.equals("csv") ? "text/csv" : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                bytes);
    }

    private List<String> transferRow(String key, String pilotKey, String airfieldKey, String modelKey,
            String takeoffAt, String event) {
        return List.of(key, pilotKey, airfieldKey, modelKey, "[]", takeoffAt, "60", "1",
                event, "false", "", "Synthetic pilot", "Synthetic airfield", "Synthetic model", "[]");
    }

    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder transferPreview(
            String token, String format, List<String> row)
            throws Exception {
        return multipart(HttpMethod.POST, "/api/flight-transfers/preview")
                .file(transferFile(format, List.of(row))).param("format", format).param("mode", "merge")
                .header("Authorization", bearer(token));
    }

    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder transferImport(
            String token, String format, List<String> row, String previewToken) throws Exception {
        return multipart(HttpMethod.POST, "/api/flight-transfers/import")
                .file(transferFile(format, List.of(row))).param("format", format).param("mode", "merge")
                .param("previewToken", previewToken).header("Authorization", bearer(token));
    }

    private String createAirfield(String token, String name, Long ownerPilotId, String visibility) throws Exception {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("name", name);
        body.put("latitude", 12);
        body.put("longitude", 34);
        if (ownerPilotId != null) {
            body.put("ownerPilotId", ownerPilotId);
        }
        if (visibility != null) {
            body.put("visibility", visibility);
        }
        return mockMvc.perform(json(post("/api/airfields"), token).content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private long createPilot(String token, String name) throws Exception {
        String response = mockMvc.perform(json(post("/api/pilots"), token)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private void assign(String token, long pilotId, long userId) throws Exception {
        mockMvc.perform(json(post("/api/pilots/{id}/managers", pilotId), token)
                        .content("{\"userId\":" + userId + "}"))
                .andExpect(status().isOk());
    }

    private long createModel(String token, long pilotId, String name) throws Exception {
        String response = mockMvc.perform(json(post("/api/models"), token)
                        .content("{\"pilotId\":" + pilotId + ",\"name\":\"" + name
                                + "\",\"status\":\"READY\",\"type\":\"PLANE\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(response);
    }

    private long createFlight(String token, long pilotId, long airfieldId, long modelId) throws Exception {
        return id(mockMvc.perform(json(post("/api/flights"), token)
                        .content(flightCorrectionBody(pilotId, airfieldId, modelId, "Initial flight")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private String flightCorrectionBody(long pilotId, Long airfieldId, long modelId, String event) throws Exception {
        return flightCorrectionBodyAt(pilotId, airfieldId, modelId,
                Instant.parse("2035-02-03T04:05:06Z").plusSeconds(modelId * 120L), event);
    }

    private String flightCorrectionBodyAt(
            long pilotId, Long airfieldId, long modelId, Instant takeoffAt, String event) throws Exception {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("airfieldId", airfieldId);
        body.put("modelId", modelId);
        body.put("batteryIds", List.of());
        body.put("takeoffAt", takeoffAt.toString());
        body.put("durationSeconds", 60);
        body.put("takeoffLandingCount", 1);
        body.put("event", event);
        return MAPPER.writeValueAsString(body);
    }

    private long createFlightAt(
            String token, long pilotId, long airfieldId, long modelId, Instant takeoffAt, String event)
            throws Exception {
        return id(mockMvc.perform(json(post("/api/flights"), token)
                        .content(flightCorrectionBodyAt(pilotId, airfieldId, modelId, takeoffAt, event)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private MockMultipartFile flightCsv(String filename, String row) {
        String content = "key,pilotKey,airfieldKey,modelKey,batteryKeys,takeoffAt,durationSeconds,"
                + "takeoffLandingCount,event,eventIsNull,batteryConnectionMode,pilotName,airfieldName,modelName,"
                + "batteryNames\r\n" + row + "\r\n";
        return new MockMultipartFile("file", filename, "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }

    private String flightCsvRow(
            String key, String pilotKey, String airfieldKey, String modelKey, String takeoffAt, String event) {
        return String.join(",", List.of(key, pilotKey, airfieldKey, modelKey, "[]", takeoffAt,
                "60", "1", event, "false", "", "Synthetic pilot", "Synthetic airfield", "Synthetic model", "[]"));
    }

    private Account register(String prefix) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("name", username, "username", username, "email",
                                "synthetic-" + username + "@example.org", "password", PASSWORD))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new Account(username, JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue());
    }

    private String login(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private void role(String token, long userId, String role) throws Exception {
        mockMvc.perform(json(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/users/{id}/role", userId), token)
                        .content("{\"role\":\"" + role + "\"}"))
                .andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.contentType(MediaType.APPLICATION_JSON).header("Authorization", bearer(token));
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private long id(String response) {
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private String xlsxWorksheet(byte[] bytes) throws Exception {
        try (ZipInputStream zip = new ZipInputStream(new java.io.ByteArrayInputStream(bytes))) {
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.getName().equals("xl/worksheets/sheet1.xml")) {
                    return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new AssertionError("Exported XLSX has no worksheet.");
    }

    private String xlsxRowForTransferKey(String worksheet, String transferKey) {
        java.util.regex.Matcher rows = java.util.regex.Pattern.compile(
                "(?s)<row r=\"(\\d+)\"[^>]*>.*?</row>").matcher(worksheet);
        while (rows.find()) {
            if (rows.group().contains(transferKey)) {
                return rows.group();
            }
        }
        throw new AssertionError("Exported XLSX has no row for flight " + transferKey);
    }

    private record Account(String username, String token, long userId) {
    }
}
