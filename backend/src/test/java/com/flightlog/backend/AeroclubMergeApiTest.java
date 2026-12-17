package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Covers generated Aeroclub Merge files, the transient airfield Merge precondition, and provenance
 * persistence through the public backup, airfield, and OpenAPI contracts. All data is synthetic.
 */
@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=aeroclub-admin",
        "flightlog.bootstrap-admin.password=AeroclubAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:aeroclub-merge-api;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class AeroclubMergeApiTest {
    private static final ObjectMapper MAPPER = JsonMapper.builder().build();
    private static final String PASSWORD = "AeroclubAdmin2026!";
    private static final List<String> COLLECTIONS = List.of("users", "pilots", "models", "batteries", "airfields",
            "flights", "charges", "maintenanceEntries", "modelImages", "pilotImages", "comments", "auditEntries",
            "historicalTargets");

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
    void generatedFileCreatesLinksAndIsAnIdempotentNoOpOnRerun() throws Exception {
        String suffix = suffix();
        String token = login("aeroclub-admin");
        Airfield existing = airfields.saveAndFlush(newField("existing-" + suffix, "Local Field", 48.1, 14.2));
        ObjectNode link = airfieldRecord("existing-" + suffix, "Local Field", 48.1, 14.2);
        link.set("aeroclub", aeroclub("0042", "Local Field", 48.1, 14.2, null));
        ObjectNode create = airfieldRecord("created-" + suffix, "Created Field", 47.5, 13.5);
        create.set("aeroclub", aeroclub("0099", "Created Field", 47.5, 13.5, "https://club.example/a"));
        create.put("websiteUrl", "https://club.example/a");
        create.put("visibility", "PUBLIC");
        JsonNode exported = exportJson(token);
        String file = mergeFile(exported, List.of(link, create), Map.of());

        JsonNode preview = json(preview(file, token, "merge").andExpect(status().isOk()));
        assertEquals(1, preview.at("/collections/airfields/create").asInt());
        assertEquals(1, preview.at("/collections/airfields/update").asInt());
        long auditsBefore = audits.count();
        importFile(file, token, preview.path("previewToken").asText(), "merge").andExpect(status().isOk());
        assertEquals(auditsBefore + 1, audits.count(), "one merge audit entry for the changed import");

        Airfield linked = airfields.findById(existing.getId()).orElseThrow();
        assertEquals(existing.getId(), linked.getId(), "stable airfield identity");
        assertEquals("0042", linked.getAeroclub().getClubId(), "leading zeros are preserved");
        Airfield created = byKey("created-" + suffix);
        assertEquals("https://club.example/a", created.getWebsiteUrl());
        assertEquals("https://club.example/a", created.getAeroclub().getBaselineWebsiteUrl());

        JsonNode second = exportJson(token);
        String rerun = mergeFile(second, List.of(link, create), Map.of());
        JsonNode rerunPreview = json(preview(rerun, token, "merge").andExpect(status().isOk()));
        assertEquals(0, rerunPreview.at("/collections/airfields/create").asInt());
        assertEquals(0, rerunPreview.at("/collections/airfields/update").asInt());
        assertEquals(2, rerunPreview.at("/collections/airfields/noOp").asInt());
        long auditsAfter = audits.count();
        importFile(rerun, token, rerunPreview.path("previewToken").asText(), "merge").andExpect(status().isOk());
        assertEquals(auditsAfter, audits.count(), "an unchanged rerun writes no audit history");
        assertEquals(second.path("airfields"), exportJson(token).path("airfields"));
    }

    @Test
    void linkingAPrivateAirfieldMakesItPublicAndKeepsOwnerSharesAndLocalOnlyFields() throws Exception {
        String suffix = suffix();
        String token = login("aeroclub-admin");
        Pilot owner = pilots.saveAndFlush(new Pilot("Owner " + suffix, null, null));
        Pilot recipient = pilots.saveAndFlush(new Pilot("Recipient " + suffix, null, null));
        Airfield field = newField("private-" + suffix, "Private Field", 46.0, 12.0);
        field.updatePrivacy(owner, com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE);
        field.addShare(recipient);
        airfields.saveAndFlush(field);
        ObjectNode record = airfieldRecord("private-" + suffix, "Private Field", 46.0, 12.0);
        record.set("aeroclub", aeroclub("7", "Source Name", 46.5, 12.5, null));
        record.put("name", "Source Name");
        record.put("latitude", 46.5);
        record.put("longitude", 12.5);
        record.remove(List.of("ownerPilotKey", "sharedPilotKeys", "madbId", "types"));
        record.put("visibility", "PUBLIC");
        String file = mergeFile(exportJson(token), List.of(record), Map.of());
        JsonNode preview = json(preview(file, token, "merge").andExpect(status().isOk()));
        importFile(file, token, preview.path("previewToken").asText(), "merge").andExpect(status().isOk());

        Airfield after = byKey("private-" + suffix);
        assertEquals("Source Name", after.getName());
        assertEquals("PUBLIC", after.getVisibility().name());
        assertEquals(owner.getId(), after.getOwnerPilot().getId());
        assertEquals(1, after.getSharedPilots().size());
        assertEquals(field.getId(), after.getId());
        assertEquals("7", after.getAeroclub().getClubId());
    }

    @Test
    void generatedPreconditionFilesAreRejectedForReplaceAndOrdinaryBackupsStillWork() throws Exception {
        String suffix = suffix();
        String token = login("aeroclub-admin");
        ObjectNode record = airfieldRecord("created-" + suffix, "Created", 47.0, 13.0);
        record.set("aeroclub", aeroclub("5", "Created", 47.0, 13.0, null));
        record.put("visibility", "PUBLIC");
        String file = mergeFile(exportJson(token), List.of(record), Map.of());
        preview(file, token, "replace").andExpect(status().isBadRequest());
        importFile(file, token, "unused", "replace").andExpect(status().isBadRequest());
        ObjectNode complete = (ObjectNode) exportJson(token);
        assertFalse(complete.has("airfieldMergePrecondition"), "exports never carry the transient precondition");
        String ordinary = MAPPER.writeValueAsString(complete);
        JsonNode mergePreview = json(preview(ordinary, token, "merge").andExpect(status().isOk()));
        assertFalse(mergePreview.has("airfieldMergePrecondition"));
        JsonNode replacePreview = json(preview(ordinary, token, "replace").andExpect(status().isOk()));
        assertTrue(replacePreview.has("previewToken"));
    }

    @Test
    void stalePreconditionsReturnConflictWithoutWritesBeforePreviewAndImport() throws Exception {
        String suffix = suffix();
        String token = login("aeroclub-admin");
        Airfield first = airfields.saveAndFlush(newField("stale-a-" + suffix, "Stale A", 45.0, 11.0));
        Airfield second = airfields.saveAndFlush(newField("stale-b-" + suffix, "Stale B", 45.5, 11.5));
        ObjectNode a = airfieldRecord("stale-a-" + suffix, "Stale A", 45.0, 11.0);
        a.put("visibility", "PUBLIC");
        a.set("aeroclub", aeroclub("11", "Stale A", 45.0, 11.0, null));
        ObjectNode b = airfieldRecord("stale-b-" + suffix, "Stale B", 45.5, 11.5);
        b.put("visibility", "PUBLIC");
        b.set("aeroclub", aeroclub("12", "Stale B", 45.5, 11.5, null));
        ObjectNode created = airfieldRecord("stale-new-" + suffix, "Stale New", 44.0, 10.0);
        created.put("visibility", "PUBLIC");
        created.set("aeroclub", aeroclub("13", "Stale New", 44.0, 10.0, null));
        JsonNode exported = exportJson(token);
        String file = mergeFile(exported, List.of(a, b, created), Map.of());

        preview(file, token, "merge").andExpect(status().isOk());
        // 1. A public API edit of selected values after export.
        mockMvc.perform(put("/api/airfields/" + first.getId()).header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Stale A edited\",\"latitude\":45.0,\"longitude\":11.0}"))
                .andExpect(status().isOk());
        long auditsBefore = audits.count();
        preview(file, token, "merge").andExpect(status().isConflict());
        assertEquals(auditsBefore, audits.count());
        assertEquals("Stale A edited", airfields.findById(first.getId()).orElseThrow().getName());
        assertNull(airfields.findById(first.getId()).orElseThrow().getAeroclub());

        // 2. Existence: a selected new key appears after export.
        String fresh = mergeFile(exportJson(token), List.of(created), Map.of());
        airfields.saveAndFlush(newField("stale-new-" + suffix, "Occupied", 1.0, 1.0));
        preview(fresh, token, "merge").andExpect(status().isConflict());

        // 3. Source-link collision: another airfield now holds the selected club identifier.
        String collision = mergeFile(exportJson(token), List.of(b), Map.of());
        Airfield holder = byKey("stale-a-" + suffix);
        holder.setAeroclub(new com.flightlog.backend.airfield.AeroclubSource(
                new com.flightlog.backend.airfield.AeroclubSource.Identifiers("12", null, null),
                new com.flightlog.backend.airfield.AeroclubSource.Links(null, null),
                new com.flightlog.backend.airfield.AeroclubSource.Baseline("Stale A", 45.0, 11.0, null)));
        airfields.saveAndFlush(holder);
        preview(collision, token, "merge").andExpect(status().isConflict());
        Airfield reloaded = byKey("stale-a-" + suffix);
        reloaded.setAeroclub(null);
        airfields.saveAndFlush(reloaded);

        // 4. Change after preview and before import: privacy and shares via the stored record.
        String control = mergeFile(exportJson(token), List.of(b), Map.of());
        JsonNode controlPreview = json(preview(control, token, "merge").andExpect(status().isOk()));
        Airfield changed = byKey("stale-b-" + suffix);
        changed.updatePrivacy(null, com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE);
        airfields.saveAndFlush(changed);
        long beforeImport = audits.count();
        importFile(control, token, controlPreview.path("previewToken").asText(), "merge")
                .andExpect(status().isConflict());
        assertEquals(beforeImport, audits.count(), "a rejected import writes no audit history");
        assertNull(byKey("stale-b-" + suffix).getAeroclub(), "a rejected import writes nothing");
        assertEquals(second.getId(), byKey("stale-b-" + suffix).getId());

        // 5. Unchanged control still succeeds.
        String ok = mergeFile(exportJson(token), List.of(b), Map.of());
        JsonNode okPreview = json(preview(ok, token, "merge").andExpect(status().isOk()));
        importFile(ok, token, okPreview.path("previewToken").asText(), "merge").andExpect(status().isOk());
        assertEquals("12", byKey("stale-b-" + suffix).getAeroclub().getClubId());
    }

    @Test
    void malformedPreconditionsAndProvenanceAreRejectedAtomically() throws Exception {
        String suffix = suffix();
        String token = login("aeroclub-admin");
        ObjectNode record = airfieldRecord("bad-" + suffix, "Bad", 40.0, 10.0);
        record.set("aeroclub", aeroclub("21", "Bad", 40.0, 10.0, null));
        JsonNode exported = exportJson(token);
        ObjectNode base = (ObjectNode) MAPPER.readTree(mergeFile(exported, List.of(record), Map.of()));
        List<java.util.function.Consumer<ObjectNode>> mutations = List.of(
                root -> root.set("airfieldMergePrecondition", MAPPER.nullNode()),
                root -> root.put("airfieldMergePrecondition", "text"),
                root -> ((ObjectNode) root.get("airfieldMergePrecondition")).remove("sourceLinks"),
                root -> ((ObjectNode) root.get("airfieldMergePrecondition")).putArray("airfields"),
                root -> ((ObjectNode) root.get("airfieldMergePrecondition")).putArray("sourceLinks"),
                root -> ((ObjectNode) root.at("/airfieldMergePrecondition/airfields/0")).put("exists", true),
                root -> ((ObjectNode) root.at("/airfieldMergePrecondition/airfields/0")).put("key", "other"),
                root -> ((ObjectNode) root.at("/airfieldMergePrecondition")).put("unknown", true),
                root -> ((ObjectNode) root.at("/airfields/0/aeroclub")).put("clubId", " "),
                root -> ((ObjectNode) root.at("/airfields/0/aeroclub")).put("homepage", "ftp://x.example/"),
                root -> ((ObjectNode) root.at("/airfields/0/aeroclub/baseline")).put("latitude", 123.0),
                root -> ((ObjectNode) root.at("/airfields/0/aeroclub/baseline"))
                        .put("websiteUrl", "https://other.example/"),
                root -> ((ObjectNode) root.at("/airfields/0/aeroclub")).put("extra", "value"));
        long airfieldsBefore = airfields.count();
        for (int index = 0; index < mutations.size(); index++) {
            ObjectNode copy = base.deepCopy();
            mutations.get(index).accept(copy);
            preview(MAPPER.writeValueAsString(copy), token, "merge").andExpect(status().isBadRequest());
            assertEquals(airfieldsBefore, airfields.count(), "mutation " + index + " wrote nothing");
        }
        // Two airfields holding one source identifier are conflicting provenance.
        ObjectNode other = airfieldRecord("bad-two-" + suffix, "Bad Two", 41.0, 10.0);
        other.set("aeroclub", aeroclub("21", "Bad Two", 41.0, 10.0, null));
        preview(mergeFile(exported, List.of(record, other), Map.of()), token, "merge")
                .andExpect(status().isBadRequest());
    }

    @Test
    void ipLiteralSourceLinksAreRejectedOnMergeAndReplaceWhileDomainsAndLocalIpWebsitesStayValid()
            throws Exception {
        String suffix = suffix();
        String token = login("aeroclub-admin");
        Airfield linked = newField("ip-linked-" + suffix, "Ip Linked", 37.0, 7.0);
        linked.setAeroclub(new com.flightlog.backend.airfield.AeroclubSource(
                new com.flightlog.backend.airfield.AeroclubSource.Identifiers("0071", null, null),
                new com.flightlog.backend.airfield.AeroclubSource.Links("https://a.example/", null),
                new com.flightlog.backend.airfield.AeroclubSource.Baseline("Ip Linked", 37.0, 7.0, null)));
        airfields.saveAndFlush(linked);
        ObjectNode snapshot = (ObjectNode) exportJson(token);
        String key = "ip-linked-" + suffix;
        List<String> badLinks = List.of("http://127.0.0.1/", "http://10.1.2.3:8080/x", "http://[::1]/",
                "https://[2001:db8::1]:8443/a", "https://[fe80::1%en0]/", "http://123/", "http://1.2.3.4./");
        long airfieldsBefore = airfields.count();
        long auditsBefore = audits.count();
        for (String bad : badLinks) {
            for (String field : List.of("odaLink", "homepage")) {
                ObjectNode copy = snapshot.deepCopy();
                ((ObjectNode) airfieldIn(copy, key).get("aeroclub")).put(field, bad);
                String json = MAPPER.writeValueAsString(copy);
                preview(json, token, "merge").andExpect(status().isBadRequest());
                preview(json, token, "replace").andExpect(status().isBadRequest());
            }
            ObjectNode baseline = snapshot.deepCopy();
            ObjectNode record = (ObjectNode) airfieldIn(baseline, key).get("aeroclub");
            record.put("homepage", bad);
            ((ObjectNode) record.get("baseline")).put("websiteUrl", bad);
            preview(MAPPER.writeValueAsString(baseline), token, "merge").andExpect(status().isBadRequest());
            preview(MAPPER.writeValueAsString(baseline), token, "replace").andExpect(status().isBadRequest());
        }
        assertEquals(airfieldsBefore, airfields.count());
        assertEquals(auditsBefore, audits.count());
        assertEquals("https://a.example/", byKey(key).getAeroclub().getOdaLink());

        // Controls: valid domain source links and an ordinary domain-based local website still work.
        ObjectNode valid = snapshot.deepCopy();
        ObjectNode validRecord = (ObjectNode) airfieldIn(valid, key).get("aeroclub");
        validRecord.put("homepage", "https://club.example.org:8443/x");
        ((ObjectNode) validRecord.get("baseline")).put("websiteUrl", "https://club.example.org:8443/x");
        ((ObjectNode) airfieldIn(valid, key)).put("websiteUrl", "https://club.example.org:8443/x");
        ObjectNode local = airfieldRecord("ip-local-" + suffix, "Ip Local", 36.0, 6.0);
        local.put("websiteUrl", "https://local.example:8080/field");
        ((ArrayNode) valid.get("airfields")).add(local);
        String validJson = MAPPER.writeValueAsString(valid);
        JsonNode merge = json(preview(validJson, token, "merge").andExpect(status().isOk()));
        importFile(validJson, token, merge.path("previewToken").asText(), "merge").andExpect(status().isOk());
        assertEquals("https://local.example:8080/field", byKey("ip-local-" + suffix).getWebsiteUrl());
        assertNull(byKey("ip-local-" + suffix).getAeroclub());
        assertEquals("https://club.example.org:8443/x", byKey(key).getAeroclub().getHomepage());
        String freshToken = login("aeroclub-admin");
        String replaceJson = MAPPER.writeValueAsString(exportJson(freshToken));
        JsonNode replace = json(preview(replaceJson, freshToken, "replace").andExpect(status().isOk()));
        importFile(replaceJson, freshToken, replace.path("previewToken").asText(), "replace", true)
                .andExpect(status().isOk());
        assertEquals("https://local.example:8080/field", byKey("ip-local-" + suffix).getWebsiteUrl());
    }

    @Test
    void provenanceSurvivesBackupMergeAndReplaceAndLegacyRecordsStayUnlinked() throws Exception {
        String suffix = suffix();
        String token = login("aeroclub-admin");
        Airfield linked = newField("backup-" + suffix, "Backup Field", 39.0, 9.0);
        linked.setAeroclub(new com.flightlog.backend.airfield.AeroclubSource(
                new com.flightlog.backend.airfield.AeroclubSource.Identifiers("0007", "V-1", "ZVR-1"),
                new com.flightlog.backend.airfield.AeroclubSource.Links("https://a.example/", "https://b.example/"),
                new com.flightlog.backend.airfield.AeroclubSource.Baseline(
                        "Backup Field", 39.0, 9.0, "https://b.example/")));
        airfields.saveAndFlush(linked);
        airfields.saveAndFlush(newField("plain-" + suffix, "Plain Field", 38.0, 8.0));
        ObjectNode snapshot = (ObjectNode) exportJson(token);
        JsonNode record = airfieldIn(snapshot, "backup-" + suffix);
        assertEquals("0007", record.at("/aeroclub/clubId").asText());
        assertEquals("ZVR-1", record.at("/aeroclub/zvr").asText());
        assertEquals("https://b.example/", record.at("/aeroclub/baseline/websiteUrl").asText());
        assertTrue(airfieldIn(snapshot, "plain-" + suffix).path("aeroclub").isNull());

        // Legacy snapshot: omitted aeroclub preserves it on Merge.
        ObjectNode legacy = snapshot.deepCopy();
        ((ObjectNode) airfieldIn(legacy, "backup-" + suffix)).remove("aeroclub");
        ((ObjectNode) airfieldIn(legacy, "plain-" + suffix)).remove("aeroclub");
        ((ObjectNode) airfieldIn(legacy, "backup-" + suffix)).put("name", "Backup Field renamed");
        String legacyJson = MAPPER.writeValueAsString(legacy);
        JsonNode merge = json(preview(legacyJson, token, "merge").andExpect(status().isOk()));
        importFile(legacyJson, token, merge.path("previewToken").asText(), "merge").andExpect(status().isOk());
        assertEquals("0007", byKey("backup-" + suffix).getAeroclub().getClubId());
        assertNull(byKey("plain-" + suffix).getAeroclub());

        // Explicit null unlinks; invalid provenance changes nothing.
        ObjectNode unlink = exportJson(token).deepCopy();
        ((ObjectNode) airfieldIn(unlink, "backup-" + suffix)).putNull("aeroclub");
        String unlinkJson = MAPPER.writeValueAsString(unlink);
        JsonNode unlinkPreview = json(preview(unlinkJson, token, "merge").andExpect(status().isOk()));
        importFile(unlinkJson, token, unlinkPreview.path("previewToken").asText(), "merge")
                .andExpect(status().isOk());
        assertNull(byKey("backup-" + suffix).getAeroclub());

        // Replace: the full snapshot restores provenance; omitted provenance starts unlinked.
        String full = MAPPER.writeValueAsString(snapshot);
        JsonNode replace = json(preview(full, token, "replace").andExpect(status().isOk()));
        importFile(full, token, replace.path("previewToken").asText(), "replace", true)
                .andExpect(status().isOk());
        String freshToken = login("aeroclub-admin");
        JsonNode restored = exportJson(freshToken);
        assertEquals(record, airfieldIn(restored, "backup-" + suffix));
        String legacyReplace = MAPPER.writeValueAsString(legacy);
        JsonNode legacyPreview = json(preview(legacyReplace, freshToken, "replace").andExpect(status().isOk()));
        importFile(legacyReplace, freshToken, legacyPreview.path("previewToken").asText(), "replace", true)
                .andExpect(status().isOk());
        assertNull(byKey("backup-" + suffix).getAeroclub(), "omitted provenance starts unlinked on Replace");
    }

    @Test
    void authorizedReadersSeeProvenanceAndHiddenRecordsStayHidden() throws Exception {
        String suffix = suffix();
        String adminToken = login("aeroclub-admin");
        Pilot owner = pilots.saveAndFlush(new Pilot("Reader " + suffix, null, null));
        Airfield publicField = newField("public-" + suffix, "Public Field", 37.0, 7.0);
        publicField.setAeroclub(new com.flightlog.backend.airfield.AeroclubSource(
                new com.flightlog.backend.airfield.AeroclubSource.Identifiers("0012", null, "Z"),
                new com.flightlog.backend.airfield.AeroclubSource.Links(null, "https://c.example/"),
                new com.flightlog.backend.airfield.AeroclubSource.Baseline(
                        "Public Field", 37.0, 7.0, "https://c.example/")));
        airfields.saveAndFlush(publicField);
        Airfield hidden = newField("hidden-" + suffix, "Hidden Field", 36.0, 6.0);
        hidden.updatePrivacy(owner, com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE);
        airfields.saveAndFlush(hidden);
        users.saveAndFlush(new UserAccount("viewer-" + suffix, passwordEncoder.encode(PASSWORD), UserRole.VIEWER));
        String viewerToken = login("viewer-" + suffix);

        JsonNode detail = json(mockMvc.perform(get("/api/airfields/" + publicField.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(viewerToken))).andExpect(status().isOk()));
        assertEquals("0012", detail.at("/aeroclub/clubId").asText());
        assertEquals("https://c.example/", detail.at("/aeroclub/baseline/websiteUrl").asText());
        assertTrue(detail.at("/aeroclub/vereinsnummer").isNull());
        mockMvc.perform(get("/api/airfields/" + hidden.getId()).header(HttpHeaders.AUTHORIZATION, bearer(viewerToken)))
                .andExpect(status().isNotFound());
        JsonNode list = json(mockMvc.perform(get("/api/airfields?size=100")
                .header(HttpHeaders.AUTHORIZATION, bearer(viewerToken))).andExpect(status().isOk()));
        for (JsonNode item : list.path("content")) {
            assertTrue(!item.path("id").asText().equals(hidden.getId().toString()), "hidden record is not listed");
            assertTrue(item.has("aeroclub"), "aeroclub property is always present");
        }
        JsonNode adminDetail = json(mockMvc.perform(get("/api/airfields/" + hidden.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))).andExpect(status().isOk()));
        assertTrue(adminDetail.at("/aeroclub").isNull(), "an unlinked private airfield has no provenance");
        // Ordinary updates never alter provenance.
        mockMvc.perform(put("/api/airfields/" + publicField.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Public Field 2\",\"latitude\":37.0,\"longitude\":7.0}"))
                .andExpect(status().isOk());
        assertEquals("0012", byKey("public-" + suffix).getAeroclub().getClubId());
    }

    @Test
    void openApiDocumentsProvenanceAndPreconditionShapes() throws Exception {
        JsonNode openApi = MAPPER.readTree(mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode schemas = openApi.at("/components/schemas");
        assertEquals(List.of("clubId", "homepage", "odaLink", "vereinsnummer", "zvr", "baseline").stream().sorted()
                .toList(), sorted(schemas.at("/AeroclubSourceResponse/properties")));
        assertEquals(List.of("clubId", "homepage", "odaLink", "vereinsnummer", "zvr", "baseline").stream().sorted()
                .toList(), sorted(schemas.at("/AeroclubRecord/properties")));
        assertEquals(sorted(schemas.at("/AeroclubRecord/properties")), sorted(schemas.at("/AeroclubRecord/required")));
        assertEquals(List.of("latitude", "longitude", "name", "websiteUrl"),
                sorted(schemas.at("/AeroclubBaseline/properties")));
        for (String baseline : List.of("AeroclubBaseline", "AeroclubBaselineResponse")) {
            JsonNode properties = schemas.at("/" + baseline + "/properties");
            assertEquals(120, properties.at("/name/maxLength").asInt(), baseline);
            assertEquals(1, properties.at("/name/minLength").asInt(), baseline);
            assertTrue(properties.at("/name/pattern").isTextual(), baseline + " name must not be blank");
            assertEquals(-90, properties.at("/latitude/minimum").asInt(), baseline);
            assertEquals(90, properties.at("/latitude/maximum").asInt(), baseline);
            assertEquals(-180, properties.at("/longitude/minimum").asInt(), baseline);
            assertEquals(180, properties.at("/longitude/maximum").asInt(), baseline);
            assertEquals(List.of("latitude", "longitude", "name", "websiteUrl"),
                    sorted(schemas.at("/" + baseline + "/required")), baseline);
        }
        assertTrue(schemas.path("Baseline").isMissingNode(), "the response baseline has a specific schema name");
        assertEquals(1, schemas.at("/SourceLinkExpectation/properties/clubId/minLength").asInt());
        assertEquals(64, schemas.at("/SourceLinkExpectation/properties/clubId/maxLength").asInt());
        assertEquals(1, schemas.at("/AirfieldExpectation/properties/key/minLength").asInt());
        assertEquals(List.of("airfields", "sourceLinks"), sorted(schemas.at("/AirfieldMergePrecondition/properties")));
        assertEquals(List.of("exists", "key", "state"), sorted(schemas.at("/AirfieldExpectation/properties")));
        assertEquals(List.of("airfieldKey", "clubId"), sorted(schemas.at("/SourceLinkExpectation/properties")));
        JsonNode backup = schemas.at("/BackupDocument");
        assertTrue(backup.at("/properties/airfieldMergePrecondition").isObject()
                || backup.at("/properties").has("airfieldMergePrecondition"));
        assertFalse(listOf(backup.path("required")).contains("airfieldMergePrecondition"),
                "the precondition is optional in the backup contract");
        assertTrue(listOf(schemas.at("/AirfieldRecord/required")).contains("aeroclub"));
        String visibilityRule = schemas.at("/AirfieldRecord/properties/visibility/description").asText();
        assertTrue(visibilityRule.contains("linked to an Aeroclub source must end up PUBLIC")
                && visibilityRule.contains("omitted visibility keeps the stored value on Merge")
                && visibilityRule.contains("PUBLIC on Replace") && visibilityRule.contains("400")
                && visibilityRule.contains("nothing is written"), "the linked-public backup rule is documented");
        assertTrue(schemas.at("/AirfieldRecord/properties/aeroclub/description").asText().contains("must be PUBLIC"));
        assertTrue(listOf(schemas.at("/AirfieldResponse/required")).contains("aeroclub"));
        assertFalse(schemas.at("/AirfieldRequest/properties").has("aeroclub"), "provenance is read-only in the API");
    }

    private List<String> sorted(JsonNode node) {
        List<String> values = new java.util.ArrayList<>();
        if (node.isObject()) {
            node.fieldNames().forEachRemaining(values::add);
        } else {
            node.forEach(item -> values.add(item.asText()));
        }
        java.util.Collections.sort(values);
        return values;
    }

    private List<String> listOf(JsonNode node) {
        List<String> values = new java.util.ArrayList<>();
        node.forEach(item -> values.add(item.asText()));
        return values;
    }

    private String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private Airfield newField(String key, String name, double latitude, double longitude) {
        Airfield airfield = new Airfield(name, latitude, longitude);
        airfield.setTransferKey(key);
        return airfield;
    }

    private Airfield byKey(String key) {
        return airfields.findAll().stream().filter(field -> key.equals(field.getTransferKey())).findFirst()
                .orElseThrow();
    }

    private ObjectNode airfieldRecord(String key, String name, double latitude, double longitude) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("key", key);
        node.put("name", name);
        node.put("latitude", latitude);
        node.put("longitude", longitude);
        return node;
    }

    private ObjectNode aeroclub(String clubId, String name, double latitude, double longitude, String website) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("clubId", clubId);
        node.putNull("vereinsnummer");
        node.putNull("zvr");
        node.putNull("odaLink");
        if (website == null) {
            node.putNull("homepage");
        } else {
            node.put("homepage", website);
        }
        ObjectNode baseline = node.putObject("baseline");
        baseline.put("name", name);
        baseline.put("latitude", latitude);
        baseline.put("longitude", longitude);
        if (website == null) {
            baseline.putNull("websiteUrl");
        } else {
            baseline.put("websiteUrl", website);
        }
        return node;
    }

    private JsonNode airfieldIn(JsonNode document, String key) {
        for (JsonNode field : document.path("airfields")) {
            if (key.equals(field.path("key").asText())) {
                return field;
            }
        }
        throw new AssertionError("missing airfield " + key);
    }

    private String mergeFile(JsonNode exported, List<ObjectNode> records, Map<String, String> unused)
            throws Exception {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("formatVersion", 1);
        for (String collection : COLLECTIONS) {
            root.putArray(collection);
        }
        ArrayNode selected = root.putArray("airfields");
        ObjectNode precondition = root.putObject("airfieldMergePrecondition");
        ArrayNode expectations = precondition.putArray("airfields");
        ArrayNode links = precondition.putArray("sourceLinks");
        for (ObjectNode record : records) {
            selected.add(record);
            ObjectNode expectation = expectations.addObject();
            expectation.put("key", record.path("key").asText());
            JsonNode current = findOrNull(exported, record.path("key").asText());
            expectation.put("exists", current != null);
            if (current == null) {
                expectation.putNull("state");
            } else {
                expectation.set("state", current);
            }
            if (record.path("aeroclub").isObject()) {
                ObjectNode link = links.addObject();
                String clubId = record.at("/aeroclub/clubId").asText();
                link.put("clubId", clubId);
                String holder = null;
                for (JsonNode candidate : exported.path("airfields")) {
                    if (clubId.equals(candidate.at("/aeroclub/clubId").asText())) {
                        holder = candidate.path("key").asText();
                    }
                }
                if (holder == null) {
                    link.putNull("airfieldKey");
                } else {
                    link.put("airfieldKey", holder);
                }
            }
        }
        return MAPPER.writeValueAsString(root);
    }

    private JsonNode findOrNull(JsonNode exported, String key) {
        for (JsonNode candidate : exported.path("airfields")) {
            if (key.equals(candidate.path("key").asText())) {
                return candidate;
            }
        }
        return null;
    }

    private JsonNode exportJson(String token) throws Exception {
        return MAPPER.readTree(mockMvc.perform(get("/api/data-transfers/backup")
                .header(HttpHeaders.AUTHORIZATION, bearer(token)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode json(ResultActions actions) throws Exception {
        return MAPPER.readTree(actions.andReturn().getResponse().getContentAsString());
    }

    private ResultActions preview(String content, String token, String mode) throws Exception {
        return mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(content))
                .param("mode", mode).header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private ResultActions importFile(String content, String token, String previewToken, String mode)
            throws Exception {
        return importFile(content, token, previewToken, mode, false);
    }

    private ResultActions importFile(String content, String token, String previewToken, String mode,
            boolean confirm) throws Exception {
        return mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(content))
                .param("mode", mode).param("previewToken", previewToken)
                .param("confirmReplace", Boolean.toString(confirm))
                .header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private MockMultipartFile file(String content) {
        return new MockMultipartFile("file", "airfields.json", MediaType.APPLICATION_JSON_VALUE,
                content.getBytes(StandardCharsets.UTF_8));
    }

    private String login(String username) throws Exception {
        String request = MAPPER.writeValueAsString(Map.of("username", username, "password", PASSWORD));
        return MAPPER.readTree(mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(request)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("token").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
