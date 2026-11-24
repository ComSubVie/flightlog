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
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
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
    private AuditEntryRepository audits;

    @AfterEach
    void clearAirfieldPrivacyFixtures() {
        flights.deleteAll();
        airfields.deleteAll();
        audits.deleteAll();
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

        page(admin, 2, List.of(privateId, publicId));
        page(ownerA.token(), 2, List.of(privateId, publicId));
        page(ownerASecond.token(), 2, List.of(privateId, publicId));
        page(ownerB.token(), 1, List.of(publicId));
        page(unrelatedPilot.token(), 1, List.of(publicId));
        page(viewer.token(), 1, List.of(publicId));
        assertReference(admin, privateTransferKey, true);
        assertReference(ownerA.token(), privateTransferKey, true);
        assertReference(unrelatedPilot.token(), privateTransferKey, false);
        assertReference(viewer.token(), privateTransferKey, false);
        mockMvc.perform(get("/api/flight-transfers/references").param("kind", "airfield"))
                .andExpect(status().isUnauthorized());

        for (int index = 0; index < 21; index++) {
            createAirfield(admin, "Paged public field " + index, null, null);
        }
        pageSegment(admin, 0, 20, 23, 20);
        pageSegment(admin, 1, 20, 23, 3);
        pageSegment(ownerA.token(), 1, 20, 23, 3);
        pageSegment(ownerB.token(), 1, 20, 22, 2);
        pageSegment(unrelatedPilot.token(), 1, 20, 22, 2);
        pageSegment(viewer.token(), 1, 20, 22, 2);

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
        mockMvc.perform(json(post("/api/airfields/{id}/comments", privateId), unrelatedPilot.token())
                        .content("{\"text\":\"must not persist\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/airfields/{id}/audit", privateId), viewer.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(get("/api/airfields/{id}/comments", privateId), viewer.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(post("/api/airfields/{id}/comments", privateId), viewer.token())
                        .content("{\"text\":\"viewer denied\"}"))
                .andExpect(status().isNotFound());
        assertEquals(auditCount + 1, audits.count(), "only the successful comment is audited");

        mockMvc.perform(json(put("/api/airfields/{id}", privateId), ownerA.token())
                        .content("{\"name\":\"Owner manager update\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Owner manager update"))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.ownerPilotId").value(pilotA));
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), unrelatedPilot.token())
                        .content("{\"name\":\"hidden target\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isNotFound());
        long auditsBeforeDeniedUpdates = audits.count();
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), ownerA.token())
                        .content("{\"name\":\"owner takeover\",\"latitude\":1,\"longitude\":2,"
                                + "\"ownerPilotId\":" + pilotB + "}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), viewer.token())
                        .content("{\"name\":\"viewer target\",\"latitude\":1,\"longitude\":2}"))
                .andExpect(status().isForbidden());
        assertEquals(auditsBeforeDeniedUpdates, audits.count(), "denied updates must not write audit entries");

        mockMvc.perform(json(delete("/api/pilots/{id}/managers/{userId}", pilotA, ownerA.userId()), admin))
                .andExpect(status().isNoContent());
        expectField(ownerA.token(), privateId, 404);
        expectField(ownerASecond.token(), privateId, 200);
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), ownerASecond.token())
                        .content("{\"name\":\"Public alpha\",\"latitude\":1,\"longitude\":2,\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.visibility").value("PUBLIC"));
        expectField(unrelatedPilot.token(), privateId, 200);
        mockMvc.perform(json(put("/api/airfields/{id}", privateId), unrelatedPilot.token())
                        .content("{\"name\":\"public read is not edit\",\"latitude\":3,\"longitude\":4}"))
                .andExpect(status().isForbidden());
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
        expectField(admin, privateId, 200);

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
    }

    @Test
    void hiddenFlightRelationshipsAreRedactedAndExportsAndCorrectionPreserveTheEdge() throws Exception {
        String admin = login("privacy-admin", "StrongPrivacyPassword123!");
        Account managerA = register("flight-owner-a");
        Account managerB = register("flight-owner-b");
        Account managerC = register("flight-owner-c");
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
        long modelA = createModel(admin, pilotA, "Flight privacy model");
        long modelB = createModel(admin, pilotB, "Other pilot model");
        long privateId = id(createAirfield(managerA.token(), "Initially owned airfield", pilotA, null));
        long publicId = id(createAirfield(admin, "Public control airfield", null, "PUBLIC"));
        long flightId = createFlight(managerA.token(), pilotA, privateId, modelA);
        Flight persisted = flights.findWithAssociationsById(flightId).orElseThrow();
        long originalAirfieldId = persisted.getAirfield().getId();
        String originalAirfieldKey = persisted.getAirfield().getTransferKey();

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
        mockMvc.perform(json(get("/api/flights"), managerA.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].airfieldId").value(
                        org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(json(get("/api/flights").param("airfieldId", Long.toString(privateId)), managerA.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(json(get("/api/flights").param("airfieldId", Long.toString(Long.MAX_VALUE)), managerA.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(json(get("/api/flights/{id}", flightId), managerB.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.airfieldId").value(privateId));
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
        assertTrue(worksheet.contains(
                "r=\"C2\" t=\"inlineStr\"><is><t xml:space=\"preserve\"></t></is></c>"));
        assertTrue(worksheet.contains(
                "r=\"M2\" t=\"inlineStr\"><is><t xml:space=\"preserve\"></t></is></c>"));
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

    private void expectField(String token, long id, int expectedStatus) throws Exception {
        mockMvc.perform(json(get("/api/airfields/{id}", id), token)).andExpect(status().is(expectedStatus));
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
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("pilotId", pilotId);
        body.put("airfieldId", airfieldId);
        body.put("modelId", modelId);
        body.put("batteryIds", List.of());
        body.put("takeoffAt", Instant.parse("2035-02-03T04:05:06Z").plusSeconds(modelId * 120L).toString());
        body.put("durationSeconds", 60);
        body.put("takeoffLandingCount", 1);
        body.put("event", event);
        return MAPPER.writeValueAsString(body);
    }

    private Account register(String prefix) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("username", username, "password", PASSWORD))))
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

    private record Account(String username, String token, long userId) {
    }
}
