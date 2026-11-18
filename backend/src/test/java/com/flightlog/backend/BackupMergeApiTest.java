package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.audit.AuditEntry;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.battery.ChargeRepository;
import com.flightlog.backend.comment.Comment;
import com.flightlog.backend.comment.CommentRepository;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.flight.BatteryConnectionMode;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.maintenance.MaintenanceRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.model.ModelImage;
import com.flightlog.backend.model.ModelImageRepository;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=snapshot-admin",
        "flightlog.bootstrap-admin.password=SnapshotAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:backup-merge-api;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class BackupMergeApiTest {
    private static final ObjectMapper MAPPER = JsonMapper.builder().addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build();
    private static final String PASSWORD = "SnapshotAdmin2026!";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserAccountRepository users;
    @Autowired
    private AuditEntryRepository audits;
    @Autowired
    private PilotRepository pilots;
    @Autowired
    private AircraftModelRepository models;
    @Autowired
    private BatteryRepository batteries;
    @Autowired
    private AirfieldRepository airfields;
    @Autowired
    private FlightRepository flights;
    @Autowired
    private ChargeRepository charges;
    @Autowired
    private MaintenanceRepository maintenance;
    @Autowired
    private ModelImageRepository images;
    @Autowired
    private CommentRepository comments;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        UserAccount admin = users.findByUsername("snapshot-admin").orElseThrow();
        admin.setTransferKey("snapshot-admin-key");
        admin.updateLegacyIdentity("snapshot-admin", passwordEncoder.encode(PASSWORD), UserRole.ADMIN);
        users.saveAndFlush(admin);
    }

    @Test
    void completeVersionOneSnapshotCanBePreviewedMergedAndRepeated() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String snapshot = mockMvc.perform(get("/api/data-transfers/backup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode source = MAPPER.readTree(snapshot);
        assertEquals(1, source.path("formatVersion").intValue());
        assertTrue(source.path("users").isArray());
        long auditCount = audits.count();

        JsonNode preview = MAPPER.readTree(preview(snapshot, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(0, preview.path("collections").path("users").path("create").intValue());
        assertTrue(preview.path("collections").path("users").path("noOp").intValue() > 0);
        JsonNode imported = MAPPER.readTree(importFile(snapshot, token, preview.path("previewToken").asText())
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertFalse(imported.path("currentUserMustReauthenticate").booleanValue());
        assertEquals(auditCount, audits.count());

        JsonNode secondPreview = MAPPER.readTree(preview(snapshot, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode secondImport = MAPPER.readTree(importFile(snapshot, token,
                secondPreview.path("previewToken").asText()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(0, secondImport.path("collections").path("users").path("create").intValue());
        assertEquals(auditCount, audits.count());
    }

    @Test
    void versionedInputNeverFallsBackForUnsupportedVersionsOrCorruptHashes() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        List<String> invalid = new ArrayList<>();
        invalid.add(emptySnapshot(2));
        invalid.add(emptySnapshot(1).replace("\"users\":[]",
                "\"users\":[{\"key\":\"bad-hash\",\"username\":\"bad-hash\",\"passwordHash\":\"invalid\","
                        + "\"role\":\"PILOT\"}]"));
        invalid.add(emptySnapshot(1).replace("\"historicalTargets\":[]", "\"historicalTargets\":[] , \"extra\":[]"));
        for (String content : invalid) {
            MvcResult result = preview(content, token).andExpect(status().isBadRequest()).andReturn();
            JsonNode error = MAPPER.readTree(result.getResponse().getContentAsString());
            assertEquals(400, error.path("status").intValue());
        }
    }

    @Test
    void completeSnapshotRestoresFieldsHistoryAndRemovedTargetsWithoutUsingRecycledIds() throws Exception {
            String adminToken = login("snapshot-admin", PASSWORD);
            UserAccount sourceUser = new UserAccount("snapshot-restored-pilot",
                    passwordEncoder.encode("RestoredPilot2026!"), UserRole.PILOT);
            sourceUser.setTransferKey("snapshot-restored-user-key");
            users.saveAndFlush(sourceUser);

            Pilot pilot = new Pilot("Snapshot Pilot", null, null);
            pilot.setTransferKey("snapshot-pilot-key");
            pilots.saveAndFlush(pilot);
            AircraftModel model = new AircraftModel(pilot, "Snapshot Model", LocalDate.of(2022, 1, 2),
                    ModelStatus.READY, ModelType.PLANE);
            model.setTransferKey("snapshot-model-key");
            models.saveAndFlush(model);
            Battery battery = new Battery(pilot, "Snapshot Battery", 2, new BigDecimal("2200"),
                    new BigDecimal("50"));
            battery.setTransferKey("snapshot-battery-key");
            battery.initializeDevelopmentState(17, BatteryStatus.RETIRED);
            battery.setPurchaseDate(LocalDate.of(2020, 3, 4));
            battery.setWeightGrams(new BigDecimal("145.25"));
            batteries.saveAndFlush(battery);
            Airfield field = new Airfield("Snapshot Field", 42.25, -73.5);
            field.setTransferKey("snapshot-airfield-key");
            airfields.saveAndFlush(field);
            Flight flight = new Flight(pilot, field, model, Set.of(battery));
            flight.setTransferKey("snapshot-flight-key");
            flight.setFlightDetails(Instant.parse("2024-06-07T08:09:10Z"), 240, "snapshot flight",
                    BatteryConnectionMode.SERIES);
            flights.saveAndFlush(flight);
            Charge charge = new Charge(battery.getId(), Instant.parse("2024-06-07T08:10:00Z"),
                    new BigDecimal("750"), List.of(new BigDecimal("3.710"), new BigDecimal("3.720")),
                    List.of(new BigDecimal("0.001000001"), new BigDecimal("0.002000002")));
            charge.setTransferKey("snapshot-charge-key");
            charges.saveAndFlush(charge);
            MaintenanceEntry entry = new MaintenanceEntry(model, LocalDate.of(2024, 5, 6), true);
            entry.setTransferKey("snapshot-maintenance-key");
            maintenance.saveAndFlush(entry);
            byte[] imageBytes = java.util.Base64.getDecoder().decode(
                    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/fXcAAAAASUVORK5CYII=");
            ModelImage image = new ModelImage(model, imageBytes);
            image.setTransferKey("snapshot-image-key");
            images.saveAndFlush(image);
            Comment comment = new Comment(EntityType.MODEL, model.getId(), "former-author", "retired target comment",
                    Instant.parse("2024-06-08T09:10:11Z"));
            comment.setTransferKey("snapshot-comment-key");
            comment.restoreBackupFields(new Comment.BackupValues(EntityType.MODEL, model.getId(), "removed-model-key",
                    "former-author", "retired target comment", Instant.parse("2024-06-08T09:10:11Z")));
            comments.saveAndFlush(comment);
            AuditEntry audit = new AuditEntry(EntityType.MODEL, model.getId(), "former-actor",
                    "SOURCE_ACTION", "source summary");
            audit.setTransferKey("snapshot-audit-key");
            audit.restoreBackupFields(new AuditEntry.BackupValues(EntityType.MODEL, model.getId(), "removed-model-key",
                    "former-actor", "SOURCE_ACTION", "source summary", Instant.parse("2024-06-08T09:11:12Z")));
            audits.saveAndFlush(audit);

            String exported = mockMvc.perform(get("/api/data-transfers/backup")
                            .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)).accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            JsonNode export = MAPPER.readTree(exported);
            assertEquals("removed-model-key", export.path("comments").get(0).path("targetKey").asText());
            assertEquals("removed-model-key", java.util.stream.StreamSupport.stream(
                    export.path("auditEntries").spliterator(), false)
                    .filter(row -> row.path("key").asText().equals("snapshot-audit-key"))
                    .findFirst().orElseThrow().path("targetKey").asText());
            assertTrue(export.path("historicalTargets").toString().contains("removed-model-key"));

            field.update("Mutated after export", 42.25, -73.5);
            airfields.saveAndFlush(field);
            long publicFieldId = field.getId();
            String previewToken = MAPPER.readTree(preview(exported, adminToken).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
            JsonNode result = MAPPER.readTree(importFile(exported, adminToken, previewToken)
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            assertFalse(result.path("currentUserMustReauthenticate").booleanValue());
            assertEquals("Snapshot Field", airfields.findById(publicFieldId).orElseThrow().getName());
            assertEquals(17, batteries.findAll().stream()
                    .filter(row -> row.getTransferKey().equals("snapshot-battery-key")).findFirst().orElseThrow()
                    .getCycles());
            assertEquals(1, flights.findAll().stream()
                    .filter(row -> row.getTransferKey().equals("snapshot-flight-key")).count());
            assertEquals(BatteryConnectionMode.SERIES, flights.findAll().stream()
                    .filter(row -> row.getTransferKey().equals("snapshot-flight-key")).findFirst().orElseThrow()
                    .getBatteryConnectionMode());
            JsonNode restored = MAPPER.readTree(mockMvc.perform(get("/api/data-transfers/backup")
                            .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)).accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            JsonNode exportedCharge = java.util.stream.StreamSupport.stream(
                    restored.path("charges").spliterator(), false)
                    .filter(row -> row.path("key").asText().equals("snapshot-charge-key")).findFirst().orElseThrow();
            List<BigDecimal> restoredVoltages = MAPPER.convertValue(exportedCharge.path("cellVoltages"),
                    MAPPER.getTypeFactory().constructCollectionType(List.class, BigDecimal.class));
            assertEquals(2, restoredVoltages.size());
            assertEquals(0, new BigDecimal("3.710").compareTo(restoredVoltages.get(0)));
            assertEquals(0, new BigDecimal("3.720").compareTo(restoredVoltages.get(1)));
            JsonNode exportedImage = java.util.stream.StreamSupport.stream(
                    restored.path("modelImages").spliterator(), false)
                    .filter(row -> row.path("key").asText().equals("snapshot-image-key")).findFirst().orElseThrow();
            assertTrue(java.util.Arrays.equals(imageBytes,
                    java.util.Base64.getDecoder().decode(exportedImage.path("imageBase64").asText())));
            assertEquals("removed-model-key", java.util.stream.StreamSupport.stream(
                    restored.path("comments").spliterator(), false)
                    .filter(row -> row.path("key").asText().equals("snapshot-comment-key")).findFirst().orElseThrow()
                    .path("targetKey").asText());
            assertEquals("removed-model-key", java.util.stream.StreamSupport.stream(
                    restored.path("auditEntries").spliterator(), false)
                    .filter(row -> row.path("key").asText().equals("snapshot-audit-key")).findFirst().orElseThrow()
                    .path("targetKey").asText());
            assertEquals(sourceUser.getPasswordHash(), users.findByUsername("snapshot-restored-pilot")
                    .orElseThrow().getPasswordHash());
            assertTrue(audits.findAll().stream().anyMatch(row -> row.getAction().equals("BACKUP_MERGE_APPLIED")));

            long auditCount = audits.count();
            String repeatPreview = MAPPER.readTree(preview(exported, adminToken).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
            importFile(exported, adminToken, repeatPreview).andExpect(status().isOk());
            assertEquals(auditCount, audits.count());
            assertFalse(login("snapshot-restored-pilot", "RestoredPilot2026!").isBlank());
    }

    private String emptySnapshot(int version) {
        return "{\"formatVersion\":" + version
                + ",\"users\":[],\"pilots\":[],\"models\":[],\"batteries\":[],\"airfields\":[],\"flights\":[],"
                + "\"charges\":[],\"maintenanceEntries\":[],\"modelImages\":[],\"comments\":[],"
                + "\"auditEntries\":[],\"historicalTargets\":[]}";
    }

    private org.springframework.test.web.servlet.ResultActions preview(String content, String token) throws Exception {
        return mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(content))
                .param("mode", "merge").header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private org.springframework.test.web.servlet.ResultActions importFile(String content, String token,
            String previewToken) throws Exception {
        return mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(content))
                .param("mode", "merge").param("previewToken", previewToken)
                .header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private MockMultipartFile file(String content) {
        return new MockMultipartFile("file", "snapshot.json", MediaType.APPLICATION_JSON_VALUE,
                content.getBytes(StandardCharsets.UTF_8));
    }

    private String login(String username, String password) throws Exception {
        String request = MAPPER.writeValueAsString(Map.of("username", username, "password", password));
        MvcResult response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(request)).andExpect(status().isOk()).andReturn();
        return MAPPER.readTree(response.getResponse().getContentAsString()).path("token").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
