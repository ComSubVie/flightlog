package com.flightlog.backend;

import static com.flightlog.backend.AeroclubApiSupport.MAPPER;
import static com.flightlog.backend.AeroclubApiSupport.aeroclub;
import static com.flightlog.backend.AeroclubApiSupport.airfieldIn;
import static com.flightlog.backend.AeroclubApiSupport.airfieldRecord;
import static com.flightlog.backend.AeroclubApiSupport.bearer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.flightlog.backend.airfield.AeroclubSource;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.airfield.AirfieldVisibility;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * An Aeroclub-linked airfield is always public. Linked private state is rejected through the ordinary update and
 * through backup Merge and Replace without any write; unlinked private airfields keep their behavior. Access
 * checks run before the visibility rule. All data is synthetic.
 */
@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=visibility-admin",
        "flightlog.bootstrap-admin.password=VisibilityAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:aeroclub-visibility;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class AeroclubVisibilityApiTest {
    private static final String PASSWORD = "VisibilityAdmin2026!";
    private static final String RULE = "Aeroclub-linked airfields must be public";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AirfieldRepository airfields;
    @Autowired
    private PilotRepository pilots;
    @Autowired
    private UserAccountRepository users;
    @Autowired
    private AuditEntryRepository audits;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void ordinaryUpdateCannotLeaveALinkedAirfieldPrivate() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("visibility-admin");
        Airfield linked = linkedField("upd-linked");
        Airfield plain = plainField("upd-plain", AirfieldVisibility.PUBLIC);
        JsonNode before = api.exportJson(token);
        long auditsBefore = audits.count();

        JsonNode rejected = api.json(update(linked, token, "\"visibility\":\"PRIVATE\"").andExpect(status().isBadRequest()));
        assertEquals(RULE, rejected.path("message").asText());
        assertEquals(before, api.exportJson(token), "the rejected update wrote nothing");
        assertEquals(auditsBefore, audits.count(), "the rejected update wrote no audit entry");

        update(linked, token, "\"visibility\":\"PUBLIC\"").andExpect(status().isOk());
        update(linked, token, "\"websiteUrl\":null").andExpect(status().isOk())
                .andExpect(jsonPath("$.visibility").value("PUBLIC"));
        // An unlinked airfield keeps its existing rules and may become private.
        update(plain, token, "\"visibility\":\"PRIVATE\"").andExpect(status().isOk())
                .andExpect(jsonPath("$.visibility").value("PRIVATE"));
        update(plain, token, "\"visibility\":\"PUBLIC\"").andExpect(status().isOk());
    }

    @Test
    void accessChecksTakePrecedenceOverTheVisibilityRule() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String adminToken = api.login("visibility-admin");
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Pilot owner = pilots.saveAndFlush(new Pilot("Owner " + suffix, null, null));
        UserAccount manager = users.saveAndFlush(new UserAccount("manager-" + suffix,
                passwordEncoder.encode(PASSWORD), UserRole.PILOT));
        owner.getManagers().add(manager);
        pilots.saveAndFlush(owner);
        users.saveAndFlush(new UserAccount("stranger-" + suffix, passwordEncoder.encode(PASSWORD), UserRole.PILOT));
        users.saveAndFlush(new UserAccount("viewer-" + suffix, passwordEncoder.encode(PASSWORD), UserRole.VIEWER));
        Airfield linked = linkedField("prec-linked");
        linked.updatePrivacy(owner, AirfieldVisibility.PUBLIC);
        airfields.saveAndFlush(linked);
        long auditsBefore = audits.count();

        mockMvc.perform(put("/api/airfields/" + linked.getId()).contentType(MediaType.APPLICATION_JSON)
                .content(body("\"visibility\":\"PRIVATE\""))).andExpect(status().isUnauthorized());
        update(linked, api.login("viewer-" + suffix), "\"visibility\":\"PRIVATE\"").andExpect(status().isForbidden());
        update(linked, api.login("stranger-" + suffix), "\"visibility\":\"PRIVATE\"")
                .andExpect(status().isForbidden());
        assertEquals(auditsBefore, audits.count());
        // The authorized managing pilot reaches the rule and is rejected; an allowed update still works.
        String managerToken = api.login("manager-" + suffix);
        assertEquals(RULE, api.json(update(linked, managerToken, "\"visibility\":\"PRIVATE\"")
                .andExpect(status().isBadRequest())).path("message").asText());
        update(linked, managerToken, "\"visibility\":\"PUBLIC\"").andExpect(status().isOk());
        assertEquals(AirfieldVisibility.PUBLIC, byKey("prec-linked").getVisibility());
        assertEquals(owner.getId(), byKey("prec-linked").getOwnerPilot().getId());
        // Everyone who can read public airfields sees the linked airfield and its provenance.
        for (String name : List.of("viewer-" + suffix, "stranger-" + suffix)) {
            mockMvc.perform(get("/api/airfields/" + linked.getId())
                    .header(HttpHeaders.AUTHORIZATION, bearer(api.login(name)))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.aeroclub.clubId").exists());
        }
        assertTrue(adminCanStillRead(adminToken, linked));
    }

    @Test
    void mergeRejectsLinkedPrivateResultsWithoutWritesAndStillAcceptsLegalInput() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("visibility-admin");
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Pilot owner = pilots.saveAndFlush(new Pilot("Merge owner " + suffix, null, null));
        Airfield candidate = plainField("mrg-cand-" + suffix, AirfieldVisibility.PRIVATE);
        candidate.updatePrivacy(owner, AirfieldVisibility.PRIVATE);
        airfields.saveAndFlush(candidate);
        Airfield existingLinked = linkedField("mrg-linked-" + suffix);
        existingLinked.updatePrivacy(owner, AirfieldVisibility.PUBLIC);
        airfields.saveAndFlush(existingLinked);
        String candidateKey = candidate.getTransferKey();

        // An unlinked private airfield in an ordinary Merge stays private and is accepted.
        ObjectNode ordinary = (ObjectNode) api.exportJson(token);
        ((ObjectNode) airfieldIn(ordinary, candidateKey)).put("name", "Renamed " + suffix);
        accepted(api, token, MAPPER.writeValueAsString(ordinary), "merge");
        assertEquals(AirfieldVisibility.PRIVATE, byKey(candidateKey).getVisibility());

        List<ObjectNode> rejectedRecords = List.of(
                // Linking the private candidate while requesting private.
                link(candidateKey, "9" + suffix + "a", "PRIVATE"),
                // Linking the private candidate with visibility omitted keeps it private, so it is rejected.
                link(candidateKey, "9" + suffix + "b", null),
                // Creating a linked airfield as private.
                link("mrg-new-" + suffix, "9" + suffix + "c", "PRIVATE"),
                // A stored linked airfield cannot be changed to private.
                visibilityOnly(existingLinked.getTransferKey(), "PRIVATE", existingLinked));
        for (ObjectNode record : rejectedRecords) {
            JsonNode before = api.exportJson(token);
            long auditsBefore = audits.count();
            String file = AeroclubApiSupport.mergeFile(before, List.of(record));
            JsonNode rejected = api.json(api.preview(file, token, "merge").andExpect(status().isBadRequest()));
            assertEquals(RULE, rejected.path("message").asText());
            api.importFile(file, token, "unused", "merge").andExpect(status().isBadRequest());
            assertEquals(before, api.exportJson(token), "a rejected Merge wrote nothing");
            assertEquals(auditsBefore, audits.count());
        }

        // Legal: the explicit link makes the private candidate public and keeps owner, shares, and identity.
        String file = AeroclubApiSupport.mergeFile(api.exportJson(token),
                List.of(link(candidateKey, "9" + suffix + "d", "PUBLIC")));
        accepted(api, token, file, "merge");
        Airfield linked = byKey(candidateKey);
        assertEquals(AirfieldVisibility.PUBLIC, linked.getVisibility());
        assertEquals(owner.getId(), linked.getOwnerPilot().getId());
        assertEquals(candidate.getId(), linked.getId());
        // A new linked airfield with omitted visibility is public.
        String created = AeroclubApiSupport.mergeFile(api.exportJson(token),
                List.of(link("mrg-created-" + suffix, "9" + suffix + "e", null)));
        accepted(api, token, created, "merge");
        assertEquals(AirfieldVisibility.PUBLIC, byKey("mrg-created-" + suffix).getVisibility());
    }

    @Test
    void replaceRejectsLinkedPrivateResultsWithoutWritesAndAcceptsUnlinkedPrivate() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("visibility-admin");
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        linkedField("rep-linked-" + suffix);
        plainField("rep-plain-" + suffix, AirfieldVisibility.PRIVATE);
        ObjectNode snapshot = (ObjectNode) api.exportJson(token);
        JsonNode before = api.exportJson(token);
        long auditsBefore = audits.count();

        ObjectNode linkedPrivate = snapshot.deepCopy();
        ((ObjectNode) airfieldIn(linkedPrivate, "rep-linked-" + suffix)).put("visibility", "PRIVATE");
        String file = MAPPER.writeValueAsString(linkedPrivate);
        JsonNode rejected = api.json(api.preview(file, token, "replace").andExpect(status().isBadRequest()));
        assertEquals(RULE, rejected.path("message").asText());
        api.importFile(file, token, "unused", "replace", true).andExpect(status().isBadRequest());
        assertEquals(before, api.exportJson(token), "a rejected Replace wrote nothing");
        assertEquals(auditsBefore, audits.count());

        // Unlinked private data and a valid public linked snapshot are accepted unchanged.
        String valid = MAPPER.writeValueAsString(snapshot);
        accepted(api, token, valid, "replace", true);
        String fresh = api.login("visibility-admin");
        JsonNode restored = api.exportJson(fresh);
        assertEquals("PRIVATE", airfieldIn(restored, "rep-plain-" + suffix).path("visibility").asText());
        assertEquals("PUBLIC", airfieldIn(restored, "rep-linked-" + suffix).path("visibility").asText());
        assertTrue(airfieldIn(restored, "rep-linked-" + suffix).at("/aeroclub/clubId").isTextual());
    }

    // ------------------------------------------------------------------ helpers

    private void accepted(AeroclubApiSupport api, String token, String file, String mode) throws Exception {
        accepted(api, token, file, mode, false);
    }

    private void accepted(AeroclubApiSupport api, String token, String file, String mode, boolean confirm)
            throws Exception {
        JsonNode preview = api.json(api.preview(file, token, mode).andExpect(status().isOk()));
        api.importFile(file, token, preview.path("previewToken").asText(), mode, confirm).andExpect(status().isOk());
    }

    private ObjectNode link(String key, String clubId, String visibility) {
        ObjectNode record = airfieldRecord(key, "Linked " + key, 40.0, 10.0);
        if (visibility != null) {
            record.put("visibility", visibility);
        }
        record.set("aeroclub", aeroclub(clubId, "Linked " + key, 40.0, 10.0, null));
        return record;
    }

    private ObjectNode visibilityOnly(String key, String visibility, Airfield stored) {
        ObjectNode record = airfieldRecord(key, stored.getName(), stored.getLatitude(), stored.getLongitude());
        record.put("visibility", visibility);
        return record;
    }

    private ResultActions update(Airfield field, String token, String extra) throws Exception {
        return mockMvc.perform(put("/api/airfields/" + field.getId()).header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(body(extra)));
    }

    private String body(String extra) {
        return "{\"name\":\"Updated\",\"latitude\":40.0,\"longitude\":10.0," + extra + "}";
    }

    private boolean adminCanStillRead(String token, Airfield field) throws Exception {
        mockMvc.perform(get("/api/airfields/" + field.getId()).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        return true;
    }

    private Airfield plainField(String key, AirfieldVisibility visibility) {
        Airfield field = new Airfield("Plain " + key, 41.0, 11.0);
        field.setTransferKey(key);
        field.updatePrivacy(null, visibility);
        return airfields.saveAndFlush(field);
    }

    private Airfield linkedField(String key) {
        Airfield field = new Airfield("Linked " + key, 42.0, 12.0);
        field.setTransferKey(key);
        field.setAeroclub(new AeroclubSource(new AeroclubSource.Identifiers("L-" + key, null, null),
                new AeroclubSource.Links(null, null), new AeroclubSource.Baseline("Linked " + key, 42.0, 12.0, null)));
        return airfields.saveAndFlush(field);
    }

    private Airfield byKey(String key) {
        return airfields.findAll().stream().filter(field -> key.equals(field.getTransferKey())).findFirst()
                .orElseThrow();
    }
}
