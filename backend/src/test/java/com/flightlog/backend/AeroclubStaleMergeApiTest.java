package com.flightlog.backend;

import static com.flightlog.backend.AeroclubApiSupport.MAPPER;
import static com.flightlog.backend.AeroclubApiSupport.aeroclub;
import static com.flightlog.backend.AeroclubApiSupport.airfieldRecord;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The stale-state matrix for generated Merge files. Each selected-airfield change is applied once between
 * export and preview and once between preview and import. Every rejection must leave the complete public
 * export, including audit history, unchanged. A deterministic writer race covers a concurrent airfield edit.
 */
@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=stale-admin",
        "flightlog.bootstrap-admin.password=StaleAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:aeroclub-stale-merge;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class AeroclubStaleMergeApiTest {
    private static final String PASSWORD = "StaleAdmin2026!";
    private static final String PRECONDITION_CONFLICT =
            "Airfield state changed after the backup was exported; generate the merge file again";
    private static final String TOKEN_CONFLICT = "Preview token is invalid or expired";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AirfieldRepository airfields;
    @Autowired
    private PilotRepository pilots;
    @Autowired
    private AuditEntryRepository audits;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private EntityManager entityManager;

    /** The relevant selected-airfield changes the ticket names. */
    enum Change {
        VALUE, PRIVACY, SHARES, PROVENANCE, EXISTENCE, NEW_KEY_OCCUPIED, LINK_COLLISION
    }

    @ParameterizedTest
    @EnumSource(Change.class)
    void changeBetweenExportAndPreviewIsAConflictWithoutWrites(Change change) throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("stale-admin");
        Fixture fixture = fixture(api, token);
        apply(change, fixture, api, token);
        JsonNode before = api.exportJson(token);
        JsonNode body = api.json(api.preview(fixture.file(), token, "merge").andExpect(status().isConflict()));
        assertEquals(PRECONDITION_CONFLICT, body.path("message").asText(), change + " is a precondition conflict");
        assertEquals(before, api.exportJson(token), change + " preview wrote nothing, including audit history");
    }

    @ParameterizedTest
    @EnumSource(Change.class)
    void changeBetweenPreviewAndImportIsAConflictWithoutWrites(Change change) throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("stale-admin");
        Fixture fixture = fixture(api, token);
        JsonNode preview = api.json(api.preview(fixture.file(), token, "merge").andExpect(status().isOk()));
        apply(change, fixture, api, token);
        JsonNode before = api.exportJson(token);
        long mergeAuditsBefore = mergeAudits();
        JsonNode body = api.json(api.importFile(fixture.file(), token, preview.path("previewToken").asText(),
                "merge").andExpect(status().isConflict()));
        String message = body.path("message").asText();
        assertTrue(message.equals(PRECONDITION_CONFLICT) || message.equals(TOKEN_CONFLICT),
                change + " rejected for a stale-state reason: " + message);
        assertEquals(before, api.exportJson(token), change + " import wrote nothing, including audit history");
        assertEquals(mergeAuditsBefore, mergeAudits(), "no merge audit entry for a rejected import");
    }

    @Test
    void unchangedControlPreviewsAndImports() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("stale-admin");
        Fixture fixture = fixture(api, token);
        JsonNode preview = api.json(api.preview(fixture.file(), token, "merge").andExpect(status().isOk()));
        long mergeAuditsBefore = mergeAudits();
        api.importFile(fixture.file(), token, preview.path("previewToken").asText(), "merge")
                .andExpect(status().isOk());
        assertEquals(mergeAuditsBefore + 1, mergeAudits());
        assertEquals(fixture.clubSelected(), byKey(fixture.selectedKey()).getAeroclub().getClubId());
        assertNotNull(byKey(fixture.newKey()));
    }

    @Test
    void malformedPreconditionsAndProvenanceAreRejectedOnPreviewAndImportWithoutWrites() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("stale-admin");
        Fixture fixture = fixture(api, token);
        JsonNode valid = api.json(api.preview(fixture.file(), token, "merge").andExpect(status().isOk()));
        List<Consumer<ObjectNode>> mutations = List.of(
                root -> ((ObjectNode) root.get("airfieldMergePrecondition")).remove("sourceLinks"),
                root -> ((ObjectNode) root.get("airfieldMergePrecondition")).put("unknown", true),
                root -> ((ObjectNode) root.at("/airfieldMergePrecondition/airfields/0")).put("exists", false),
                root -> ((ObjectNode) root.at("/airfields/0/aeroclub")).put("clubId", " "),
                root -> ((ObjectNode) root.at("/airfields/0/aeroclub/baseline")).put("latitude", 123.0),
                root -> ((ObjectNode) root.at("/airfields/0/aeroclub")).put("homepage", "ftp://x.example/"));
        JsonNode before = api.exportJson(token);
        for (int index = 0; index < mutations.size(); index++) {
            ObjectNode copy = (ObjectNode) MAPPER.readTree(fixture.file());
            mutations.get(index).accept(copy);
            String file = MAPPER.writeValueAsString(copy);
            api.preview(file, token, "merge").andExpect(status().isBadRequest());
            api.importFile(file, token, valid.path("previewToken").asText(), "merge")
                    .andExpect(status().isBadRequest());
            assertEquals(before, api.exportJson(token), "malformed case " + index + " wrote nothing");
        }
    }

    @Test
    void concurrentAirfieldEditDuringImportIsAConflictWithoutWrites() throws Exception {
        AeroclubApiSupport api = new AeroclubApiSupport(mockMvc, PASSWORD);
        String token = api.login("stale-admin");
        Fixture fixture = fixture(api, token);
        JsonNode preview = api.json(api.preview(fixture.file(), token, "merge").andExpect(status().isOk()));
        long importAuditsBefore = mergeAudits();
        Long selectedId = byKey(fixture.selectedKey()).getId();
        CountDownLatch written = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<Integer> writerSession = new AtomicReference<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> writer = executor.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(transaction -> {
                        try {
                            writerSession.set(jdbcTemplate.queryForObject("select session_id()", Integer.class));
                            int result = mockMvc.perform(put("/api/airfields/" + selectedId)
                                    .header(HttpHeaders.AUTHORIZATION, AeroclubApiSupport.bearer(token))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"name\":\"Concurrent edit\",\"latitude\":40.5,\"longitude\":10.5}"))
                                    .andReturn().getResponse().getStatus();
                            entityManager.flush();
                            written.countDown();
                            if (!release.await(30, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("writer was not released");
                            }
                            return result;
                        } catch (Exception exception) {
                            throw new IllegalStateException(exception);
                        }
                    }));
            assertTrue(written.await(10, TimeUnit.SECONDS), "the public edit wrote inside its open transaction");
            Future<org.springframework.mock.web.MockHttpServletResponse> importing = executor.submit(
                    () -> api.importFile(fixture.file(), token, preview.path("previewToken").asText(), "merge")
                            .andReturn().getResponse());
            awaitBlockedOnAirfields(writerSession.get());
            release.countDown();
            assertEquals(200, writer.get(30, TimeUnit.SECONDS));
            var response = importing.get(30, TimeUnit.SECONDS);
            assertEquals(409, response.getStatus());
            String message = MAPPER.readTree(response.getContentAsString()).path("message").asText();
            assertEquals("Stored data changed during the import; preview the file again", message);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
        Airfield after = byKey(fixture.selectedKey());
        assertEquals("Concurrent edit", after.getName(), "the winning public edit is kept");
        assertNull(after.getAeroclub(), "the losing import wrote no provenance");
        assertEquals(importAuditsBefore, mergeAudits(), "the losing import wrote no audit");
        assertTrue(airfields.findAll().stream().noneMatch(field -> fixture.newKey().equals(field.getTransferKey())),
                "the losing import created no airfield");
    }

    // ------------------------------------------------------------------ fixtures

    private record Fixture(String file, String selectedKey, String newKey, String clubSelected, String clubNew,
            Pilot recipient, String otherKey) {
    }

    private Fixture fixture(AeroclubApiSupport api, String token) throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Pilot owner = pilots.saveAndFlush(new Pilot("Owner " + suffix, null, null));
        Pilot recipient = pilots.saveAndFlush(new Pilot("Recipient " + suffix, null, null));
        Airfield selected = new Airfield("Selected " + suffix, 40.0, 10.0);
        selected.setTransferKey("st-s-" + suffix);
        selected.updatePrivacy(owner, AirfieldVisibility.PRIVATE);
        airfields.saveAndFlush(selected);
        Airfield other = new Airfield("Other " + suffix, 41.0, 11.0);
        other.setTransferKey("st-o-" + suffix);
        airfields.saveAndFlush(other);
        String clubSelected = "0" + suffix + "s";
        String clubNew = "0" + suffix + "n";
        ObjectNode selectedRecord = airfieldRecord(selected.getTransferKey(), "Selected renamed", 40.0, 10.0);
        selectedRecord.put("visibility", "PUBLIC");
        selectedRecord.set("aeroclub", aeroclub(clubSelected, "Selected renamed", 40.0, 10.0, null));
        ObjectNode newRecord = airfieldRecord("st-n-" + suffix, "New " + suffix, 42.0, 12.0);
        newRecord.set("aeroclub", aeroclub(clubNew, "New " + suffix, 42.0, 12.0, null));
        newRecord.put("visibility", "PUBLIC");
        String file = AeroclubApiSupport.mergeFile(api.exportJson(token), List.of(selectedRecord, newRecord));
        return new Fixture(file, selected.getTransferKey(), "st-n-" + suffix, clubSelected, clubNew, recipient,
                other.getTransferKey());
    }

    private void apply(Change change, Fixture fixture, AeroclubApiSupport api, String token) throws Exception {
        Airfield selected = byKey(fixture.selectedKey());
        switch (change) {
            case VALUE -> mockMvc.perform(put("/api/airfields/" + selected.getId())
                    .header(HttpHeaders.AUTHORIZATION, AeroclubApiSupport.bearer(token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"Edited elsewhere\",\"latitude\":40.0,\"longitude\":10.0}"))
                    .andExpect(status().isOk());
            case PRIVACY -> {
                selected.updatePrivacy(null, AirfieldVisibility.PUBLIC);
                airfields.saveAndFlush(selected);
            }
            case SHARES -> {
                selected.addShare(fixture.recipient());
                airfields.saveAndFlush(selected);
            }
            case PROVENANCE -> {
                selected.setAeroclub(link("9" + fixture.clubSelected(), selected.getName()));
                airfields.saveAndFlush(selected);
            }
            case EXISTENCE -> airfields.delete(selected);
            case NEW_KEY_OCCUPIED -> {
                Airfield occupied = new Airfield("Occupied", 1.0, 1.0);
                occupied.setTransferKey(fixture.newKey());
                airfields.saveAndFlush(occupied);
            }
            case LINK_COLLISION -> {
                Airfield other = byKey(fixture.otherKey());
                other.setAeroclub(link(fixture.clubNew(), other.getName()));
                airfields.saveAndFlush(other);
            }
            default -> throw new AssertionError(change);
        }
        airfields.flush();
    }

    private AeroclubSource link(String clubId, String name) {
        return new AeroclubSource(new AeroclubSource.Identifiers(clubId, null, null),
                new AeroclubSource.Links(null, null), new AeroclubSource.Baseline(name, 1.0, 1.0, null));
    }

    private Airfield byKey(String key) {
        return airfields.findAll().stream().filter(field -> key.equals(field.getTransferKey())).findFirst()
                .orElseThrow();
    }

    private long mergeAudits() {
        return audits.findAll().stream().filter(entry -> "BACKUP_MERGE_APPLIED".equals(entry.getAction())).count();
    }

    private void awaitBlockedOnAirfields(int writerSession) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            Integer waiting = jdbcTemplate.queryForObject(
                    "select count(*) from information_schema.sessions where blocker_id = ? "
                            + "and lower(executing_statement) like '%airfields%'", Integer.class, writerSession);
            if (waiting != null && waiting >= 1) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("the import did not wait for the writer's airfield row lock");
    }
}
