package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldMetadata;
import com.flightlog.backend.airfield.AirfieldType;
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
import com.flightlog.backend.common.persistence.BaseEntity;
import com.flightlog.backend.flight.BatteryConnectionMode;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.maintenance.MaintenanceRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.model.ModelImage;
import com.flightlog.backend.model.ModelImageRepository;
import com.flightlog.backend.model.ModelImageProcessor;
import com.flightlog.backend.model.ModelMetadata;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotImage;
import com.flightlog.backend.pilot.PilotImageRepository;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.Base64;
import java.util.UUID;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=snapshot-admin",
        "flightlog.bootstrap-admin.password=SnapshotAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:backup-merge-api;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class BackupMergeApiTest {
    private static final ObjectMapper MAPPER = JsonMapper.builder().addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build();
    private static final ObjectMapper EXACT_MAPPER = exactMapper();
    private static final String PASSWORD = "SnapshotAdmin2026!";

    private static ObjectMapper exactMapper() {
        ObjectMapper mapper = JsonMapper.builder().addModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
        mapper.setNodeFactory(JsonNodeFactory.withExactBigDecimals(true));
        return mapper;
    }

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
    private PilotImageRepository pilotImages;
    @Autowired
    private CommentRepository comments;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private ModelImageProcessor imageProcessor;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        UserAccount admin = users.findAll().stream()
                .filter(row -> "snapshot-admin-key".equals(row.getTransferKey())
                        || "snapshot-admin".equals(row.getUsername())).findFirst().orElseThrow();
        admin.setTransferKey("snapshot-admin-key");
        admin.restoreIdentity("snapshot-admin", "snapshot-admin", null, passwordEncoder.encode(PASSWORD),
                UserRole.ADMIN);
        users.saveAndFlush(admin);
    }

    private String versionedUsersSnapshot(List<String> usersJson) {
        return emptySnapshot(1).replace("\"users\":[]", "\"users\":[" + String.join(",", usersJson) + "]");
    }

    private String userJson(String key, String username, String passwordHash, String role) {
        return "{\"key\":\"" + key + "\",\"username\":\"" + username + "\",\"name\":\"" + username
                + "\",\"email\":null,\"passwordHash\":\"" + passwordHash + "\",\"role\":\"" + role + "\"}";
    }

    @Test
    void batteryMetadataOmissionAndExplicitNullHaveDifferentMergeSemantics() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        Pilot pilot = pilots.saveAndFlush(new Pilot("Battery metadata backup pilot", null, null));
        Battery battery = new Battery(pilot, "Battery metadata backup", 1,
                new BigDecimal("1000"), new BigDecimal("40"));
        battery.setMetadata("Maker", "custom type", new BigDecimal("2"), new BigDecimal("80"));
        battery.setCycles(11);
        battery.setPurchaseDate(LocalDate.of(2024, 2, 3));
        battery = batteries.saveAndFlush(battery);
        String key = battery.getTransferKey();
        charges.saveAndFlush(new Charge(battery.getId(), Instant.parse("2025-01-01T10:00:00Z"),
                new BigDecimal("100"), List.of(new BigDecimal("3.8")), null));
        ObjectNode snapshot = (ObjectNode) MAPPER.readTree(export(token));
        ObjectNode exported = (ObjectNode) findBattery(snapshot, key);
        assertEquals("Maker", exported.get("manufacturer").asText());
        assertEquals("custom type", exported.get("batteryType").asText());
        assertEquals(0, exported.get("chargeCRating").decimalValue().compareTo(new BigDecimal("2")));
        assertEquals(0, exported.get("maxDischargeCRating").decimalValue().compareTo(new BigDecimal("80")));
        assertEquals(11, exported.get("cycles").intValue());
        assertEquals("2024-02-03", exported.get("purchaseDate").asText());
        int historyCount = snapshot.path("charges").size();

        ObjectNode old = snapshot.deepCopy();
        ObjectNode oldBattery = (ObjectNode) findBattery(old, key);
        oldBattery.remove(List.of("manufacturer", "batteryType", "chargeCRating", "maxDischargeCRating"));
        String oldInput = MAPPER.writeValueAsString(old);
        JsonNode oldPreview = MAPPER.readTree(preview(oldInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(oldInput, token, oldPreview.path("previewToken").asText()).andExpect(status().isOk());
        String preservedJson = export(token);
        JsonNode preserved = MAPPER.readTree(preservedJson);
        assertEquals(exported, findBattery(preserved, key));
        assertEquals(historyCount, preserved.path("charges").size());
        String paddedInput = preservedJson.replace("\"manufacturer\":\"Maker\"", "\"manufacturer\":\"  Maker  \"")
                .replace("\"batteryType\":\"custom type\"", "\"batteryType\":\"  custom type  \"");
        JsonNode paddedPreview = MAPPER.readTree(preview(paddedInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(0, paddedPreview.path("collections").path("batteries").path("update").intValue());
        importFile(paddedInput, token, paddedPreview.path("previewToken").asText()).andExpect(status().isOk());
        assertEquals(exported, findBattery(MAPPER.readTree(export(token)), key));

        ObjectNode clear = preserved.deepCopy();
        ObjectNode clearBattery = (ObjectNode) findBattery(clear, key);
        for (String field : List.of("manufacturer", "batteryType", "chargeCRating", "maxDischargeCRating")) {
            clearBattery.putNull(field);
        }
        String clearInput = MAPPER.writeValueAsString(clear);
        JsonNode clearPreview = MAPPER.readTree(preview(clearInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(clearInput, token, clearPreview.path("previewToken").asText()).andExpect(status().isOk());
        JsonNode result = MAPPER.readTree(export(token));
        JsonNode cleared = findBattery(result, key);
        for (String field : List.of("manufacturer", "batteryType", "chargeCRating", "maxDischargeCRating")) {
            assertTrue(cleared.has(field), field);
            assertTrue(cleared.get(field).isNull(), field);
        }
        assertEquals(11, cleared.get("cycles").intValue());
        assertEquals(historyCount, result.path("charges").size());

        String populatedInput = MAPPER.writeValueAsString(snapshot);
        JsonNode restorePreview = MAPPER.readTree(preview(populatedInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(populatedInput, token, restorePreview.path("previewToken").asText()).andExpect(status().isOk());
        JsonNode restored = MAPPER.readTree(export(token));
        assertEquals(exported, findBattery(restored, key));
        assertEquals(snapshot.get("charges"), restored.get("charges"));
        assertTrue(findBattery(restored, key).get("cycles").isIntegralNumber());
        assertEquals(11, findBattery(restored, key).get("cycles").intValue());

        ObjectNode unmatched = old.deepCopy();
        ObjectNode newBattery = oldBattery.deepCopy();
        String newKey = "new-battery-" + UUID.randomUUID();
        newBattery.put("key", newKey);
        newBattery.put("name", "Unmatched old battery");
        newBattery.putNull("cRating");
        newBattery.putNull("purchaseDate");
        newBattery.putNull("cycles");
        ((com.fasterxml.jackson.databind.node.ArrayNode) unmatched.get("batteries")).add(newBattery);
        String unmatchedInput = MAPPER.writeValueAsString(unmatched);
        JsonNode unmatchedPreview = MAPPER.readTree(preview(unmatchedInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(unmatchedInput, token, unmatchedPreview.path("previewToken").asText()).andExpect(status().isOk());
        JsonNode created = findBattery(MAPPER.readTree(export(token)), newKey);
        for (String field : List.of("manufacturer", "batteryType", "cRating", "chargeCRating",
                "maxDischargeCRating", "cycles", "purchaseDate")) {
            assertTrue(created.has(field) && created.get(field).isNull(), field);
        }

        JsonNode replacementPreview = MAPPER.readTree(replacePreview(oldInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        replaceImport(oldInput, token, replacementPreview.path("previewToken").asText(), true)
                .andExpect(status().isOk());
        String restoredToken = login("snapshot-admin", PASSWORD);
        JsonNode replaced = MAPPER.readTree(export(restoredToken));
        JsonNode replacedBattery = findBattery(replaced, key);
        for (String field : List.of("manufacturer", "batteryType", "chargeCRating", "maxDischargeCRating")) {
            assertTrue(replacedBattery.has(field) && replacedBattery.get(field).isNull(), field);
        }
        assertEquals(11, replacedBattery.get("cycles").intValue());
        assertEquals(historyCount, replaced.path("charges").size());
    }

    @Test
    void legacyVersionedBatteryPilotKeyImportsAsSingleAssociation() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String key = "t31-legacy-" + UUID.randomUUID().toString().replace("-", "");
        String imageBase64 = Base64.getEncoder().encodeToString(normalizedTestImage(0x224466));
        ObjectNode snapshot = (ObjectNode) MAPPER.readTree(completeSnapshot(key,
                passwordEncoder.encode("LegacyBatteryPilot2026!"), imageBase64));
        String pilotKey = "pilot-" + key;
        String batteryKey = "battery-" + key;
        ObjectNode battery = (ObjectNode) snapshot.path("batteries").get(0);
        battery.remove("pilotKeys");
        battery.put("pilotKey", pilotKey);
        String input = MAPPER.writeValueAsString(snapshot);

        JsonNode preview = MAPPER.readTree(preview(input, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(input, token, preview.path("previewToken").asText()).andExpect(status().isOk());

        JsonNode restored = exportedSnapshot(token);
        JsonNode imported = findBattery(restored, batteryKey);
        assertEquals(List.of(pilotKey), textValues(imported.path("pilotKeys")));
        assertFalse(imported.has("pilotKey"), "Exports must not emit the legacy singular pilotKey");
        assertEquals(17, imported.path("cycles").intValue());
        assertEquals(1, java.util.stream.StreamSupport.stream(restored.path("charges").spliterator(), false)
                .filter(charge -> batteryKey.equals(charge.path("batteryKey").asText())).count());
        assertEquals(batteryKey,
                findByKey(restored.path("charges"), "charge-" + key).path("batteryKey").asText());
        assertEquals(List.of(batteryKey), textValues(findFlight(restored, "flight-" + key).path("batteryKeys")));
    }

    @Test
    void versionedBatteryPilotPropertyRejectionsLeaveStateUnchanged() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String key = "t31-invalid-" + UUID.randomUUID().toString().replace("-", "");
        String imageBase64 = Base64.getEncoder().encodeToString(normalizedTestImage(0x335577));
        String base = completeSnapshot(key, passwordEncoder.encode("InvalidBatteryPilot2026!"), imageBase64);
        JsonNode before = exportedSnapshot(token);
        long auditsBefore = audits.count();
        String previewToken = MAPPER.readTree(preview(emptySnapshot(1), token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("previewToken").asText();

        List<ObjectNode> invalidDocuments = new ArrayList<>();
        ObjectNode both = (ObjectNode) MAPPER.readTree(base);
        ((ObjectNode) both.path("batteries").get(0)).put("pilotKey", "pilot-" + key);
        invalidDocuments.add(both);
        ObjectNode neither = (ObjectNode) MAPPER.readTree(base);
        ((ObjectNode) neither.path("batteries").get(0)).remove("pilotKeys");
        invalidDocuments.add(neither);
        ObjectNode unsortedEmpty = (ObjectNode) MAPPER.readTree(base);
        ((ObjectNode) unsortedEmpty.path("batteries").get(0)).putArray("pilotKeys");
        invalidDocuments.add(unsortedEmpty);

        for (ObjectNode invalid : invalidDocuments) {
            String document = MAPPER.writeValueAsString(invalid);
            preview(document, token).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
            importFile(document, token, previewToken).andExpect(status().isBadRequest());
            replacePreview(document, token).andExpect(status().isBadRequest());
            assertEquals(before, exportedSnapshot(token));
            assertEquals(auditsBefore, audits.count());
        }
    }

    @Test
    void mergeAndReplaceApplyCompleteBatteryPilotListsAndPreserveHistory() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String key = "t31-complete-" + UUID.randomUUID().toString().replace("-", "");
        String imageBase64 = Base64.getEncoder().encodeToString(normalizedTestImage(0x445588));
        String passwordHash = passwordEncoder.encode("CompleteBatteryPilot2026!");
        ObjectNode snapshot = (ObjectNode) MAPPER.readTree(completeSnapshot(key, passwordHash, imageBase64));
        String pilotKey = "pilot-" + key;
        String secondPilotKey = "pilot-second-" + key;
        String batteryKey = "battery-" + key;
        ObjectNode secondPilot = (ObjectNode) snapshot.path("pilots").get(0).deepCopy();
        secondPilot.put("key", secondPilotKey);
        secondPilot.put("name", "Second shared pilot");
        secondPilot.putArray("managerKeys");
        ((com.fasterxml.jackson.databind.node.ArrayNode) snapshot.path("pilots")).add(secondPilot);
        ObjectNode battery = (ObjectNode) snapshot.path("batteries").get(0);

        battery.putArray("pilotKeys").add(secondPilotKey).add(pilotKey);
        String expanded = MAPPER.writeValueAsString(snapshot);
        JsonNode expandedPreview = MAPPER.readTree(preview(expanded, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(expanded, token, expandedPreview.path("previewToken").asText()).andExpect(status().isOk());
        JsonNode afterExpand = exportedSnapshot(token);
        assertEquals(List.of(pilotKey, secondPilotKey).stream().sorted().toList(),
                textValues(findBattery(afterExpand, batteryKey).path("pilotKeys")));
        long batteryId = batteries.findAll().stream()
                .filter(row -> batteryKey.equals(row.getTransferKey())).findFirst().orElseThrow().getId();
        List<String> chargeKeys = recordKeys(afterExpand.path("charges"));

        battery.putArray("pilotKeys").add(pilotKey);
        String narrowed = MAPPER.writeValueAsString(snapshot);
        JsonNode narrowedPreview = MAPPER.readTree(preview(narrowed, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(narrowed, token, narrowedPreview.path("previewToken").asText()).andExpect(status().isOk());
        JsonNode afterNarrow = exportedSnapshot(token);
        assertEquals(List.of(pilotKey), textValues(findBattery(afterNarrow, batteryKey).path("pilotKeys")));
        assertEquals(batteryId, batteries.findAll().stream()
                .filter(row -> batteryKey.equals(row.getTransferKey())).findFirst().orElseThrow().getId(),
                "Merge preserves the persisted battery ID");
        assertEquals(chargeKeys, recordKeys(afterNarrow.path("charges")));
        assertEquals(List.of(batteryKey),
                textValues(findFlight(afterNarrow, "flight-" + key).path("batteryKeys")));

        JsonNode beforeReplace = exportedSnapshot(token);
        String adminUser = userJson("snapshot-admin-key", "snapshot-admin",
                findByKey(beforeReplace.path("users"), "snapshot-admin-key").path("passwordHash").asText(), "ADMIN");
        battery.putArray("pilotKeys").add(secondPilotKey).add(pilotKey);
        ObjectNode replaceSnapshot = snapshot.deepCopy();
        ((com.fasterxml.jackson.databind.node.ArrayNode) replaceSnapshot.path("users"))
                .add(MAPPER.readTree(adminUser));
        String replaced = MAPPER.writeValueAsString(replaceSnapshot);
        JsonNode replacePreview = MAPPER.readTree(replacePreview(replaced, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        replaceImport(replaced, token, replacePreview.path("previewToken").asText(), true)
                .andExpect(status().isOk());
        String replacedToken = login("snapshot-admin", PASSWORD);
        JsonNode afterReplace = exportedSnapshot(replacedToken);
        assertEquals(List.of(pilotKey, secondPilotKey).stream().sorted().toList(),
                textValues(findBattery(afterReplace, batteryKey).path("pilotKeys")));
        assertEquals(List.of("charge-" + key), recordKeys(afterReplace.path("charges")));
        assertEquals(List.of(batteryKey),
                textValues(findFlight(afterReplace, "flight-" + key).path("batteryKeys")));
        assertEquals(17, findBattery(afterReplace, batteryKey).path("cycles").intValue());
    }

    private List<String> recordKeys(JsonNode records) {
        List<String> keys = new ArrayList<>();
        records.forEach(record -> keys.add(record.path("key").asText()));
        return keys;
    }

    private List<String> textValues(JsonNode owner) {
        if (owner.isArray()) {
            List<String> values = new ArrayList<>();
            owner.forEach(value -> values.add(value.asText()));
            return values;
        }
        return List.of(owner.asText());
    }

    private JsonNode findBattery(JsonNode snapshot, String key) {
        for (JsonNode battery : snapshot.path("batteries")) {
            if (key.equals(battery.path("key").asText())) {
                return battery;
            }
        }
        throw new AssertionError("Battery not found: " + key);
    }

    private JsonNode findModel(JsonNode snapshot, String key) {
        for (JsonNode model : snapshot.path("models")) {
            if (key.equals(model.path("key").asText())) {
                return model;
            }
        }
        throw new AssertionError("Model not found: " + key);
    }

    private AircraftModel modelByKey(String key) {
        return models.findAll().stream().filter(row -> key.equals(row.getTransferKey()))
                .findFirst().orElseThrow();
    }

    @Test
    void numericallyEqualContinuousRatingScaleIsMergeNoOp() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        Pilot pilot = pilots.saveAndFlush(new Pilot("Scale comparison pilot", null, null));
        Battery battery = new Battery(pilot, "Scale comparison battery", 1,
                new BigDecimal("1000.00"), new BigDecimal("39.20"));
        battery.setPurchaseDate(LocalDate.of(2024, 1, 1));
        battery = batteries.saveAndFlush(battery);
        String key = battery.getTransferKey();
        long id = battery.getId();
        String original = export(token);
        assertEquals(1, original.split("\"cRating\":39\\.20", -1).length - 1);
        String incoming = original.replace("\"cRating\":39.20", "\"cRating\":39.2");
        long beforeVersion = batteries.findById(id).orElseThrow().getVersion();
        long beforeAudits = audits.count();
        JsonNode preview = MAPPER.readTree(preview(incoming, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode counts = preview.get("collections").get("batteries");
        assertTrue(counts.get("update").isIntegralNumber());
        assertEquals(0, counts.get("update").intValue());
        assertTrue(counts.get("noOp").isIntegralNumber());
        assertEquals(MAPPER.readTree(original).get("batteries").size(), counts.get("noOp").intValue());
        JsonNode imported = MAPPER.readTree(importFile(incoming, token, preview.get("previewToken").textValue())
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(0, imported.get("collections").get("batteries").get("update").intValue());
        assertEquals(beforeVersion, batteries.findById(id).orElseThrow().getVersion());
        assertEquals(beforeAudits, audits.count());
        assertEquals(findBattery(MAPPER.readTree(original), key), findBattery(MAPPER.readTree(export(token)), key));
        assertEquals(0, new BigDecimal("39.20").compareTo(batteries.findById(id).orElseThrow().getCRating()));
        String changed = original.replace("\"cRating\":39.20", "\"cRating\":39.21");
        JsonNode changedPreview = MAPPER.readTree(preview(changed, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(1, changedPreview.get("collections").get("batteries").get("update").intValue());
    }

    @Test
    void backupMergeAndReplaceRecalculateBatteryHealthAndOmitDerivedFields() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String key = "health-backup-" + UUID.randomUUID().toString().replace("-", "");
        String imageBase64 = Base64.getEncoder().encodeToString(normalizedTestImage(0x556677));
        String passwordHash = passwordEncoder.encode("HealthBackupPassword2026!");
        ObjectNode snapshot = (ObjectNode) MAPPER.readTree(completeSnapshot(key, passwordHash, imageBase64));
        String input = MAPPER.writeValueAsString(snapshot);
        assertTrue(batteries.findAll().stream().noneMatch(row -> ("battery-" + key).equals(row.getTransferKey())));
        JsonNode preview = MAPPER.readTree(preview(input, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertTrue(batteries.findAll().stream().noneMatch(row -> ("battery-" + key).equals(row.getTransferKey())),
                "backup preview writes no battery health");
        importFile(input, token, preview.path("previewToken").asText()).andExpect(status().isOk());

        Battery mergedBattery = batteries.findAll().stream()
                .filter(row -> ("battery-" + key).equals(row.getTransferKey())).findFirst().orElseThrow();
        Charge mergedCharge = charges.findAll().stream()
                .filter(row -> ("charge-" + key).equals(row.getTransferKey())).findFirst().orElseThrow();
        assertEquals(56, mergedBattery.getHealthScore());
        assertEquals("POOR", mergedBattery.getHealthStatus().name());
        assertEquals("UNKNOWN", mergedBattery.getHealthTrend().name());
        assertEquals(1, mergedBattery.getHealthAlgorithmVersion());
        assertEquals(56, mergedCharge.getHealthScore());
        assertEquals(1, mergedCharge.getHealthAlgorithmVersion());
        JsonNode exportedAfterMerge = exportedSnapshot(token);
        for (JsonNode battery : exportedAfterMerge.path("batteries")) {
            assertFalse(battery.has("health"));
            assertFalse(battery.has("healthScore"));
        }
        for (JsonNode charge : exportedAfterMerge.path("charges")) {
            assertFalse(charge.has("healthScore"));
            assertFalse(charge.has("health"));
        }

        JsonNode beforeReplace = exportedSnapshot(token);
        String adminUser = userJson("snapshot-admin-key", "snapshot-admin",
                findByKey(beforeReplace.path("users"), "snapshot-admin-key").path("passwordHash").asText(), "ADMIN");
        ObjectNode replaced = snapshot.deepCopy();
        ((com.fasterxml.jackson.databind.node.ArrayNode) replaced.path("users"))
                .add(MAPPER.readTree(adminUser));
        ((ObjectNode) replaced.path("charges").get(0)).put("capacityCharged", new BigDecimal("1500.00"));
        String replacedInput = MAPPER.writeValueAsString(replaced);
        JsonNode replacePreview = MAPPER.readTree(replacePreview(replacedInput, token)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        replaceImport(replacedInput, token, replacePreview.path("previewToken").asText(), true)
                .andExpect(status().isOk());
        String restoredToken = login("snapshot-admin", PASSWORD);
        Battery replacedBattery = batteries.findAll().stream()
                .filter(row -> ("battery-" + key).equals(row.getTransferKey())).findFirst().orElseThrow();
        Charge replacedCharge = charges.findAll().stream()
                .filter(row -> ("charge-" + key).equals(row.getTransferKey())).findFirst().orElseThrow();
        assertEquals(75, replacedBattery.getHealthScore());
        assertEquals("FAIR", replacedBattery.getHealthStatus().name());
        assertEquals("UNKNOWN", replacedBattery.getHealthTrend().name());
        assertEquals(1, replacedBattery.getHealthAlgorithmVersion());
        assertEquals(75, replacedCharge.getHealthScore());
        assertEquals(1, replacedCharge.getHealthAlgorithmVersion());
        JsonNode exportedAfterReplace = exportedSnapshot(restoredToken);
        for (JsonNode battery : exportedAfterReplace.path("batteries")) {
            assertFalse(battery.has("health"));
        }
        for (JsonNode charge : exportedAfterReplace.path("charges")) {
            assertFalse(charge.has("healthScore"));
        }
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
    void explicitNullAirfieldSharesRejectWithoutChangingSnapshot() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        Pilot recipient = pilots.saveAndFlush(new Pilot("Null shares recipient", null, null));
        Airfield field = new Airfield("Null shares field", 1.0, 2.0);
        field.addShare(recipient);
        field = airfields.saveAndFlush(field);
        String key = field.getTransferKey();
        JsonNode before = MAPPER.readTree(export(token));
        assertTrue(findAirfield(before, key).path("sharedPilotKeys").isArray());
        assertEquals(recipient.getTransferKey(), findAirfield(before, key).path("sharedPilotKeys").get(0).asText());

        ObjectNode invalid = (ObjectNode) before.deepCopy();
        ((ObjectNode) findAirfield(invalid, key)).putNull("sharedPilotKeys");
        String input = MAPPER.writeValueAsString(invalid);
        preview(input, token).andExpect(status().isBadRequest());
        replacePreview(input, token).andExpect(status().isBadRequest());
        assertEquals(before, MAPPER.readTree(export(token)));
        for (List<String> keys : List.of(List.of("missing-share-pilot"),
                List.of(recipient.getTransferKey(), recipient.getTransferKey()))) {
            ObjectNode badReferences = (ObjectNode) before.deepCopy();
            ((ObjectNode) findAirfield(badReferences, key)).set("sharedPilotKeys", MAPPER.valueToTree(keys));
            preview(MAPPER.writeValueAsString(badReferences), token).andExpect(status().isBadRequest());
            assertEquals(before, MAPPER.readTree(export(token)));
        }

        ObjectNode omitted = (ObjectNode) before.deepCopy();
        ((ObjectNode) findAirfield(omitted, key)).remove("sharedPilotKeys");
        String earlierVersionOne = MAPPER.writeValueAsString(omitted);
        long auditsBeforeOmittedMerge = audits.count();
        String previewToken = MAPPER.readTree(preview(earlierVersionOne, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
        importFile(earlierVersionOne, token, previewToken).andExpect(status().isOk());
        JsonNode afterOmittedMerge = MAPPER.readTree(export(token));
        JsonNode beforeWithoutAudit = before.deepCopy();
        JsonNode afterWithoutAudit = afterOmittedMerge.deepCopy();
        ((ObjectNode) beforeWithoutAudit).remove("auditEntries");
        ((ObjectNode) afterWithoutAudit).remove("auditEntries");
        assertEquals(beforeWithoutAudit, afterWithoutAudit,
                "an earlier version-1 backup preserves omitted shares on Merge");
        assertEquals(recipient.getTransferKey(), findAirfield(afterOmittedMerge, key)
                .path("sharedPilotKeys").get(0).asText());
        assertEquals(auditsBeforeOmittedMerge + 1, audits.count(),
                "successful public Merge records its expected audit event");
        before = afterOmittedMerge;

        ObjectNode cleared = (ObjectNode) before.deepCopy();
        ((ObjectNode) findAirfield(cleared, key)).putArray("sharedPilotKeys");
        String clearInput = MAPPER.writeValueAsString(cleared);
        String clearToken = MAPPER.readTree(preview(clearInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
        importFile(clearInput, token, clearToken).andExpect(status().isOk());
        JsonNode clearedShares = findAirfield(MAPPER.readTree(export(token)), key).path("sharedPilotKeys");
        assertTrue(clearedShares.isArray());
        assertTrue(clearedShares.isEmpty());
        String restoreInput = MAPPER.writeValueAsString(before);
        String restoreToken = MAPPER.readTree(preview(restoreInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
        importFile(restoreInput, token, restoreToken).andExpect(status().isOk());
        assertEquals(recipient.getTransferKey(),
                findAirfield(MAPPER.readTree(export(token)), key).path("sharedPilotKeys").get(0).asText());

        String replaceToken = MAPPER.readTree(replacePreview(restoreInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
        replaceImport(restoreInput, token, replaceToken, true).andExpect(status().isOk());
        token = login("snapshot-admin", PASSWORD);
        assertEquals(before, MAPPER.readTree(export(token)));

        String omittedReplaceToken = MAPPER.readTree(replacePreview(earlierVersionOne, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
        replaceImport(earlierVersionOne, token, omittedReplaceToken, true).andExpect(status().isOk());
        token = login("snapshot-admin", PASSWORD);
        JsonNode omittedShares = findAirfield(MAPPER.readTree(export(token)), key).path("sharedPilotKeys");
        assertTrue(omittedShares.isArray());
        assertTrue(omittedShares.isEmpty());

        ObjectNode withNewField = (ObjectNode) MAPPER.readTree(export(token));
        ObjectNode newField = ((ObjectNode) findAirfield(withNewField, key)).deepCopy();
        String newKey = "new-omitted-shares-" + UUID.randomUUID();
        newField.put("key", newKey);
        newField.put("name", "New omitted shares field");
        newField.remove("sharedPilotKeys");
        ((com.fasterxml.jackson.databind.node.ArrayNode) withNewField.path("airfields")).add(newField);
        String newInput = MAPPER.writeValueAsString(withNewField);
        String newToken = MAPPER.readTree(preview(newInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
        importFile(newInput, token, newToken).andExpect(status().isOk());
        JsonNode newShares = findAirfield(MAPPER.readTree(export(token)), newKey).path("sharedPilotKeys");
        assertTrue(newShares.isArray());
        assertTrue(newShares.isEmpty());
    }

    @Test
    void airfieldPrivacyBackupsRoundTripPrivateOwnershipAndVersionOneOmissionDefaults() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        Pilot owner = pilots.saveAndFlush(new Pilot("Privacy backup owner", null, null));
        Pilot sharedPilot = pilots.saveAndFlush(new Pilot("Privacy backup shared pilot", null, null));
        Airfield privateOwned = new Airfield("Private backup field", 1.0, 2.0);
        privateOwned.setTransferKey("privacy-owned-" + UUID.randomUUID());
        privateOwned.updatePrivacy(owner, com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE);
        privateOwned.addShare(sharedPilot);
        privateOwned = airfields.saveAndFlush(privateOwned);
        long privateId = privateOwned.getId();
        String privateKey = privateOwned.getTransferKey();
        String sharedPilotKey = sharedPilot.getTransferKey();
        Airfield privateAdminOnly = new Airfield("Admin-only backup field", 3.0, 4.0);
        privateAdminOnly.setTransferKey("privacy-admin-only-" + UUID.randomUUID());
        privateAdminOnly.updatePrivacy(null, com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE);
        airfields.saveAndFlush(privateAdminOnly);
        Airfield publicOwned = new Airfield("Public owned backup field", 5.0, 6.0);
        publicOwned.setTransferKey("privacy-public-owned-" + UUID.randomUUID());
        publicOwned.updatePrivacy(owner, com.flightlog.backend.airfield.AirfieldVisibility.PUBLIC);
        airfields.saveAndFlush(publicOwned);

        AircraftModel model = models.saveAndFlush(new AircraftModel(owner, "Privacy backup model",
                LocalDate.of(2025, 1, 1), ModelStatus.READY, ModelType.PLANE));
        Flight flight = new Flight(owner, privateOwned, model, Set.of());
        flight.setFlightDetails(Instant.parse("2026-04-01T10:00:00Z"), 60, 1, "Private relation", null);
        flight = flights.saveAndFlush(flight);
        long flightId = flight.getId();
        String flightKey = flight.getTransferKey();
        String ownerKey = owner.getTransferKey();

        String snapshot = export(token);
        JsonNode source = MAPPER.readTree(snapshot);
        JsonNode privateRecord = findAirfield(source, privateKey);
        assertEquals(ownerKey, privateRecord.path("ownerPilotKey").asText());
        assertEquals("PRIVATE", privateRecord.path("visibility").asText());
        assertEquals(List.of(sharedPilotKey), MAPPER.convertValue(privateRecord.path("sharedPilotKeys"),
                MAPPER.getTypeFactory().constructCollectionType(List.class, String.class)));
        assertEquals("PRIVATE", findAirfield(source, privateAdminOnly.getTransferKey()).path("visibility").asText());
        assertTrue(findAirfield(source, privateAdminOnly.getTransferKey()).path("ownerPilotKey").isNull());
        assertEquals(ownerKey, findAirfield(source, publicOwned.getTransferKey()).path("ownerPilotKey").asText());
        assertEquals("PUBLIC", findAirfield(source, publicOwned.getTransferKey()).path("visibility").asText());
        assertEquals(privateKey, findFlight(source, flightKey).path("airfieldKey").asText());

        JsonNode explicitMergePreview = MAPPER.readTree(preview(snapshot, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(snapshot, token, explicitMergePreview.path("previewToken").asText()).andExpect(status().isOk());
        assertAirfieldPrivacy(token, privateKey, ownerKey, "PRIVATE");
        assertShareSet(token, privateKey, Set.of(sharedPilotKey));
        assertAirfieldPrivacy(token, privateAdminOnly.getTransferKey(), null, "PRIVATE");
        assertAirfieldPrivacy(token, publicOwned.getTransferKey(), ownerKey, "PUBLIC");
        assertFlightAirfield(flightKey, privateKey);

        long auditsBeforeInvalidOwner = audits.count();
        ObjectNode invalidOwner = (ObjectNode) source.deepCopy();
        ((ObjectNode) findAirfield(invalidOwner, privateKey)).put("ownerPilotKey", "missing-owner-key");
        preview(MAPPER.writeValueAsString(invalidOwner), token).andExpect(status().isBadRequest());
        assertEquals(auditsBeforeInvalidOwner, audits.count());
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE,
                airfieldByKey(privateKey).getVisibility());

        JsonNode stalePreview = MAPPER.readTree(preview(snapshot, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        Airfield changedAfterPreview = airfields.findById(privateId).orElseThrow();
        changedAfterPreview.updatePrivacy(owner, com.flightlog.backend.airfield.AirfieldVisibility.PUBLIC);
        airfields.saveAndFlush(changedAfterPreview);
        importFile(snapshot, token, stalePreview.path("previewToken").asText()).andExpect(status().isConflict());
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PUBLIC, airfieldByKey(privateKey).getVisibility());
        Airfield restoredPrivate = airfields.findById(privateId).orElseThrow();
        restoredPrivate.updatePrivacy(owner, com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE);
        airfields.saveAndFlush(restoredPrivate);

        ObjectNode earlierVersionOneMerge = (ObjectNode) source.deepCopy();
        earlierVersionOneMerge.withArray("airfields").forEach(record -> {
            ((ObjectNode) record).remove("ownerPilotKey");
            ((ObjectNode) record).remove("visibility");
        });
        String unmatchedKey = "privacy-unmatched-" + UUID.randomUUID();
        earlierVersionOneMerge.withArray("airfields").add(MAPPER.readTree(
                airfieldJson(unmatchedKey, "Unmatched earlier backup field", 7.0, 8.0, null)));
        String earlierVersionOneDocument = MAPPER.writeValueAsString(earlierVersionOneMerge);
        JsonNode mergePreview = MAPPER.readTree(preview(earlierVersionOneDocument, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(earlierVersionOneDocument, token, mergePreview.path("previewToken").asText())
                .andExpect(status().isOk());
        Airfield preservedPrivate = airfieldByKey(privateKey);
        assertEquals(privateId, preservedPrivate.getId());
        assertEquals(owner.getId(), preservedPrivate.getOwnerPilot().getId());
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE, preservedPrivate.getVisibility());
        assertEquals(privateId, flights.findWithAssociationsById(flightId).orElseThrow().getAirfield().getId());
        Airfield preservedAdminPrivate = airfieldByKey(privateAdminOnly.getTransferKey());
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE, preservedAdminPrivate.getVisibility());
        assertEquals(null, preservedAdminPrivate.getOwnerPilot());
        Airfield unmatched = airfieldByKey(unmatchedKey);
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PUBLIC, unmatched.getVisibility());
        assertEquals(null, unmatched.getOwnerPilot());

        Pilot newOwner = pilots.saveAndFlush(new Pilot("Privacy updated owner", null, null));
        ObjectNode explicitUpdate = (ObjectNode) MAPPER.readTree(export(token));
        ObjectNode updatedRecord = (ObjectNode) findAirfield(explicitUpdate, privateKey);
        updatedRecord.put("ownerPilotKey", newOwner.getTransferKey());
        updatedRecord.put("visibility", "PUBLIC");
        String explicitUpdateDocument = MAPPER.writeValueAsString(explicitUpdate);
        JsonNode explicitPreview = MAPPER.readTree(preview(explicitUpdateDocument, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(explicitUpdateDocument, token, explicitPreview.path("previewToken").asText())
                .andExpect(status().isOk());
        Airfield explicitlyUpdated = airfieldByKey(privateKey);
        assertEquals(newOwner.getId(), explicitlyUpdated.getOwnerPilot().getId());
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PUBLIC, explicitlyUpdated.getVisibility());

        ObjectNode ownerClear = (ObjectNode) MAPPER.readTree(export(token));
        ObjectNode clearedOwnerRecord = (ObjectNode) findAirfield(ownerClear, privateKey);
        clearedOwnerRecord.putNull("ownerPilotKey");
        clearedOwnerRecord.put("visibility", "PRIVATE");
        String ownerClearDocument = MAPPER.writeValueAsString(ownerClear);
        JsonNode ownerClearPreview = MAPPER.readTree(preview(ownerClearDocument, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(ownerClearDocument, token, ownerClearPreview.path("previewToken").asText())
                .andExpect(status().isOk());
        Airfield explicitlyCleared = airfieldByKey(privateKey);
        assertNull(explicitlyCleared.getOwnerPilot());
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE, explicitlyCleared.getVisibility());

        String earlierVersionOneReplace = export(token);
        ObjectNode replaceDocument = (ObjectNode) MAPPER.readTree(earlierVersionOneReplace);
        replaceDocument.withArray("airfields").forEach(record -> {
            ((ObjectNode) record).remove("ownerPilotKey");
            ((ObjectNode) record).remove("visibility");
        });
        String replaceJson = MAPPER.writeValueAsString(replaceDocument);
        JsonNode replacePreview = MAPPER.readTree(replacePreview(replaceJson, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        replaceImport(replaceJson, token, replacePreview.path("previewToken").asText(), true)
                .andExpect(status().isOk());
        Airfield replacedField = airfieldByKey(privateKey);
        assertEquals(com.flightlog.backend.airfield.AirfieldVisibility.PUBLIC, replacedField.getVisibility());
        assertEquals(null, replacedField.getOwnerPilot());
        Flight replacedFlight = flights.findWithAssociationsById(flightByKey(flightKey).getId()).orElseThrow();
        assertEquals(replacedField.getId(), replacedFlight.getAirfield().getId());
        assertEquals(privateKey, replacedFlight.getAirfield().getTransferKey());

        token = login("snapshot-admin", PASSWORD);
        Pilot currentOwner = pilots.findAll().stream()
                .filter(row -> ownerKey.equals(row.getTransferKey())).findFirst().orElseThrow();
        Airfield explicitPrivateOwned = airfieldByKey(privateKey);
        explicitPrivateOwned.updatePrivacy(currentOwner, com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE);
        airfields.saveAndFlush(explicitPrivateOwned);
        Airfield explicitAdminPrivate = airfieldByKey(privateAdminOnly.getTransferKey());
        explicitAdminPrivate.updatePrivacy(null, com.flightlog.backend.airfield.AirfieldVisibility.PRIVATE);
        airfields.saveAndFlush(explicitAdminPrivate);
        Airfield explicitPublicOwned = airfieldByKey(publicOwned.getTransferKey());
        explicitPublicOwned.updatePrivacy(currentOwner, com.flightlog.backend.airfield.AirfieldVisibility.PUBLIC);
        airfields.saveAndFlush(explicitPublicOwned);
        String explicitSnapshot = export(token);
        JsonNode explicitSnapshotDocument = MAPPER.readTree(explicitSnapshot);
        JsonNode explicitSnapshotPrivate = findAirfield(explicitSnapshotDocument, privateKey);
        assertEquals(ownerKey, explicitSnapshotPrivate.path("ownerPilotKey").asText());
        assertEquals("PRIVATE", explicitSnapshotPrivate.path("visibility").asText());
        assertEquals("PRIVATE", findAirfield(explicitSnapshotDocument, privateAdminOnly.getTransferKey())
                .path("visibility").asText());
        assertEquals("PUBLIC", findAirfield(explicitSnapshotDocument, publicOwned.getTransferKey())
                .path("visibility").asText());
        JsonNode explicitReplacePreview = MAPPER.readTree(
                replacePreview(explicitSnapshot, token).andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString());
        replaceImport(explicitSnapshot, token, explicitReplacePreview.path("previewToken").asText(), true)
                .andExpect(status().isOk());
        token = login("snapshot-admin", PASSWORD);
        currentOwner = pilots.findAll().stream()
                .filter(row -> ownerKey.equals(row.getTransferKey())).findFirst().orElseThrow();
        assertAirfieldPrivacy(token, privateKey, ownerKey, "PRIVATE");
        assertShareSet(token, privateKey, Set.of(sharedPilotKey));
        assertAirfieldPrivacy(token, privateAdminOnly.getTransferKey(), null, "PRIVATE");
        assertAirfieldPrivacy(token, publicOwned.getTransferKey(), ownerKey, "PUBLIC");
        assertFlightAirfield(flightKey, privateKey);

        ensureSnapshotAdmin();
    }

    @Test
    void airfieldMetadataBackupMergeReplaceAndValidationUsePublicEndpoints() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String key = "metadata-airfield-" + UUID.randomUUID();
        Airfield matching = new Airfield("Metadata Backup Field", 11.5, -12.5,
                new AirfieldMetadata.Values(23.0,
                        Set.of(AirfieldType.CONVENTIONAL, AirfieldType.SLOPE_SOARING),
                        "https://example.test/backup", "AT4238"));
        matching.setTransferKey(key);
        matching = airfields.saveAndFlush(matching);
        long matchingId = matching.getId();

        String base = export(token);
        String omitted = backupWithAirfields(base, List.of(
                airfieldJson(key, "Metadata Backup Field", 11.5, -12.5, null),
                airfieldJson(key + "-new", "New Backup Field", 1.0, 2.0, null)));
        String omittedPreview = preview(omitted, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String omittedPreviewToken = MAPPER.readTree(omittedPreview).path("previewToken").asText();
        importFile(omitted, token, omittedPreviewToken).andExpect(status().isOk());
        Airfield preserved = airfieldByKey(key);
        assertEquals(matchingId, preserved.getId());
        assertEquals(-12.5, preserved.getLongitude());
        assertEquals(23.0, preserved.getElevationMeters());
        assertEquals(Set.of(AirfieldType.CONVENTIONAL, AirfieldType.SLOPE_SOARING), preserved.getTypes());
        assertEquals("https://example.test/backup", preserved.getWebsiteUrl());
        assertEquals("AT4238", preserved.getMadbId());
        Airfield newField = airfieldByKey(key + "-new");
        assertEquals(null, newField.getElevationMeters());
        assertTrue(newField.getTypes().isEmpty());
        assertEquals(null, newField.getWebsiteUrl());
        assertEquals(null, newField.getMadbId());

        String populated = backupWithAirfields(export(token), List.of(
                airfieldJson(key, "Metadata Backup Field", 11.5, -12.5,
                        """
                        ,"elevationMeters":-4.25,"types":["WATER_FLYING","INDOOR","WATER_FLYING"],
                        "websiteUrl":" https://example.test/new ","madbId":" AT4238 "
                        """),
                airfieldJson(key + "-new", "New Backup Field", 1.0, 2.0, null)));
        String populatedPreview = preview(populated, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        importFile(populated, token, MAPPER.readTree(populatedPreview).path("previewToken").asText())
                .andExpect(status().isOk());
        Airfield enriched = airfieldByKey(key);
        assertEquals(matchingId, enriched.getId());
        assertEquals(-4.25, enriched.getElevationMeters());
        assertEquals(Set.of(AirfieldType.WATER_FLYING, AirfieldType.INDOOR), enriched.getTypes());
        assertEquals("https://example.test/new", enriched.getWebsiteUrl());
        assertEquals("AT4238", enriched.getMadbId());
        JsonNode exported = MAPPER.readTree(export(token));
        JsonNode exportedAirfield = findAirfield(exported, key);
        assertEquals(-4.25, exportedAirfield.path("elevationMeters").doubleValue());
        assertEquals(Set.of("WATER_FLYING", "INDOOR"),
                fieldNamesAsSet(exportedAirfield.path("types")));
        assertTrue(exportedAirfield.has("madbId"));
        assertEquals("AT4238", exportedAirfield.path("madbId").textValue());
        assertEquals("https://example.test/new", exportedAirfield.path("websiteUrl").textValue());
        assertAirfieldMetadataExport(token, key, -4.25,
                Set.of("WATER_FLYING", "INDOOR"), "https://example.test/new", "AT4238");

        for (String value : List.of("\u00a0DE4238\u00a0", "\u00a0")) {
            String input = backupWithAirfields(export(token), List.of(
                    airfieldJson(key, "Metadata Backup Field", 11.5, -12.5,
                            ",\"madbId\":\"" + value + "\"")));
            String previewBody = preview(input, token).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            importFile(input, token, MAPPER.readTree(previewBody).path("previewToken").asText())
                    .andExpect(status().isOk());
            assertAirfieldMetadataExport(token, key, -4.25,
                    Set.of("WATER_FLYING", "INDOOR"), "https://example.test/new",
                    value.equals("\u00a0") ? null : "DE4238");
        }

        for (String madbId : List.of("AT4238", "DE4238", "4238", "https://ma-db.com/airfield/4238")) {
            String formInput = backupWithAirfields(export(token), List.of(
                    airfieldJson(key, "Metadata Backup Field", 11.5, -12.5,
                            ",\"elevationMeters\":-4.25,\"types\":[\"WATER_FLYING\",\"INDOOR\"],"
                                    + "\"websiteUrl\":\"https://example.test/new\",\"madbId\":\" " + madbId
                                    + " \"")));
            String formPreview = preview(formInput, token).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            importFile(formInput, token, MAPPER.readTree(formPreview).path("previewToken").asText())
                    .andExpect(status().isOk());
            assertEquals(madbId, airfieldByKey(key).getMadbId());
            assertAirfieldMetadataExport(token, key, -4.25,
                    Set.of("WATER_FLYING", "INDOOR"), "https://example.test/new", madbId);
        }

        String cleared = backupWithAirfields(export(token), List.of(
                airfieldJson(key, "Metadata Backup Field", 11.5, -12.5,
                        ",\"elevationMeters\":null,\"types\":[],\"websiteUrl\":null,\"madbId\":null"),
                airfieldJson(key + "-new", "New Backup Field", 1.0, 2.0, null)));
        String clearPreview = preview(cleared, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        importFile(cleared, token, MAPPER.readTree(clearPreview).path("previewToken").asText())
                .andExpect(status().isOk());
        assertEquals(null, airfieldByKey(key).getElevationMeters());
        assertTrue(airfieldByKey(key).getTypes().isEmpty());
        assertEquals(null, airfieldByKey(key).getWebsiteUrl());
        assertEquals(null, airfieldByKey(key).getMadbId());
        JsonNode clearedExport = MAPPER.readTree(export(token));
        JsonNode clearedAirfield = findAirfield(clearedExport, key);
        assertTrue(clearedAirfield.has("elevationMeters"));
        assertTrue(clearedAirfield.get("elevationMeters").isNull());
        assertTrue(clearedAirfield.has("types"));
        assertTrue(clearedAirfield.get("types").isArray());
        assertTrue(clearedAirfield.get("types").isEmpty());
        assertTrue(clearedAirfield.has("websiteUrl"));
        assertTrue(clearedAirfield.get("websiteUrl").isNull());
        assertTrue(clearedAirfield.has("madbId"));
        assertTrue(clearedAirfield.get("madbId").isNull());
        assertAirfieldMetadataExport(token, key, null, Set.of(), null, null);

        String metadataBeforeNullTypeClear = backupWithAirfields(export(token), List.of(
                airfieldJson(key, "Metadata Backup Field", 11.5, -12.5,
                        ",\"elevationMeters\":8.5,\"types\":[\"HELIPAD\"],"
                                + "\"websiteUrl\":\"https://example.test/null-clear\",\"madbId\":\"AT4238\""),
                airfieldJson(key + "-new", "New Backup Field", 1.0, 2.0, null)));
        String metadataBeforeNullTypeClearPreview = preview(metadataBeforeNullTypeClear, token)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        importFile(metadataBeforeNullTypeClear, token,
                MAPPER.readTree(metadataBeforeNullTypeClearPreview).path("previewToken").asText())
                .andExpect(status().isOk());
        assertAirfieldMetadataExport(token, key, 8.5, Set.of("HELIPAD"),
                "https://example.test/null-clear", "AT4238");

        String typesNullClear = backupWithAirfields(export(token), List.of(
                airfieldJson(key, "Metadata Backup Field", 11.5, -12.5,
                        ",\"elevationMeters\":null,\"types\":null,\"websiteUrl\":null,\"madbId\":null"),
                airfieldJson(key + "-new", "New Backup Field", 1.0, 2.0, null)));
        String typesNullClearPreview = preview(typesNullClear, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        importFile(typesNullClear, token,
                MAPPER.readTree(typesNullClearPreview).path("previewToken").asText())
                .andExpect(status().isOk());
        assertTrue(airfieldByKey(key).getTypes().isEmpty());
        assertAirfieldMetadataExport(token, key, null, Set.of(), null, null);

        String malformed = backupWithAirfields(export(token), List.of(
                airfieldJson(key, "Should Not Persist", 11.5, -12.5, ",\"websiteUrl\":\"javascript:alert(1)\""),
                airfieldJson(key + "-new", "New Backup Field", 1.0, 2.0, null)));
        preview(malformed, token).andExpect(status().isBadRequest());
        assertEquals("Metadata Backup Field", airfieldByKey(key).getName());
        JsonNode stateBeforeInvalidMadbPreviews = exportedSnapshot(token);
        long auditsBeforeInvalidMadbPreviews = audits.count();
        for (String invalidMadb : List.of("arbitrary text", ".", "..")) {
            String malformedMadb = backupWithAirfields(export(token), List.of(
                    airfieldJson(key, "Should Not Persist", 11.5, -12.5,
                            ",\"madbId\":\"" + invalidMadb + "\""),
                    airfieldJson(key + "-new", "New Backup Field", 1.0, 2.0, null)));
            preview(malformedMadb, token).andExpect(status().isBadRequest());
            assertEquals(stateBeforeInvalidMadbPreviews, exportedSnapshot(token),
                    "Invalid MADB preview must not write any backup data.");
            assertEquals(auditsBeforeInvalidMadbPreviews, audits.count(),
                    "Invalid MADB preview must not write an audit entry.");
        }

        String validCommitInput = export(token);
        String validCommitPreview = preview(validCommitInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String malformedCommitInput = backupWithAirfields(validCommitInput, List.of(
                airfieldJson(key, "Metadata Backup Field", 11.5, -12.5,
                        ",\"madbId\":\"..\"")));
        JsonNode stateBeforeMalformedCommit = exportedSnapshot(token);
        long auditsBeforeMalformedCommit = audits.count();
        importFile(malformedCommitInput, token,
                MAPPER.readTree(validCommitPreview).path("previewToken").asText())
                .andExpect(status().isBadRequest());
        assertEquals(stateBeforeMalformedCommit, exportedSnapshot(token),
                "modified invalid MADB input cannot partially commit against a valid preview");
        assertEquals(auditsBeforeMalformedCommit, audits.count(),
                "modified invalid MADB input emits no import audit");

        String populatedReplace = backupWithAirfields(export(token), List.of(
                airfieldJson(key, "Metadata Backup Field", 11.5, -12.5,
                        ",\"elevationMeters\":-61.5,\"types\":[\"SLOPE_SOARING\",\"HELIPAD\"],"
                                + "\"websiteUrl\":\"https://example.test/replace\","
                                + "\"madbId\":\"4238\"")));
        String populatedReplacePreview = replacePreview(populatedReplace, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        replaceImport(populatedReplace, token,
                MAPPER.readTree(populatedReplacePreview).path("previewToken").asText(), true)
                .andExpect(status().isOk());
        token = login("snapshot-admin", PASSWORD);
        Airfield populatedReplaced = airfieldByKey(key);
        assertEquals(key, populatedReplaced.getTransferKey());
        assertEquals(-61.5, populatedReplaced.getElevationMeters());
        assertEquals(Set.of(AirfieldType.SLOPE_SOARING, AirfieldType.HELIPAD), populatedReplaced.getTypes());
        assertEquals("https://example.test/replace", populatedReplaced.getWebsiteUrl());
        assertEquals("4238", populatedReplaced.getMadbId());
        assertAirfieldMetadataExport(token, key, -61.5,
                Set.of("SLOPE_SOARING", "HELIPAD"), "https://example.test/replace", "4238");

        for (String madbId : List.of("AT4238", "DE4238", "4238", "https://ma-db.com/airfield/4238")) {
            String formReplace = backupWithAirfields(export(token), List.of(
                    airfieldJson(key, "Metadata Backup Field", 11.5, -12.5,
                            ",\"elevationMeters\":-61.5,\"types\":[\"SLOPE_SOARING\",\"HELIPAD\"],"
                                    + "\"websiteUrl\":\"https://example.test/replace\",\"madbId\":\" "
                                    + madbId + " \"")));
            String formReplacePreview = replacePreview(formReplace, token).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            replaceImport(formReplace, token,
                    MAPPER.readTree(formReplacePreview).path("previewToken").asText(), true)
                    .andExpect(status().isOk());
            token = login("snapshot-admin", PASSWORD);
            assertEquals(madbId, airfieldByKey(key).getMadbId());
            assertAirfieldMetadataExport(token, key, -61.5,
                    Set.of("SLOPE_SOARING", "HELIPAD"), "https://example.test/replace", madbId);
        }

        String replaceOmitted = omitAirfieldMetadata(export(token));
        String replacePreview = replacePreview(replaceOmitted, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        replaceImport(replaceOmitted, token, MAPPER.readTree(replacePreview).path("previewToken").asText(), true)
                .andExpect(status().isOk());
        token = login("snapshot-admin", PASSWORD);
        Airfield replaced = airfieldByKey(key);
        assertEquals(key, replaced.getTransferKey());
        assertEquals(null, replaced.getElevationMeters());
        assertTrue(replaced.getTypes().isEmpty());
        assertEquals(null, replaced.getWebsiteUrl());
        assertEquals(null, replaced.getMadbId());
        assertAirfieldMetadataExport(token, key, null, Set.of(), null, null);

        for (String typesValue : List.of("null", "[]")) {
            String populatedBeforeClear = backupWithAirfields(export(token), List.of(
                    airfieldJson(key, "Metadata Backup Field", 11.5, -12.5,
                            ",\"elevationMeters\":12.5,\"types\":[\"INDOOR\",\"OTHER\"],"
                                    + "\"websiteUrl\":\"https://example.test/populated\","
                                    + "\"madbId\":\"DE4238\"")));
            String populatePreview = replacePreview(populatedBeforeClear, token).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            replaceImport(populatedBeforeClear, token,
                    MAPPER.readTree(populatePreview).path("previewToken").asText(), true)
                    .andExpect(status().isOk());
            token = login("snapshot-admin", PASSWORD);
            assertAirfieldMetadataExport(token, key, 12.5,
                    Set.of("INDOOR", "OTHER"), "https://example.test/populated", "DE4238");

            String replaceClear = backupWithAirfields(export(token), List.of(
                    airfieldJson(key, "Metadata Backup Field", 11.5, -12.5,
                            ",\"elevationMeters\":null,\"types\":" + typesValue
                                    + ",\"websiteUrl\":null,\"madbId\":null")));
            String replaceClearPreview = replacePreview(replaceClear, token).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            replaceImport(replaceClear, token,
                    MAPPER.readTree(replaceClearPreview).path("previewToken").asText(), true)
                    .andExpect(status().isOk());
            token = login("snapshot-admin", PASSWORD);
            assertAirfieldMetadataExport(token, key, null, Set.of(), null, null);
        }

        String stale = export(token);
        String stalePreview = preview(stale, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Airfield staleTarget = airfieldByKey(key);
        staleTarget.update(staleTarget.getName(), staleTarget.getLatitude(), staleTarget.getLongitude(),
                new AirfieldMetadata.Values(
                        40.0, Set.of(AirfieldType.HELIPAD), "https://example.test/stale", "4240"));
        airfields.saveAndFlush(staleTarget);
        importFile(stale, token, MAPPER.readTree(stalePreview).path("previewToken").asText())
                .andExpect(status().isConflict());
        assertEquals(40.0, airfieldByKey(key).getElevationMeters());
    }

    @Test
    void modelMetadataBackupMergeReplaceAndValidationUsePublicEndpoints() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        Pilot pilot = pilots.saveAndFlush(new Pilot("Model metadata backup pilot", null, null));
        String pilotKey = pilot.getTransferKey();
        AircraftModel model = new AircraftModel(pilot, "Model metadata backup", LocalDate.of(2024, 2, 3),
                ModelStatus.READY, ModelType.PLANE);
        model.setMetadata(new ModelMetadata.Values(1500, 900, new BigDecimal("1234.5678"),
                "Backup maker", "https://example.test/models/backup", "First line\nSecond line"));
        model = models.saveAndFlush(model);
        String key = model.getTransferKey();
        long modelId = model.getId();
        byte[] imageBytes = normalizedTestImage(0x557799);
        ModelImage image = new ModelImage(model, imageBytes);
        image.setTransferKey("image-" + key);
        images.saveAndFlush(image);
        AircraftModel empty = new AircraftModel(pilot, "Model metadata empty", null,
                ModelStatus.BUILDING, ModelType.OTHER);
        empty = models.saveAndFlush(empty);
        String emptyKey = empty.getTransferKey();
        List<String> metadataFields = List.of("wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                "sourceUrl", "notes");

        String originalJson = export(token);
        JsonNode original = EXACT_MAPPER.readTree(originalJson);
        JsonNode originalExact = EXACT_MAPPER.readTree(originalJson);
        JsonNode exported = findModel(originalExact, key);
        for (String field : metadataFields) {
            assertTrue(exported.has(field), "Exported model must include " + field);
        }
        assertEquals(1500, exported.get("wingspanMm").intValue());
        assertEquals(900, exported.get("lengthMm").intValue());
        assertEquals(new BigDecimal("1234.5678"), exported.get("weightGrams").decimalValue());
        assertEquals("Backup maker", exported.get("manufacturer").asText());
        assertEquals("https://example.test/models/backup", exported.get("sourceUrl").asText());
        assertEquals("First line\nSecond line", exported.get("notes").asText());
        JsonNode exportedEmpty = findModel(originalExact, emptyKey);
        for (String field : metadataFields) {
            assertTrue(exportedEmpty.has(field), "Exported model must include " + field);
            assertTrue(exportedEmpty.get(field).isNull(), "Unset model metadata must be explicit null: " + field);
        }

        ObjectNode scaleOnly = (ObjectNode) original.deepCopy();
        ((ObjectNode) findModel(scaleOnly, key)).put("weightGrams", new BigDecimal("1234.56780"));
        String scaleInput = MAPPER.writeValueAsString(scaleOnly);
        assertEquals(5, findModel(EXACT_MAPPER.readTree(scaleInput), key).get("weightGrams").decimalValue()
                .scale(), "incoming weight must differ only by decimal scale");
        long versionBeforeScale = models.findById(modelId).orElseThrow().getVersion();
        long auditsBeforeScale = audits.count();
        JsonNode scalePreview = MAPPER.readTree(preview(scaleInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode scaleCounts = scalePreview.path("collections").path("models");
        assertEquals(0, scaleCounts.path("create").intValue());
        assertEquals(0, scaleCounts.path("update").intValue());
        assertEquals(original.path("models").size(), scaleCounts.path("noOp").intValue());
        JsonNode scaleImport = MAPPER.readTree(importFile(scaleInput, token,
                scalePreview.path("previewToken").asText()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(0, scaleImport.path("collections").path("models").path("update").intValue());
        assertEquals(versionBeforeScale, models.findById(modelId).orElseThrow().getVersion());
        assertEquals(auditsBeforeScale, audits.count());
        assertEquals(exported, findModel(EXACT_MAPPER.readTree(export(token)), key));
        assertEquals(new BigDecimal("1234.5678"), modelByKey(key).getWeightGrams(),
                "stored decimal scale must be preserved");

        String legacyInput = omitModelMetadata(originalJson);
        JsonNode legacyPreview = MAPPER.readTree(preview(legacyInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode legacyCounts = legacyPreview.path("collections").path("models");
        assertEquals(0, legacyCounts.path("create").intValue());
        assertEquals(0, legacyCounts.path("update").intValue());
        assertEquals(original.path("models").size(), legacyCounts.path("noOp").intValue());
        importFile(legacyInput, token, legacyPreview.path("previewToken").asText())
                .andExpect(status().isOk());
        assertEquals(exported, findModel(EXACT_MAPPER.readTree(export(token)), key),
                "omitted older version-1 model fields preserve matched Merge values");
        assertExportedModelMetadata(token, key, 1500, 900, new BigDecimal("1234.5678"), "Backup maker",
                "https://example.test/models/backup", "First line\nSecond line");

        ObjectNode unmatched = (ObjectNode) EXACT_MAPPER.readTree(legacyInput);
        ObjectNode unmatchedRecord = ((ObjectNode) findModel(unmatched, key)).deepCopy();
        String unmatchedKey = key + "-unmatched";
        unmatchedRecord.put("key", unmatchedKey);
        unmatchedRecord.put("name", "Unmatched old model");
        ((com.fasterxml.jackson.databind.node.ArrayNode) unmatched.path("models")).add(unmatchedRecord);
        String unmatchedInput = MAPPER.writeValueAsString(unmatched);
        JsonNode unmatchedPreview = MAPPER.readTree(preview(unmatchedInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode unmatchedCounts = unmatchedPreview.path("collections").path("models");
        assertEquals(1, unmatchedCounts.path("create").intValue());
        assertEquals(0, unmatchedCounts.path("update").intValue());
        assertEquals(original.path("models").size(), unmatchedCounts.path("noOp").intValue());
        importFile(unmatchedInput, token, unmatchedPreview.path("previewToken").asText())
                .andExpect(status().isOk());
        JsonNode unmatchedExported = findModel(EXACT_MAPPER.readTree(export(token)), unmatchedKey);
        for (String field : metadataFields) {
            assertTrue(unmatchedExported.has(field), "Exported model must include " + field);
            assertTrue(unmatchedExported.get(field).isNull(),
                    "Unmatched Merge model with omitted metadata must default to null: " + field);
        }

        ObjectNode clear = (ObjectNode) original.deepCopy();
        ObjectNode clearModel = (ObjectNode) findModel(clear, key);
        for (String field : metadataFields) {
            clearModel.putNull(field);
        }
        String clearInput = MAPPER.writeValueAsString(clear);
        JsonNode clearPreview = MAPPER.readTree(preview(clearInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(1, clearPreview.path("collections").path("models").path("update").intValue());
        importFile(clearInput, token, clearPreview.path("previewToken").asText()).andExpect(status().isOk());
        assertExportedModelMetadata(token, key, null, null, null, null, null, null);
        assertStoredModelMetadata(key, null, null, null, null, null, null);

        JsonNode restorePreview = MAPPER.readTree(preview(originalJson, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(1, restorePreview.path("collections").path("models").path("update").intValue());
        importFile(originalJson, token, restorePreview.path("previewToken").asText()).andExpect(status().isOk());
        assertExportedModelMetadata(token, key, 1500, 900, new BigDecimal("1234.5678"), "Backup maker",
                "https://example.test/models/backup", "First line\nSecond line");

        ObjectNode blank = (ObjectNode) original.deepCopy();
        ObjectNode blankModel = (ObjectNode) findModel(blank, key);
        blankModel.put("manufacturer", "   ");
        blankModel.put("sourceUrl", " \t ");
        blankModel.put("notes", "\n  ");
        String blankInput = MAPPER.writeValueAsString(blank);
        JsonNode blankPreview = MAPPER.readTree(preview(blankInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(1, blankPreview.path("collections").path("models").path("update").intValue());
        importFile(blankInput, token, blankPreview.path("previewToken").asText()).andExpect(status().isOk());
        assertExportedModelMetadata(token, key, 1500, 900, new BigDecimal("1234.5678"), null, null, null);

        JsonNode blankRestorePreview = MAPPER.readTree(preview(originalJson, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(originalJson, token, blankRestorePreview.path("previewToken").asText())
                .andExpect(status().isOk());
        assertExportedModelMetadata(token, key, 1500, 900, new BigDecimal("1234.5678"), "Backup maker",
                "https://example.test/models/backup", "First line\nSecond line");

        ObjectNode trimmed = (ObjectNode) original.deepCopy();
        ObjectNode trimmedModel = (ObjectNode) findModel(trimmed, key);
        trimmedModel.put("wingspanMm", 2147483647);
        trimmedModel.put("lengthMm", 1);
        trimmedModel.put("weightGrams", new BigDecimal("0.0000001"));
        trimmedModel.put("manufacturer", "  Trimmed maker  ");
        trimmedModel.put("sourceUrl", "  https://example.test/Trimmed/Path?q=1  ");
        trimmedModel.put("notes", "  First line\nSecond line  ");
        String trimmedInput = MAPPER.writeValueAsString(trimmed);
        JsonNode trimmedPreview = MAPPER.readTree(preview(trimmedInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(1, trimmedPreview.path("collections").path("models").path("update").intValue());
        importFile(trimmedInput, token, trimmedPreview.path("previewToken").asText()).andExpect(status().isOk());
        assertExportedModelMetadata(token, key, 2147483647, 1, new BigDecimal("0.0000001"), "Trimmed maker",
                "https://example.test/Trimmed/Path?q=1", "First line\nSecond line");
        assertStoredModelMetadata(key, 2147483647, 1, new BigDecimal("0.0000001"), "Trimmed maker",
                "https://example.test/Trimmed/Path?q=1", "First line\nSecond line");

        String trimmedExportJson = export(token);
        JsonNode trimmedExport = EXACT_MAPPER.readTree(trimmedExportJson);
        ObjectNode trimmedScale = (ObjectNode) EXACT_MAPPER.readTree(trimmedExportJson);
        ((ObjectNode) findModel(trimmedScale, key)).put("weightGrams", new BigDecimal("0.00000010"));
        String trimmedScaleInput = MAPPER.writeValueAsString(trimmedScale);
        BigDecimal trimmedScaleIncoming = findModel(EXACT_MAPPER.readTree(trimmedScaleInput), key)
                .get("weightGrams").decimalValue();
        assertEquals(0, new BigDecimal("0.0000001").compareTo(trimmedScaleIncoming));
        assertFalse(new BigDecimal("0.0000001").equals(trimmedScaleIncoming),
                "incoming weight must differ only by decimal scale");
        long versionBeforeTrimmedScale = models.findById(modelByKey(key).getId()).orElseThrow().getVersion();
        long auditsBeforeTrimmedScale = audits.count();
        JsonNode trimmedScalePreview = MAPPER.readTree(preview(trimmedScaleInput, token)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode trimmedScaleCounts = trimmedScalePreview.path("collections").path("models");
        assertEquals(0, trimmedScaleCounts.path("create").intValue());
        assertEquals(0, trimmedScaleCounts.path("update").intValue());
        assertEquals(trimmedExport.path("models").size(), trimmedScaleCounts.path("noOp").intValue());
        JsonNode trimmedScaleImport = MAPPER.readTree(importFile(trimmedScaleInput, token,
                trimmedScalePreview.path("previewToken").asText()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(0, trimmedScaleImport.path("collections").path("models").path("update").intValue());
        assertEquals(versionBeforeTrimmedScale, models.findById(modelByKey(key).getId()).orElseThrow().getVersion());
        assertEquals(auditsBeforeTrimmedScale, audits.count());
        assertEquals(new BigDecimal("0.0000001"), modelByKey(key).getWeightGrams());
        assertEquals(findModel(trimmedExport, key), findModel(EXACT_MAPPER.readTree(export(token)), key));

        String unchangedJson = export(token);
        JsonNode unchangedExact = EXACT_MAPPER.readTree(unchangedJson);
        long auditsBeforeRepeated = audits.count();
        JsonNode repeatedPreview = MAPPER.readTree(preview(unchangedJson, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode repeatedCounts = repeatedPreview.path("collections").path("models");
        assertEquals(0, repeatedCounts.path("create").intValue());
        assertEquals(0, repeatedCounts.path("update").intValue());
        assertEquals(unchangedExact.path("models").size(), repeatedCounts.path("noOp").intValue());
        JsonNode repeatedImport = MAPPER.readTree(importFile(unchangedJson, token,
                repeatedPreview.path("previewToken").asText()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(0, repeatedImport.path("collections").path("models").path("create").intValue());
        assertEquals(0, repeatedImport.path("collections").path("models").path("update").intValue());
        assertEquals(auditsBeforeRepeated, audits.count());
        JsonNode secondRepeatedPreview = MAPPER.readTree(preview(unchangedJson, token)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode secondRepeatedCounts = secondRepeatedPreview.path("collections").path("models");
        assertEquals(0, secondRepeatedCounts.path("create").intValue());
        assertEquals(0, secondRepeatedCounts.path("update").intValue());
        assertEquals(unchangedExact.path("models").size(), secondRepeatedCounts.path("noOp").intValue());
        assertEquals(unchangedExact, EXACT_MAPPER.readTree(export(token)));

        String replaceOmittedInput = omitModelMetadata(export(token));
        String replaceOmittedToken = MAPPER.readTree(replacePreview(replaceOmittedInput, token)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("previewToken").asText();
        replaceImport(replaceOmittedInput, token, replaceOmittedToken, true).andExpect(status().isOk());
        token = login("snapshot-admin", PASSWORD);
        JsonNode replacedOmitted = EXACT_MAPPER.readTree(export(token));
        for (JsonNode record : replacedOmitted.path("models")) {
            for (String field : metadataFields) {
                assertTrue(record.has(field), "Replaced model must include " + field);
                assertTrue(record.get(field).isNull(),
                        "Replace with omitted model metadata must store null: " + field);
            }
        }
        assertStoredModelMetadata(key, null, null, null, null, null, null);

        ObjectNode populatedReplace = (ObjectNode) EXACT_MAPPER.readTree(export(token));
        ObjectNode replaceModel = (ObjectNode) findModel(populatedReplace, key);
        replaceModel.put("wingspanMm", 321);
        replaceModel.put("lengthMm", 123);
        replaceModel.put("weightGrams", new BigDecimal("12.3400"));
        replaceModel.put("manufacturer", "  Replace maker  ");
        replaceModel.put("sourceUrl", "  https://example.test/Replace/Path  ");
        replaceModel.put("notes", "  Replace notes  ");
        String populatedReplaceInput = MAPPER.writeValueAsString(populatedReplace);
        String populatedReplaceToken = MAPPER.readTree(replacePreview(populatedReplaceInput, token)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("previewToken").asText();
        replaceImport(populatedReplaceInput, token, populatedReplaceToken, true).andExpect(status().isOk());
        token = login("snapshot-admin", PASSWORD);
        assertExportedModelMetadata(token, key, 321, 123, new BigDecimal("12.3400"), "Replace maker",
                "https://example.test/Replace/Path", "Replace notes");
        assertStoredModelMetadata(key, 321, 123, new BigDecimal("12.3400"), "Replace maker",
                "https://example.test/Replace/Path", "Replace notes");

        ObjectNode clearReplace = (ObjectNode) EXACT_MAPPER.readTree(export(token));
        ObjectNode clearReplaceModel = (ObjectNode) findModel(clearReplace, key);
        clearReplaceModel.putNull("wingspanMm");
        clearReplaceModel.putNull("lengthMm");
        clearReplaceModel.putNull("weightGrams");
        clearReplaceModel.put("manufacturer", "   ");
        clearReplaceModel.put("sourceUrl", " \t ");
        clearReplaceModel.put("notes", " \n ");
        String clearReplaceInput = MAPPER.writeValueAsString(clearReplace);
        String clearReplaceToken = MAPPER.readTree(replacePreview(clearReplaceInput, token)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("previewToken").asText();
        replaceImport(clearReplaceInput, token, clearReplaceToken, true).andExpect(status().isOk());
        token = login("snapshot-admin", PASSWORD);
        assertExportedModelMetadata(token, key, null, null, null, null, null, null);
        assertStoredModelMetadata(key, null, null, null, null, null, null);
        assertEquals(List.of(pilotKey),
                textValues(findModel(EXACT_MAPPER.readTree(export(token)), key).path("pilotKeys")));
        assertTrue(images.findAll().stream().anyMatch(row -> ("image-" + key).equals(row.getTransferKey())),
                "Replace keeps the model image relationship");
    }

    @Test
    void retiredModelStatusBackupMergeReplaceRoundTripsAllStatuses() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        Pilot pilot = pilots.saveAndFlush(new Pilot("Retired model backup pilot", null, null));
        String readyKey = saveBackupModel(pilot, "Backup ready model", ModelStatus.READY).getTransferKey();
        String readyToRetireKey = saveBackupModel(pilot, "Backup ready to retire", ModelStatus.READY)
                .getTransferKey();
        String buildingKey = saveBackupModel(pilot, "Backup building model", ModelStatus.BUILDING)
                .getTransferKey();
        String maintenanceKey = saveBackupModel(pilot, "Backup maintenance model", ModelStatus.MAINTENANCE_NEEDED)
                .getTransferKey();
        String crashedKey = saveBackupModel(pilot, "Backup crashed model", ModelStatus.CRASHED).getTransferKey();
        String retiredKey = saveBackupModel(pilot, "Backup retired model", ModelStatus.RETIRED).getTransferKey();
        Set<String> allStatuses = Set.of("BUILDING", "READY", "MAINTENANCE_NEEDED", "CRASHED", "RETIRED");

        String originalJson = export(token);
        JsonNode original = EXACT_MAPPER.readTree(originalJson);
        assertEquals(1, original.path("formatVersion").intValue());
        assertBackupModelFieldSets(original);
        assertEquals("READY", findModel(original, readyKey).path("status").asText());
        assertEquals("READY", findModel(original, readyToRetireKey).path("status").asText());
        assertEquals("BUILDING", findModel(original, buildingKey).path("status").asText());
        assertEquals("MAINTENANCE_NEEDED", findModel(original, maintenanceKey).path("status").asText());
        assertEquals("CRASHED", findModel(original, crashedKey).path("status").asText());
        assertEquals("RETIRED", findModel(original, retiredKey).path("status").asText());

        JsonNode unchangedPreview = MAPPER.readTree(preview(originalJson, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode unchangedCounts = unchangedPreview.path("collections").path("models");
        assertEquals(0, unchangedCounts.path("create").intValue());
        assertEquals(0, unchangedCounts.path("update").intValue());
        assertEquals(original.path("models").size(), unchangedCounts.path("noOp").intValue());
        JsonNode unchangedImport = MAPPER.readTree(importFile(originalJson, token,
                unchangedPreview.path("previewToken").asText()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(0, unchangedImport.path("collections").path("models").path("create").intValue());
        assertEquals(0, unchangedImport.path("collections").path("models").path("update").intValue());
        JsonNode afterUnchanged = EXACT_MAPPER.readTree(export(token));
        assertEquals(1, afterUnchanged.path("formatVersion").intValue());
        assertBackupModelFieldSets(afterUnchanged);
        assertEquals("RETIRED", findModel(afterUnchanged, retiredKey).path("status").asText());
        assertEquals("READY", findModel(afterUnchanged, readyKey).path("status").asText());
        assertEquals("BUILDING", findModel(afterUnchanged, buildingKey).path("status").asText());
        assertEquals("MAINTENANCE_NEEDED", findModel(afterUnchanged, maintenanceKey).path("status").asText());
        assertEquals("CRASHED", findModel(afterUnchanged, crashedKey).path("status").asText());

        ObjectNode createIncoming = (ObjectNode) EXACT_MAPPER.readTree(export(token));
        ObjectNode newRetired = ((ObjectNode) findModel(createIncoming, readyKey)).deepCopy();
        String newRetiredKey = "retired-merge-" + UUID.randomUUID();
        newRetired.put("key", newRetiredKey);
        newRetired.put("name", "Merged retired model");
        newRetired.put("status", "RETIRED");
        createIncoming.withArray("models").add(newRetired);
        String createInput = MAPPER.writeValueAsString(createIncoming);
        JsonNode createPreview = MAPPER.readTree(preview(createInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(1, createPreview.path("collections").path("models").path("create").intValue());
        assertEquals(0, createPreview.path("collections").path("models").path("update").intValue());
        importFile(createInput, token, createPreview.path("previewToken").asText())
                .andExpect(status().isOk());
        JsonNode afterCreate = EXACT_MAPPER.readTree(export(token));
        assertEquals("RETIRED", findModel(afterCreate, newRetiredKey).path("status").asText());
        assertEquals(ModelStatus.RETIRED, modelByKey(newRetiredKey).getStatus());
        assertEquals(1, afterCreate.path("formatVersion").intValue());
        assertBackupModelFieldSets(afterCreate);

        ObjectNode updateIncoming = (ObjectNode) EXACT_MAPPER.readTree(export(token));
        ((ObjectNode) findModel(updateIncoming, readyToRetireKey)).put("status", "RETIRED");
        String updateInput = MAPPER.writeValueAsString(updateIncoming);
        JsonNode updatePreview = MAPPER.readTree(preview(updateInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode updateCounts = updatePreview.path("collections").path("models");
        assertEquals(0, updateCounts.path("create").intValue());
        assertEquals(1, updateCounts.path("update").intValue());
        importFile(updateInput, token, updatePreview.path("previewToken").asText())
                .andExpect(status().isOk());
        JsonNode afterUpdate = EXACT_MAPPER.readTree(export(token));
        assertEquals("RETIRED", findModel(afterUpdate, readyToRetireKey).path("status").asText());
        assertEquals(ModelStatus.RETIRED, modelByKey(readyToRetireKey).getStatus());
        assertTrue(modelStatuses(afterUpdate).containsAll(allStatuses));

        String replaceSnapshot = export(token);
        long retiredId = modelByKey(retiredKey).getId();
        mockMvc.perform(patch("/api/models/{id}/status", retiredId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("READY"));
        assertEquals(ModelStatus.READY, modelByKey(retiredKey).getStatus());
        String replaceToken = MAPPER.readTree(replacePreview(replaceSnapshot, token)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("previewToken").asText();
        replaceImport(replaceSnapshot, token, replaceToken, true).andExpect(status().isOk());
        token = login("snapshot-admin", PASSWORD);
        JsonNode afterReplace = EXACT_MAPPER.readTree(export(token));
        assertEquals(1, afterReplace.path("formatVersion").intValue());
        assertBackupModelFieldSets(afterReplace);
        assertEquals("READY", findModel(afterReplace, readyKey).path("status").asText());
        assertEquals("RETIRED", findModel(afterReplace, readyToRetireKey).path("status").asText());
        assertEquals("BUILDING", findModel(afterReplace, buildingKey).path("status").asText());
        assertEquals("MAINTENANCE_NEEDED", findModel(afterReplace, maintenanceKey).path("status").asText());
        assertEquals("CRASHED", findModel(afterReplace, crashedKey).path("status").asText());
        assertEquals("RETIRED", findModel(afterReplace, retiredKey).path("status").asText());
        assertEquals("RETIRED", findModel(afterReplace, newRetiredKey).path("status").asText());
        assertEquals(ModelStatus.RETIRED, modelByKey(retiredKey).getStatus());
        assertTrue(modelStatuses(afterReplace).containsAll(allStatuses));
    }

    @Test
    void modelMetadataBackupInvalidValuesRejectedAtomically() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        Pilot pilot = pilots.saveAndFlush(new Pilot("Invalid model metadata pilot", null, null));
        String pilotKey = pilot.getTransferKey();
        AircraftModel model = new AircraftModel(pilot, "Invalid model metadata", LocalDate.of(2024, 2, 3),
                ModelStatus.READY, ModelType.PLANE);
        model.setMetadata(new ModelMetadata.Values(1500, 900, new BigDecimal("1234.5678"),
                "Valid maker", "https://example.test/models/valid", "Valid notes"));
        model = models.saveAndFlush(model);
        String key = model.getTransferKey();
        long modelId = model.getId();
        byte[] imageBytes = normalizedTestImage(0x6688aa);
        ModelImage image = new ModelImage(model, imageBytes);
        image.setTransferKey("image-" + key);
        images.saveAndFlush(image);
        String imageKey = image.getTransferKey();
        JsonNode stateBefore = EXACT_MAPPER.readTree(export(token));
        long auditsBefore = audits.count();
        long versionBefore = models.findById(modelId).orElseThrow().getVersion();
        String previewToken = MAPPER.readTree(preview(export(token), token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("previewToken").asText();

        record InvalidValue(String label, String field, String jsonValue) {
        }
        List<InvalidValue> invalidValues = new ArrayList<>();
        invalidValues.add(new InvalidValue("wingspan string type", "wingspanMm", "\"1500\""));
        invalidValues.add(new InvalidValue("length fractional type", "lengthMm", "1.5"));
        invalidValues.add(new InvalidValue("weight string type", "weightGrams", "\"1234.5\""));
        invalidValues.add(new InvalidValue("manufacturer number type", "manufacturer", "42"));
        invalidValues.add(new InvalidValue("sourceUrl array type", "sourceUrl", "[\"https://example.test/\"]"));
        invalidValues.add(new InvalidValue("notes boolean type", "notes", "true"));
        invalidValues.add(new InvalidValue("wingspan zero", "wingspanMm", "0"));
        invalidValues.add(new InvalidValue("wingspan negative", "wingspanMm", "-1"));
        invalidValues.add(new InvalidValue("wingspan out of range", "wingspanMm", "2147483648"));
        invalidValues.add(new InvalidValue("length zero", "lengthMm", "0"));
        invalidValues.add(new InvalidValue("length negative", "lengthMm", "-7"));
        invalidValues.add(new InvalidValue("length out of range", "lengthMm", "2147483648"));
        invalidValues.add(new InvalidValue("weight zero", "weightGrams", "0"));
        invalidValues.add(new InvalidValue("weight negative", "weightGrams", "-0.0001"));
        invalidValues.add(new InvalidValue("IPv4 source URL", "sourceUrl",
                MAPPER.writeValueAsString("https://192.168.10.1/model")));
        invalidValues.add(new InvalidValue("IPv6 source URL", "sourceUrl",
                MAPPER.writeValueAsString("https://[::1]/model")));
        invalidValues.add(new InvalidValue("bracketed source URL", "sourceUrl",
                MAPPER.writeValueAsString("https://[2001:db8::1]/model")));
        invalidValues.add(new InvalidValue("all-digit source URL", "sourceUrl",
                MAPPER.writeValueAsString("https://1234/model")));
        invalidValues.add(new InvalidValue("credential source URL", "sourceUrl",
                MAPPER.writeValueAsString("https://user:secret@example.test/model")));
        invalidValues.add(new InvalidValue("relative source URL", "sourceUrl",
                MAPPER.writeValueAsString("/relative/path")));
        invalidValues.add(new InvalidValue("non-HTTP source URL", "sourceUrl",
                MAPPER.writeValueAsString("ftp://example.test/model")));
        invalidValues.add(new InvalidValue("oversized manufacturer", "manufacturer",
                MAPPER.writeValueAsString("  " + "m".repeat(121) + "  ")));
        invalidValues.add(new InvalidValue("oversized notes", "notes",
                MAPPER.writeValueAsString("n".repeat(2001))));
        invalidValues.add(new InvalidValue("oversized source URL", "sourceUrl",
                MAPPER.writeValueAsString("https://example.test/" + "a".repeat(2050))));

        for (InvalidValue invalidValue : invalidValues) {
            ObjectNode invalid = (ObjectNode) stateBefore.deepCopy();
            ((ObjectNode) findModel(invalid, key)).set(invalidValue.field(),
                    MAPPER.readTree(invalidValue.jsonValue()));
            String input = MAPPER.writeValueAsString(invalid);
            preview(input, token).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
            replacePreview(input, token).andExpect(status().isBadRequest());
            importFile(input, token, previewToken).andExpect(status().isBadRequest());
            assertEquals(stateBefore, EXACT_MAPPER.readTree(export(token)),
                    "Invalid model metadata must not change data, images, or relationships: "
                            + invalidValue.label());
            assertEquals(auditsBefore, audits.count(),
                    "Invalid model metadata must not write audit history: " + invalidValue.label());
        }

        AircraftModel persisted = models.findWithPilotsById(modelId).orElseThrow();
        assertEquals(versionBefore, persisted.getVersion());
        assertEquals(1500, persisted.getWingspanMm());
        assertEquals(900, persisted.getLengthMm());
        assertEquals(new BigDecimal("1234.5678"), persisted.getWeightGrams());
        assertEquals("Valid maker", persisted.getManufacturer());
        assertEquals("https://example.test/models/valid", persisted.getSourceUrl());
        assertEquals("Valid notes", persisted.getNotes());
        assertEquals(Set.of(pilotKey), persisted.getPilots().stream().map(Pilot::getTransferKey)
                .collect(java.util.stream.Collectors.toSet()));
        assertEquals(1, images.findAll().stream()
                .filter(row -> imageKey.equals(row.getTransferKey())).count());
        assertTrue(Arrays.equals(imageBytes, images.findByModelId(modelId).orElseThrow().getContent()));
    }

    private String export(String token) throws Exception {
        return mockMvc.perform(get("/api/data-transfers/backup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private Airfield airfieldByKey(String key) {
        return airfields.findAll().stream().filter(field -> key.equals(field.getTransferKey()))
                .findFirst().orElseThrow();
    }

    private JsonNode findAirfield(JsonNode document, String key) {
        for (JsonNode field : document.path("airfields")) {
            if (key.equals(field.path("key").asText())) {
                return field;
            }
        }
        throw new AssertionError("Backup airfield is absent: " + key);
    }

    private JsonNode findFlight(JsonNode document, String key) {
        for (JsonNode flight : document.path("flights")) {
            if (key.equals(flight.path("key").asText())) {
                return flight;
            }
        }
        throw new AssertionError("Backup flight is absent: " + key);
    }

    private Flight flightByKey(String key) {
        return flights.findAll().stream().filter(flight -> key.equals(flight.getTransferKey()))
                .findFirst().orElseThrow();
    }

    private void assertAirfieldPrivacy(String token, String key, String expectedOwnerKey, String expectedVisibility)
            throws Exception {
        Airfield field = airfieldByKey(key);
        assertEquals(key, field.getTransferKey());
        assertEquals(expectedVisibility, field.getVisibility().name());
        JsonNode persistedRecord = findAirfield(MAPPER.readTree(export(token)), key);
        assertTrue(persistedRecord.has("ownerPilotKey"));
        if (expectedOwnerKey == null) {
            assertTrue(persistedRecord.path("ownerPilotKey").isNull());
        } else {
            assertEquals(expectedOwnerKey, persistedRecord.path("ownerPilotKey").asText());
        }
    }

    private void assertShareSet(String token, String key, Set<String> expectedKeys) throws Exception {
        JsonNode record = findAirfield(MAPPER.readTree(export(token)), key);
        Set<String> actual = new HashSet<>();
        record.path("sharedPilotKeys").forEach(value -> actual.add(value.asText()));
        assertEquals(expectedKeys, actual);
    }

    private void assertFlightAirfield(String flightKey, String expectedAirfieldKey) {
        Flight flight = flightByKey(flightKey);
        Flight restored = flights.findWithAssociationsById(flight.getId()).orElseThrow();
        assertEquals(flightKey, restored.getTransferKey());
        assertEquals(expectedAirfieldKey, restored.getAirfield().getTransferKey());
        assertEquals(airfieldByKey(expectedAirfieldKey).getId(), restored.getAirfield().getId());
    }

    private void assertAirfieldMetadataExport(
            String token,
            String key,
            Double expectedElevation,
            Set<String> expectedTypes,
            String expectedWebsite,
            String expectedMadbId) throws Exception {
        JsonNode record = findAirfield(MAPPER.readTree(export(token)), key);
        Set<String> recordProperties = new HashSet<>();
        record.fieldNames().forEachRemaining(recordProperties::add);
        assertEquals(Set.of(
                "key", "name", "latitude", "longitude", "elevationMeters", "types", "websiteUrl", "madbId",
                "ownerPilotKey", "visibility", "sharedPilotKeys", "aeroclub"),
                recordProperties, "The complete public airfield record is serialized.");
        assertEquals(key, record.path("key").textValue());
        assertTrue(record.has("ownerPilotKey"));
        assertTrue(record.path("ownerPilotKey").isNull());
        assertEquals("PUBLIC", record.path("visibility").textValue());
        assertTrue(record.path("sharedPilotKeys").isArray());

        assertTrue(record.has("elevationMeters"));
        if (expectedElevation == null) {
            assertTrue(record.get("elevationMeters").isNull());
        } else {
            assertTrue(record.get("elevationMeters").isNumber());
            assertEquals(expectedElevation.doubleValue(), record.get("elevationMeters").doubleValue());
        }

        assertTrue(record.has("types"));
        assertTrue(record.get("types").isArray());
        assertEquals(expectedTypes.size(), record.get("types").size());
        assertEquals(expectedTypes, fieldNamesAsSet(record.get("types")));

        assertTrue(record.has("websiteUrl"));
        if (expectedWebsite == null) {
            assertTrue(record.get("websiteUrl").isNull());
        } else {
            assertTrue(record.get("websiteUrl").isTextual());
            assertEquals(expectedWebsite, record.get("websiteUrl").textValue());
        }

        assertTrue(record.has("madbId"));
        if (expectedMadbId == null) {
            assertTrue(record.get("madbId").isNull());
        } else {
            assertTrue(record.get("madbId").isTextual());
            assertEquals(expectedMadbId, record.get("madbId").textValue());
        }
    }

    private Set<String> fieldNamesAsSet(JsonNode array) {
        Set<String> values = new HashSet<>();
        array.forEach(value -> values.add(value.asText()));
        return values;
    }

    private String airfieldJson(String key, String name, double latitude, double longitude, String metadata)
            throws Exception {
        String suffix = metadata == null ? "" : metadata;
        if (!suffix.isEmpty() && !suffix.startsWith(",")) {
            suffix = "," + suffix;
        }
        return "{\"key\":\"" + key + "\",\"name\":\"" + name + "\",\"latitude\":" + latitude
                + ",\"longitude\":" + longitude + suffix + "}";
    }

    private String backupWithAirfields(String document, List<String> records) throws Exception {
        ObjectNode root = (ObjectNode) MAPPER.readTree(document);
        var fields = MAPPER.createArrayNode();
        Set<String> replaceKeys = new HashSet<>();
        for (String record : records) {
            replaceKeys.add(MAPPER.readTree(record).path("key").asText());
        }
        for (JsonNode field : root.path("airfields")) {
            if (!replaceKeys.contains(field.path("key").asText())) {
                fields.add(field);
            }
        }
        for (int index = 0; index < records.size(); index++) {
            JsonNode field = MAPPER.readTree(records.get(index));
            fields.add(field);
        }
        root.set("airfields", fields);
        return MAPPER.writeValueAsString(root);
    }

    private String omitAirfieldMetadata(String document) throws Exception {
        ObjectNode root = (ObjectNode) MAPPER.readTree(document);
        var fields = MAPPER.createArrayNode();
        for (JsonNode item : root.path("airfields")) {
            ObjectNode field = ((ObjectNode) item).deepCopy();
            field.remove(List.of("elevationMeters", "types", "websiteUrl", "madbId"));
            fields.add(field);
        }
        root.set("airfields", fields);
        return MAPPER.writeValueAsString(root);
    }

    private String omitModelMetadata(String document) throws Exception {
        ObjectNode root = (ObjectNode) EXACT_MAPPER.readTree(document);
        var records = EXACT_MAPPER.createArrayNode();
        for (JsonNode item : root.path("models")) {
            ObjectNode model = ((ObjectNode) item).deepCopy();
            model.remove(List.of("wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes"));
            records.add(model);
        }
        root.set("models", records);
        return EXACT_MAPPER.writeValueAsString(root);
    }

    private void assertExportedModelMetadata(String token, String key, Integer wingspanMm, Integer lengthMm,
            BigDecimal weightGrams, String manufacturer, String sourceUrl, String notes) throws Exception {
        JsonNode model = findModel(EXACT_MAPPER.readTree(export(token)), key);
        for (String field : List.of("wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl",
                "notes")) {
            assertTrue(model.has(field), "Exported model must include " + field);
        }
        if (wingspanMm == null) {
            assertTrue(model.get("wingspanMm").isNull());
        } else {
            assertEquals(wingspanMm.intValue(), model.get("wingspanMm").intValue());
        }
        if (lengthMm == null) {
            assertTrue(model.get("lengthMm").isNull());
        } else {
            assertEquals(lengthMm.intValue(), model.get("lengthMm").intValue());
        }
        if (weightGrams == null) {
            assertTrue(model.get("weightGrams").isNull());
        } else {
            assertEquals(weightGrams, model.get("weightGrams").decimalValue());
        }
        assertNullableTextOrNull(model, "manufacturer", manufacturer);
        assertNullableTextOrNull(model, "sourceUrl", sourceUrl);
        assertNullableTextOrNull(model, "notes", notes);
    }

    private void assertNullableTextOrNull(JsonNode model, String field, String expected) {
        if (expected == null) {
            assertTrue(model.get(field).isNull(), field + " must be explicit null");
        } else {
            assertTrue(model.get(field).isTextual(), field + " must be a JSON string");
            assertEquals(expected, model.get(field).asText(), field);
        }
    }

    private void assertStoredModelMetadata(String key, Integer wingspanMm, Integer lengthMm,
            BigDecimal weightGrams, String manufacturer, String sourceUrl, String notes) {
        AircraftModel stored = modelByKey(key);
        assertEquals(wingspanMm, stored.getWingspanMm());
        assertEquals(lengthMm, stored.getLengthMm());
        assertEquals(weightGrams, stored.getWeightGrams());
        assertEquals(manufacturer, stored.getManufacturer());
        assertEquals(sourceUrl, stored.getSourceUrl());
        assertEquals(notes, stored.getNotes());
    }

    @Test
    void backupReplaceCompleteRestoresEveryCollectionAndRemapsRetainedHistory() throws Exception {
        String oldAdminToken = login("snapshot-admin", PASSWORD);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String pilotUsername = "roundtrip-" + suffix;
        String oldPilotToken;
        UserAccount oldPilot = new UserAccount(pilotUsername, passwordEncoder.encode("OldPilot2026!"),
                UserRole.PILOT);
        oldPilot.setTransferKey("old-pilot-" + suffix);
        users.saveAndFlush(oldPilot);
        oldPilotToken = login(pilotUsername, "OldPilot2026!");

        Airfield destinationOnly = new Airfield("Destination-only field", 1.0, 2.0);
        destinationOnly.setTransferKey("destination-only-" + suffix);
        airfields.saveAndFlush(destinationOnly);

        String restoredPassword = "RestoredPilot2026!";
        String restoredHash = passwordEncoder.encode(restoredPassword);
        BufferedImage pixel = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        pixel.setRGB(0, 0, 0xff336699);
        ByteArrayOutputStream pngOutput = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(pixel, "png", pngOutput));
        byte[] imageBytes = imageProcessor.normalize(pngOutput.toByteArray());
        String snapshot = completeSnapshot(suffix, restoredHash, Base64.getEncoder().encodeToString(imageBytes));
        JsonNode currentSnapshot = exportedSnapshot(oldAdminToken);
        long currentAuditCount = audits.count();
        String sourceAdmin = userJson("snapshot-admin-key", "snapshot-admin",
                findByKey(currentSnapshot.path("users"), "snapshot-admin-key").path("passwordHash").asText(), "ADMIN");
        snapshot = snapshot.replace("\"users\":[", "\"users\":[" + sourceAdmin + ",");
        JsonNode source = MAPPER.readTree(snapshot);
        assertEquals(13, source.path("flights").get(0).path("takeoffLandingCount").intValue());

        JsonNode preview = MAPPER.readTree(replacePreview(snapshot, oldAdminToken).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(currentSnapshot.path("users").size(),
                preview.path("replacement").path("users").path("existing").intValue());
        assertEquals(2, preview.path("replacement").path("users").path("incoming").intValue());
        assertTrue(preview.path("collections").isEmpty());
        assertEquals("Destination-only field", airfields.findAll().stream()
                .filter(row -> row.getTransferKey().equals("destination-only-" + suffix))
                .findFirst().orElseThrow().getName(), "preview is read-only");
        assertEquals(currentSnapshot, exportedSnapshot(oldAdminToken));
        assertEquals(currentAuditCount, audits.count());

        replaceImport(snapshot, oldAdminToken, preview.path("previewToken").asText(), false)
                .andExpect(status().isBadRequest());
        assertEquals(currentSnapshot, exportedSnapshot(oldAdminToken),
                "missing destructive confirmation leaves the complete snapshot unchanged");
        assertEquals(currentAuditCount, audits.count());

        replaceImport(snapshot, oldAdminToken, preview.path("previewToken").asText(), true)
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/data-transfers/backup").header(HttpHeaders.AUTHORIZATION, bearer(oldAdminToken)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/data-transfers/backup").header(HttpHeaders.AUTHORIZATION, bearer(oldPilotToken)))
                .andExpect(status().isUnauthorized());

        String restoredAdminToken = login("snapshot-admin", PASSWORD);
        JsonNode restored = exportedSnapshot(restoredAdminToken);
        assertEquals(withCompleteShareSets(source), restored,
                "the public export contains exactly the complete uploaded business snapshot");
        assertFalse(airfields.findAll().stream()
                .anyMatch(row -> row.getTransferKey().equals("destination-only-" + suffix)),
                "destination-only records are removed");
        assertEquals(restoredHash, users.findByUsername(pilotUsername).orElseThrow().getPasswordHash());
        assertFalse(login(pilotUsername, restoredPassword).isBlank());
        JsonNode importResponse = MAPPER.readTree(replaceImport(snapshot, restoredAdminToken,
                MAPPER.readTree(replacePreview(snapshot, restoredAdminToken).andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString()).path("previewToken").asText(), true)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertTrue(importResponse.path("currentUserMustReauthenticate").booleanValue());
        ensureSnapshotAdmin();
    }

    @Test
    void versionOneSnapshotsDefaultMissingAndNullFlightCountsInMergeAndReplace() throws Exception {
        String adminToken = login("snapshot-admin", PASSWORD);
        JsonNode current = exportedSnapshot(adminToken);
        JsonNode adminRecord = findByKey(current.path("users"), "snapshot-admin-key");
        BufferedImage pixel = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        pixel.setRGB(0, 0, 0xff336699);
        ByteArrayOutputStream pngOutput = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(pixel, "png", pngOutput));
        String imageBase64 = Base64.getEncoder().encodeToString(imageProcessor.normalize(pngOutput.toByteArray()));

        for (String countForm : List.of("missing-merge", "null-merge")) {
            String key = UUID.randomUUID().toString().replace("-", "");
            ObjectNode snapshot = (ObjectNode) MAPPER.readTree(completeSnapshot(key,
                    passwordEncoder.encode("DefaultCountPilot2026!"), imageBase64));
            ObjectNode flight = (ObjectNode) snapshot.path("flights").get(0);
            if (countForm.startsWith("missing")) {
                flight.remove("takeoffLandingCount");
            } else {
                flight.putNull("takeoffLandingCount");
            }
            String token = MAPPER.writeValueAsString(snapshot);
            JsonNode preview = MAPPER.readTree(preview(token, adminToken).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString());
            importFile(token, adminToken, preview.path("previewToken").asText()).andExpect(status().isOk());
            assertEquals(1, flights.findAll().stream()
                    .filter(row -> row.getTransferKey().equals("flight-" + key)).findFirst().orElseThrow()
                    .getTakeoffLandingCount(), "Merge defaults " + countForm + " to one");
        }

        for (String countForm : List.of("missing-replace", "null-replace")) {
            String key = UUID.randomUUID().toString().replace("-", "");
            ObjectNode snapshot = (ObjectNode) MAPPER.readTree(completeSnapshot(key,
                    passwordEncoder.encode("DefaultCountPilot2026!"), imageBase64));
            snapshot.withArray("users").add(adminRecord.deepCopy());
            ObjectNode flight = (ObjectNode) snapshot.path("flights").get(0);
            if (countForm.startsWith("missing")) {
                flight.remove("takeoffLandingCount");
            } else {
                flight.putNull("takeoffLandingCount");
            }
            String token = MAPPER.writeValueAsString(snapshot);
            JsonNode preview = MAPPER.readTree(replacePreview(token, adminToken).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString());
            replaceImport(token, adminToken, preview.path("previewToken").asText(), true)
                    .andExpect(status().isOk());
            assertEquals(1, flights.findAll().stream()
                    .filter(row -> row.getTransferKey().equals("flight-" + key)).findFirst().orElseThrow()
                    .getTakeoffLandingCount(), "Replace defaults " + countForm + " to one");
            adminToken = login("snapshot-admin", PASSWORD);
        }
        ensureSnapshotAdmin();
    }

    @Test
    void versionOneFlightContextRoundTripsValidatesClearsAndKeepsUnrelatedHistory() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String key = "flight-context-" + UUID.randomUUID().toString().replace("-", "");
        String passwordHash = passwordEncoder.encode("ContextPilot2026!");
        String imageBase64 = Base64.getEncoder().encodeToString(normalizedTestImage(0x336699));
        ObjectNode snapshot = (ObjectNode) MAPPER.readTree(completeSnapshot(key, passwordHash, imageBase64));
        ObjectNode flight = (ObjectNode) snapshot.path("flights").get(0);
        String targetKey = flight.path("key").asText();
        flight.put("purpose", "COMPETITION");
        flight.put("weather", "  Light crosswind  ");
        flight.put("temperatureCelsius", new BigDecimal("12.50"));
        flight.put("windSpeedKmh", new BigDecimal("15.25"));
        flight.put("windGustKmh", new BigDecimal("22.75"));
        flight.put("windDirectionDegrees", 180);
        flight.put("airPressureHpa", new BigDecimal("1013.20"));
        flight.put("humidityPercent", new BigDecimal("55.50"));
        flight.put("sunDurationSeconds", 124);
        flight.put("weatherCategory", "VERY_CLOUDY");
        flight.put("energyUsedWh", new BigDecimal("123.4500"));
        flight.put("fuelUsedMl", new BigDecimal("12.50"));
        flight.put("motorRunTimeSeconds", 45);

        ObjectNode unrelatedFlight = flight.deepCopy();
        String unrelatedFlightKey = "flight-unrelated-" + key;
        unrelatedFlight.put("key", unrelatedFlightKey);
        unrelatedFlight.put("takeoffAt", "2024-06-09T08:09:10Z");
        unrelatedFlight.put("event", "Unrelated snapshot flight");
        for (String field : List.of("purpose", "weather", "temperatureCelsius", "windSpeedKmh", "windGustKmh",
                "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds",
                "weatherCategory", "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds")) {
            unrelatedFlight.putNull(field);
        }
        ((com.fasterxml.jackson.databind.node.ArrayNode) snapshot.path("flights")).add(unrelatedFlight);
        ObjectNode unrelatedComment = (ObjectNode) snapshot.path("comments").get(0).deepCopy();
        String unrelatedCommentKey = "comment-unrelated-" + key;
        unrelatedComment.put("key", unrelatedCommentKey);
        unrelatedComment.put("targetType", "FLIGHT");
        unrelatedComment.put("targetKey", unrelatedFlightKey);
        ((com.fasterxml.jackson.databind.node.ArrayNode) snapshot.path("comments")).add(unrelatedComment);
        ObjectNode unrelatedAudit = (ObjectNode) snapshot.path("auditEntries").get(0).deepCopy();
        String unrelatedAuditKey = "audit-unrelated-" + key;
        unrelatedAudit.put("key", unrelatedAuditKey);
        unrelatedAudit.put("targetType", "FLIGHT");
        unrelatedAudit.put("targetKey", unrelatedFlightKey);
        ((com.fasterxml.jackson.databind.node.ArrayNode) snapshot.path("auditEntries")).add(unrelatedAudit);
        String populatedInput = MAPPER.writeValueAsString(snapshot);

        JsonNode mergePreview = MAPPER.readTree(preview(populatedInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(populatedInput, token, mergePreview.path("previewToken").asText()).andExpect(status().isOk());
        JsonNode merged = EXACT_MAPPER.readTree(export(token));
        JsonNode mergedFlight = findByKey(merged.path("flights"), targetKey);
        assertEquals("COMPETITION", mergedFlight.path("purpose").asText());
        assertEquals("Light crosswind", mergedFlight.path("weather").asText());
        assertExactDecimal(mergedFlight, "temperatureCelsius", "12.50");
        assertExactDecimal(mergedFlight, "windSpeedKmh", "15.25");
        assertExactDecimal(mergedFlight, "windGustKmh", "22.75");
        assertEquals(180, mergedFlight.path("windDirectionDegrees").intValue());
        assertExactDecimal(mergedFlight, "airPressureHpa", "1013.20");
        assertExactDecimal(mergedFlight, "humidityPercent", "55.50");
        assertEquals(124, mergedFlight.path("sunDurationSeconds").intValue());
        assertEquals("VERY_CLOUDY", mergedFlight.path("weatherCategory").asText());
        assertExactDecimal(mergedFlight, "energyUsedWh", "123.4500");
        assertExactDecimal(mergedFlight, "fuelUsedMl", "12.50");
        assertEquals(45, mergedFlight.path("motorRunTimeSeconds").intValue());
        assertEquals(unrelatedFlight, findByKey(merged.path("flights"), unrelatedFlightKey));
        assertEquals(unrelatedComment, findByKey(merged.path("comments"), unrelatedCommentKey));
        assertEquals(unrelatedAudit, findByKey(merged.path("auditEntries"), unrelatedAuditKey));

        ObjectNode cleared = snapshot.deepCopy();
        ObjectNode clearedFlight = (ObjectNode) findByKey(cleared.path("flights"), targetKey);
        for (String field : List.of("purpose", "weather", "temperatureCelsius", "windSpeedKmh", "windGustKmh",
                "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds",
                "weatherCategory", "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds")) {
            clearedFlight.putNull(field);
        }
        String clearedInput = MAPPER.writeValueAsString(cleared);
        JsonNode clearPreview = MAPPER.readTree(preview(clearedInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(1, clearPreview.path("collections").path("flights").path("update").intValue());
        importFile(clearedInput, token, clearPreview.path("previewToken").asText()).andExpect(status().isOk());
        JsonNode clearedExport = EXACT_MAPPER.readTree(export(token));
        assertFlightContextNulls(findByKey(clearedExport.path("flights"), targetKey));
        assertEquals(unrelatedFlight, findByKey(clearedExport.path("flights"), unrelatedFlightKey));
        assertEquals(unrelatedComment, findByKey(clearedExport.path("comments"), unrelatedCommentKey));
        assertEquals(unrelatedAudit, findByKey(clearedExport.path("auditEntries"), unrelatedAuditKey));

        JsonNode restorePreview = MAPPER.readTree(preview(populatedInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(populatedInput, token, restorePreview.path("previewToken").asText()).andExpect(status().isOk());
        assertExactDecimal(findByKey(EXACT_MAPPER.readTree(export(token)).path("flights"), targetKey),
                "temperatureCelsius", "12.50");
        for (String category : List.of("SUNNY", "CLOUDY", "VERY_CLOUDY", "FOG")) {
            ObjectNode categorySnapshot = snapshot.deepCopy();
            ((ObjectNode) findByKey(categorySnapshot.path("flights"), targetKey))
                    .put("weatherCategory", category);
            String categoryInput = MAPPER.writeValueAsString(categorySnapshot);
            JsonNode categoryPreview = MAPPER.readTree(preview(categoryInput, token)
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            importFile(categoryInput, token, categoryPreview.path("previewToken").asText())
                    .andExpect(status().isOk());
            JsonNode categoryFlight = findByKey(EXACT_MAPPER.readTree(export(token)).path("flights"), targetKey);
            assertEquals(category, categoryFlight.path("weatherCategory").asText(),
                    "Merge round-trip for " + category);
        }

        ObjectNode omitted = snapshot.deepCopy();
        ObjectNode omittedFlight = (ObjectNode) findByKey(omitted.path("flights"), targetKey);
        for (String field : List.of("purpose", "weather", "temperatureCelsius", "windSpeedKmh", "windGustKmh",
                "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds",
                "weatherCategory", "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds")) {
            omittedFlight.remove(field);
        }
        String omittedInput = MAPPER.writeValueAsString(omitted);
        JsonNode omissionPreview = MAPPER.readTree(preview(omittedInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(omittedInput, token, omissionPreview.path("previewToken").asText())
                .andExpect(status().isOk());
        JsonNode omittedExport = EXACT_MAPPER.readTree(export(token));
        assertFlightContextNulls(findByKey(omittedExport.path("flights"), targetKey));
        assertEquals(unrelatedFlight, findByKey(omittedExport.path("flights"), unrelatedFlightKey));
        assertEquals(unrelatedComment, findByKey(omittedExport.path("comments"), unrelatedCommentKey));
        assertEquals(unrelatedAudit, findByKey(omittedExport.path("auditEntries"), unrelatedAuditKey));

        ObjectNode replacement = snapshot.deepCopy();
        JsonNode currentAdmin = findByKey(exportedSnapshot(token).path("users"), "snapshot-admin-key");
        ((com.fasterxml.jackson.databind.node.ArrayNode) replacement.path("users"))
                .add(currentAdmin.deepCopy());
        String replacementInput = MAPPER.writeValueAsString(replacement);
        JsonNode replacePreview = MAPPER.readTree(replacePreview(replacementInput, token)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        replaceImport(replacementInput, token, replacePreview.path("previewToken").asText(), true)
                .andExpect(status().isOk());
        String restoredToken = login("snapshot-admin", PASSWORD);
        JsonNode replaced = EXACT_MAPPER.readTree(export(restoredToken));
        JsonNode replacedFlight = findByKey(replaced.path("flights"), targetKey);
        assertEquals("COMPETITION", replacedFlight.path("purpose").asText());
        assertEquals("Light crosswind", replacedFlight.path("weather").asText());
        assertExactDecimal(replacedFlight, "temperatureCelsius", "12.50");
        assertExactDecimal(replacedFlight, "airPressureHpa", "1013.20");
        assertExactDecimal(replacedFlight, "humidityPercent", "55.50");
        assertEquals(124, replacedFlight.path("sunDurationSeconds").intValue());
        assertEquals("VERY_CLOUDY", replacedFlight.path("weatherCategory").asText());
        assertExactDecimal(replacedFlight, "energyUsedWh", "123.4500");
        assertExactDecimal(replacedFlight, "fuelUsedMl", "12.50");
        assertEquals(45, replacedFlight.path("motorRunTimeSeconds").intValue());
        assertEquals(unrelatedFlight, findByKey(replaced.path("flights"), unrelatedFlightKey));
        assertEquals(unrelatedComment, findByKey(replaced.path("comments"), unrelatedCommentKey));
        assertEquals(unrelatedAudit, findByKey(replaced.path("auditEntries"), unrelatedAuditKey));
        ensureSnapshotAdmin();
        token = login("snapshot-admin", PASSWORD);

        for (String category : List.of("SUNNY", "CLOUDY", "VERY_CLOUDY", "FOG")) {
            ObjectNode categoryReplacement = snapshot.deepCopy();
            ((ObjectNode) findByKey(categoryReplacement.path("flights"), targetKey))
                    .put("weatherCategory", category);
            JsonNode replacementAdmin = findByKey(exportedSnapshot(token).path("users"),
                    "snapshot-admin-key");
            ((com.fasterxml.jackson.databind.node.ArrayNode) categoryReplacement.path("users"))
                    .add(replacementAdmin.deepCopy());
            String categoryInput = MAPPER.writeValueAsString(categoryReplacement);
            JsonNode categoryPreview = MAPPER.readTree(replacePreview(categoryInput, token)
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            replaceImport(categoryInput, token, categoryPreview.path("previewToken").asText(), true)
                    .andExpect(status().isOk());
            String categoryToken = login("snapshot-admin", PASSWORD);
            JsonNode categoryExport = EXACT_MAPPER.readTree(export(categoryToken));
            assertEquals(category,
                    findByKey(categoryExport.path("flights"), targetKey).path("weatherCategory").asText(),
                    "Replace round-trip for " + category);
            assertEquals(unrelatedFlight, findByKey(categoryExport.path("flights"), unrelatedFlightKey));
            assertEquals(unrelatedComment, findByKey(categoryExport.path("comments"), unrelatedCommentKey));
            assertEquals(unrelatedAudit, findByKey(categoryExport.path("auditEntries"), unrelatedAuditKey));
            ensureSnapshotAdmin();
            token = login("snapshot-admin", PASSWORD);
        }

        JsonNode beforeInvalid = exportedSnapshot(token);
        long auditsBeforeInvalid = audits.count();
        for (String invalidName : List.of("temperature-range", "purpose-enum", "category-enum",
                "decimal-string", "motor-exceeds-duration", "pressure-range", "humidity-range",
                "sun-duration-range", "sun-duration-fraction")) {
            ObjectNode invalid = snapshot.deepCopy();
            ObjectNode invalidFlight = (ObjectNode) findByKey(invalid.path("flights"), targetKey);
            switch (invalidName) {
                case "temperature-range" -> invalidFlight.put("temperatureCelsius", 101);
                case "purpose-enum" -> invalidFlight.put("purpose", "FLIGHT");
                case "category-enum" -> invalidFlight.put("weatherCategory", "RAIN");
                case "decimal-string" -> invalidFlight.put("temperatureCelsius", "12.5");
                case "pressure-range" -> invalidFlight.put("airPressureHpa", 1500.01);
                case "humidity-range" -> invalidFlight.put("humidityPercent", 100.01);
                case "sun-duration-range" -> invalidFlight.put("sunDurationSeconds", 601);
                case "sun-duration-fraction" -> invalidFlight.put("sunDurationSeconds", 1.5);
                default -> invalidFlight.put("motorRunTimeSeconds", 241);
            }
            String invalidInput = MAPPER.writeValueAsString(invalid);
            MvcResult mergeRejected = preview(invalidInput, token).andExpect(status().isBadRequest())
                    .andReturn();
            JsonNode mergeError = MAPPER.readTree(mergeRejected.getResponse().getContentAsByteArray());
            assertEquals(400, mergeError.path("status").intValue(), invalidName);
            assertTrue(mergeError.path("fieldErrors").isObject(), invalidName);
            replacePreview(invalidInput, token).andExpect(status().isBadRequest());
            assertEquals(beforeInvalid, exportedSnapshot(token), invalidName + " writes no state");
            assertEquals(auditsBeforeInvalid, audits.count(), invalidName + " writes no audit");
        }
    }

    private void assertExactDecimal(JsonNode record, String field, String expected) {
        JsonNode value = record.path(field);
        assertTrue(value.isNumber(), field + " must be a JSON number");
        assertEquals(expected, value.decimalValue().toPlainString(), field + " must preserve exact decimal scale");
    }

    private void assertFlightContextNulls(JsonNode record) {
        for (String field : List.of("purpose", "weather", "temperatureCelsius", "windSpeedKmh", "windGustKmh",
                "windDirectionDegrees", "airPressureHpa", "humidityPercent", "sunDurationSeconds",
                "weatherCategory", "energyUsedWh", "fuelUsedMl", "motorRunTimeSeconds")) {
            assertTrue(record.has(field), field + " must be present");
            assertTrue(record.get(field).isNull(), field + " must be explicit null");
        }
    }

    @Test
    void backupMergeTreatsCountOnlyDifferencesAsUpdatesAndBindsCountInPreviewState() throws Exception {
        String adminToken = login("snapshot-admin", PASSWORD);
        String key = UUID.randomUUID().toString().replace("-", "");
        BufferedImage pixel = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        pixel.setRGB(0, 0, 0xff336699);
        ByteArrayOutputStream pngOutput = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(pixel, "png", pngOutput));
        String imageBase64 = Base64.getEncoder().encodeToString(imageProcessor.normalize(pngOutput.toByteArray()));
        ObjectNode snapshot = (ObjectNode) MAPPER.readTree(completeSnapshot(key,
                passwordEncoder.encode("CountMergePilot2026!"), imageBase64));
        String initial = MAPPER.writeValueAsString(snapshot);
        JsonNode initialPreview = MAPPER.readTree(preview(initial, adminToken).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(initial, adminToken, initialPreview.path("previewToken").asText()).andExpect(status().isOk());

        ((ObjectNode) snapshot.path("flights").get(0)).put("takeoffLandingCount", 15);
        String countUpdate = MAPPER.writeValueAsString(snapshot);
        JsonNode updatePreview = MAPPER.readTree(preview(countUpdate, adminToken).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(1, updatePreview.path("collections").path("flights").path("update").intValue());
        assertEquals(0, updatePreview.path("collections").path("flights").path("noOp").intValue());
        importFile(countUpdate, adminToken, updatePreview.path("previewToken").asText()).andExpect(status().isOk());
        Flight persisted = flights.findAll().stream()
                .filter(row -> row.getTransferKey().equals("flight-" + key)).findFirst().orElseThrow();
        assertEquals(15, persisted.getTakeoffLandingCount());

        ((ObjectNode) snapshot.path("flights").get(0)).put("takeoffLandingCount", 16);
        String staleInput = MAPPER.writeValueAsString(snapshot);
        JsonNode stalePreview = MAPPER.readTree(preview(staleInput, adminToken).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        Long versionBeforeCountOnlyMutation = jdbcTemplate.queryForObject(
                "select version from flights where id = ?", Long.class, persisted.getId());
        jdbcTemplate.update("update flights set takeoff_landing_count = ? where id = ?", 17, persisted.getId());
        assertEquals(versionBeforeCountOnlyMutation, jdbcTemplate.queryForObject(
                "select version from flights where id = ?", Long.class, persisted.getId()),
                "direct count mutation leaves JPA @Version unchanged");
        JsonNode stateAfterCountMutation = exportedSnapshot(adminToken);
        long auditsAfterCountMutation = audits.count();
        assertEquals(17, findByKey(stateAfterCountMutation.path("flights"), "flight-" + key)
                .path("takeoffLandingCount").intValue());
        importFile(staleInput, adminToken, stalePreview.path("previewToken").asText())
                .andExpect(status().isConflict());
        assertEquals(stateAfterCountMutation, exportedSnapshot(adminToken),
                "count-only stale rejection leaves post-mutation public state unchanged");
        assertEquals(auditsAfterCountMutation, audits.count(),
                "count-only stale rejection emits no additional audit");
    }

    @Test
    void backupReplaceAtomicSecurityAndStateValidation() throws Exception {
        String adminToken = login("snapshot-admin", PASSWORD);
        JsonNode current = exportedSnapshot(adminToken);
        String admin = userJson("snapshot-admin-key", "snapshot-admin",
                findByKey(current.path("users"), "snapshot-admin-key").path("passwordHash").asText(), "ADMIN");
        String valid = emptySnapshot(1).replace("\"users\":[]", "\"users\":[" + admin + "]");

        mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(valid))
                        .param("mode", "replace"))
                .andExpect(status().isUnauthorized());
        UserAccount pilot = new UserAccount("replace-pilot", passwordEncoder.encode("ReplacePilot2026!"),
                UserRole.PILOT);
        pilot.setTransferKey("replace-pilot-key");
        users.saveAndFlush(pilot);
        String pilotToken = login("replace-pilot", "ReplacePilot2026!");
        replacePreview(valid, pilotToken).andExpect(status().isForbidden());

        JsonNode beforeFailures = exportedSnapshot(adminToken);
        long auditCount = audits.count();
        String noAdmin = emptySnapshot(1);
        replacePreview(noAdmin, adminToken).andExpect(status().isBadRequest());
        assertEquals(beforeFailures, exportedSnapshot(adminToken));
        assertEquals(auditCount, audits.count());

        JsonNode preview = MAPPER.readTree(replacePreview(valid, adminToken).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        String previewToken = preview.path("previewToken").asText();
        assertEquals(beforeFailures, exportedSnapshot(adminToken), "replacement preview is read-only");
        assertEquals(auditCount, audits.count());

        mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(valid))
                        .param("mode", "replace").param("previewToken", previewToken)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isBadRequest());
        assertEquals(beforeFailures, exportedSnapshot(adminToken),
                "literally omitted confirmation leaves the complete snapshot unchanged");
        assertEquals(auditCount, audits.count());

        String invalidLate = valid.replace("\"comments\":[]", "\"comments\":[{\"key\":\"invalid-late\","
                + "\"targetType\":\"MODEL\",\"targetKey\":\"missing-late-target\","
                + "\"authorUsername\":\"synthetic-author\",\"text\":\"invalid late record\","
                + "\"createdAt\":\"2025-01-01T00:00:00Z\"}]");
        replacePreview(invalidLate, adminToken).andExpect(status().isBadRequest());
        MvcResult invalidImport = replaceImport(invalidLate, adminToken, previewToken, true)
                .andExpect(status().isBadRequest()).andReturn();
        assertTrue(invalidImport.getResponse().getContentAsString()
                .contains("Versioned history refers to an unresolved typed target"));
        assertEquals(beforeFailures, exportedSnapshot(adminToken),
                "late invalid replacement history leaves the complete snapshot unchanged");
        assertEquals(auditCount, audits.count());

        importMode(valid, adminToken, previewToken, "merge", true)
                .andExpect(status().isConflict());
        assertEquals(beforeFailures, exportedSnapshot(adminToken), "mode mismatch leaves complete state unchanged");
        assertEquals(auditCount, audits.count());
        importMode(valid + " ", adminToken, previewToken, "replace", true)
                .andExpect(status().isConflict());
        assertEquals(beforeFailures, exportedSnapshot(adminToken), "file mismatch leaves complete state unchanged");
        assertEquals(auditCount, audits.count());
        Airfield late = new Airfield("Late concurrent field", 3.0, 4.0);
        late.setTransferKey("late-" + UUID.randomUUID());
        airfields.saveAndFlush(late);
        JsonNode beforeStaleImport = exportedSnapshot(adminToken);
        long beforeStaleAuditCount = audits.count();
        replaceImport(valid, adminToken, previewToken, true)
                .andExpect(status().isConflict());
        assertEquals(beforeStaleImport, exportedSnapshot(adminToken),
                "state-stale preview leaves the complete state, including the concurrent write, unchanged");
        assertEquals(beforeStaleAuditCount, audits.count());
    }

    @Test
    void backupImportAcceptsOnlyCompleteVersionOneDocuments() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String oldSeedShape = """
                {"users":[{"key":"seed-admin","username":"seed-admin","password":"do-not-return","role":"ADMIN"}],
                 "pilots":[],"models":[],"batteries":[],"airfields":[],"flights":[]}
                """;
        String sixCollectionShape = """
                {"users":[],"pilots":[],"models":[],"batteries":[],"airfields":[],"flights":[]}
                """;
        String mixedShape = """
                {"formatVersion":1,"users":[],"pilots":[],"models":[],"batteries":[],
                 "airfields":[],"flights":[]}
                """;
        List<String> invalid = List.of(
                oldSeedShape,
                sixCollectionShape,
                mixedShape,
                emptySnapshot(1).replace("\"formatVersion\":1,", ""),
                emptySnapshot(2),
                emptySnapshot(1).replace("\"users\":[]",
                "\"users\":[{\"key\":\"bad-hash\",\"username\":\"bad-hash\",\"passwordHash\":\"invalid\","
                        + "\"role\":\"PILOT\"}]"),
                emptySnapshot(1).replace("\"historicalTargets\":[]", "\"historicalTargets\":[] , \"extra\":[]"));
        for (String content : invalid) {
            JsonNode before = exportedSnapshot(token);
            long auditsBefore = audits.count();
            MvcResult rejectedPreview = preview(content, token).andExpect(status().isBadRequest()).andReturn();
            String previewBody = rejectedPreview.getResponse().getContentAsString();
            JsonNode previewError = MAPPER.readTree(previewBody);
            assertEquals(400, previewError.path("status").intValue());
            assertFalse(previewBody.contains("do-not-return"));
            assertFalse(previewBody.contains(content));
            assertEquals(before, exportedSnapshot(token), "rejected preview changes no backup data");
            assertEquals(auditsBefore, audits.count(), "rejected preview creates no audit entry");

            MvcResult rejectedImport = importFile(content, token, "unused-preview-token")
                    .andExpect(status().isBadRequest()).andReturn();
            String importBody = rejectedImport.getResponse().getContentAsString();
            JsonNode importError = MAPPER.readTree(importBody);
            assertEquals(400, importError.path("status").intValue());
            assertFalse(importBody.contains("do-not-return"));
            assertFalse(importBody.contains(content));
            assertEquals(before, exportedSnapshot(token), "rejected import changes no backup data");
            assertEquals(auditsBefore, audits.count(), "rejected import creates no audit entry");
        }
    }

    @Test
    void versionedImagesRequireAndPreserveExactNormalizedBytesAtThePublicBoundary() throws Exception {
            String token = login("snapshot-admin", PASSWORD);
            String key = "t13-image-" + UUID.randomUUID();
            BufferedImage source = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
            source.setRGB(0, 0, 0x336699);
            source.setRGB(1, 0, 0x669933);
            source.setRGB(0, 1, 0x993366);
            source.setRGB(1, 1, 0x336699);
            ByteArrayOutputStream jpegOutput = new ByteArrayOutputStream();
            assertTrue(ImageIO.write(source, "jpeg", jpegOutput));
            byte[] nonNormalized = jpegOutput.toByteArray();
            byte[] normalized = imageProcessor.normalize(nonNormalized);
            assertFalse(java.util.Arrays.equals(nonNormalized, normalized));

            String valid = imageSnapshot(key, Base64.getEncoder().encodeToString(normalized));
            String previewToken = MAPPER.readTree(preview(valid, token).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
            importFile(valid, token, previewToken).andExpect(status().isOk());
            JsonNode persisted = exportedSnapshot(token);
            JsonNode image = findByKey(persisted.path("modelImages"), "image-" + key);
            assertTrue(java.util.Arrays.equals(normalized,
                    Base64.getDecoder().decode(image.path("imageBase64").asText())));
            assertTrue(java.util.Arrays.equals(normalized,
                    Base64.getDecoder().decode(findByKey(exportedSnapshot(token).path("modelImages"),
                            "image-" + key).path("imageBase64").asText())));

            String beforeInvalid = MAPPER.writeValueAsString(exportedSnapshot(token));
            String nonNormalizedDocument = imageSnapshot(key, Base64.getEncoder().encodeToString(nonNormalized));
            preview(nonNormalizedDocument, token).andExpect(status().isBadRequest());
            assertEquals(MAPPER.readTree(beforeInvalid), exportedSnapshot(token));

            byte[] inclusiveLimit = java.util.Arrays.copyOf(normalized,
                    (int) ModelImageProcessor.MAX_UPLOAD_BYTES);
            MvcResult inclusiveResponse = preview(imageSnapshot(key,
                    Base64.getEncoder().encodeToString(inclusiveLimit)), token).andReturn();
            assertEquals(400, inclusiveResponse.getResponse().getStatus());
            assertTrue(inclusiveResponse.getResponse().getContentAsString().contains("normalized PNG"),
                    "the exactly-5-MiB fixture passes the size check and is rejected as noncanonical");
            byte[] overLimit = java.util.Arrays.copyOf(normalized,
                    (int) ModelImageProcessor.MAX_UPLOAD_BYTES + 1);
            MvcResult overLimitResponse = preview(imageSnapshot(key,
                    Base64.getEncoder().encodeToString(overLimit)), token).andReturn();
            assertEquals(400, overLimitResponse.getResponse().getStatus());
            assertTrue(overLimitResponse.getResponse().getContentAsString().contains("5 MiB"));
            assertEquals(MAPPER.readTree(beforeInvalid), exportedSnapshot(token));
    }

    @Test
    void duplicateVersionedFlightBatteryReferencesAreRejectedAtomically() throws Exception {
            String token = login("snapshot-admin", PASSWORD);
            String key = "t13-duplicate-" + UUID.randomUUID();
            String input = duplicateBatteryReferenceSnapshot(key);
            JsonNode before = exportedSnapshot(token);
            preview(input, token).andExpect(status().isBadRequest());
            String validPreviewToken = MAPPER.readTree(preview(emptySnapshot(1), token).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
            MvcResult rejectedImport = importFile(input, token, validPreviewToken)
                    .andExpect(status().isBadRequest()).andReturn();
            assertTrue(rejectedImport.getResponse().getContentAsString().contains("batteryKeys must be unique"));
            assertEquals(before, exportedSnapshot(token));
    }

    @Test
    void versionedBackupRejectsSameModelOverlapsForMergeAndReplaceWithoutPartialWrites() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        byte[] sourceImage = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/fXcAAAAASUVORK5CYII=");
        String image = Base64.getEncoder().encodeToString(imageProcessor.normalize(sourceImage));
        String passwordHash = users.findByUsername("snapshot-admin").orElseThrow().getPasswordHash();
        String base = completeSnapshot(suffix, passwordHash, image)
                .replace("\"users\":[", "\"users\":[" + userJson("snapshot-admin-key", "snapshot-admin",
                        passwordHash, "ADMIN") + ",");
        JsonNode valid = MAPPER.readTree(base);
        JsonNode flightsNode = valid.path("flights");
        JsonNode duplicate = flightsNode.get(0).deepCopy();
        ((com.fasterxml.jackson.databind.node.ObjectNode) duplicate).put("key", "overlap-flight-" + suffix);
        ((com.fasterxml.jackson.databind.node.ArrayNode) flightsNode).add(duplicate);
        String conflicting = MAPPER.writeValueAsString(valid);
        JsonNode before = exportedSnapshot(token);
        long auditsBefore = audits.count();

        preview(conflicting, token).andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"));
        importFile(conflicting, token, "unused-preview-token").andExpect(status().isConflict());
        replacePreview(conflicting, token).andExpect(status().isConflict());
        importMode(conflicting, token, "unused-preview-token", "replace", true)
                .andExpect(status().isConflict());
        assertEquals(before, exportedSnapshot(token), "failed backup Merge and Replace are complete-state atomic");
        assertEquals(auditsBefore, audits.count(), "overlap rejection emits no local or imported audits");

        JsonNode basePreview = MAPPER.readTree(preview(base, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(base, token, basePreview.path("previewToken").asText()).andExpect(status().isOk());
        token = login("snapshot-admin", PASSWORD);
        JsonNode retainedState = exportedSnapshot(token);
        ObjectNode retainedConflictRoot = (ObjectNode) MAPPER.readTree(base);
        ObjectNode retainedConflictFlight = (ObjectNode) retainedConflictRoot.path("flights").get(0);
        retainedConflictFlight.put("key", "retained-overlap-" + suffix);
        String retainedConflict = MAPPER.writeValueAsString(retainedConflictRoot);
        preview(retainedConflict, token).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"));
        assertEquals(retainedState, exportedSnapshot(token),
                "Merge rejects an incoming flight overlapping a retained stored flight");

        ObjectNode changedAfterPreviewRoot = (ObjectNode) MAPPER.readTree(base);
        ObjectNode changedAfterPreviewFlight = (ObjectNode) changedAfterPreviewRoot.path("flights").get(0);
        String changedAfterPreviewKey = "valid-preview-race-" + suffix;
        changedAfterPreviewFlight.put("key", changedAfterPreviewKey);
        changedAfterPreviewFlight.put("takeoffAt", "2040-04-04T10:00:00Z");
        String changedAfterPreview = MAPPER.writeValueAsString(changedAfterPreviewRoot);
        JsonNode validRacePreview = MAPPER.readTree(preview(changedAfterPreview, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        long racePilotId = jdbcTemplate.queryForObject("select id from pilots where transfer_key = ?",
                Long.class, changedAfterPreviewFlight.path("pilotKey").asText());
        long raceModelId = jdbcTemplate.queryForObject("select id from models where transfer_key = ?",
                Long.class, changedAfterPreviewFlight.path("modelKey").asText());
        long raceFieldId = jdbcTemplate.queryForObject("select id from airfields where transfer_key = ?",
                Long.class, changedAfterPreviewFlight.path("airfieldKey").asText());
        mockMvc.perform(post("/api/flights").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(MAPPER.writeValueAsBytes(Map.of(
                                "pilotId", racePilotId, "airfieldId", raceFieldId, "modelId", raceModelId,
                                "batteryIds", List.of(), "takeoffAt", "2040-04-04T10:00:00Z",
                                "durationSeconds", 600, "event", "state change after valid backup preview"))))
                .andExpect(status().isCreated());
        JsonNode stateAfterWinner = exportedSnapshot(token);
        importFile(changedAfterPreview, token, validRacePreview.path("previewToken").asText())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The aircraft model is already flying during this interval"));
        assertEquals(stateAfterWinner, exportedSnapshot(token),
                "Versioned Merge validates overlap before stale-token rejection and writes nothing");

        ObjectNode replacementRoot = (ObjectNode) MAPPER.readTree(base);
        ObjectNode replacementFlight = (ObjectNode) replacementRoot.path("flights").get(0);
        String replacedFlightKey = "replace-after-removal-" + suffix;
        replacementFlight.put("key", replacedFlightKey);
        String replacement = MAPPER.writeValueAsString(replacementRoot);
        JsonNode replacementPreview = MAPPER.readTree(replacePreview(replacement, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importMode(replacement, token, replacementPreview.path("previewToken").asText(), "replace", true)
                .andExpect(status().isOk());
        token = login("snapshot-admin", PASSWORD);
        JsonNode replaced = exportedSnapshot(token);
        assertEquals(1, replaced.path("flights").size());
        assertEquals(replacedFlightKey, replaced.path("flights").get(0).path("key").asText(),
                "Replace accepts a sole incoming interval whose prior conflicting row it removes");
    }

    @Test
    void versionedBackupMalformedFlightIntervalsAreBadRequestsInMergeAndReplace() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        byte[] sourceImage = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/fXcAAAAASUVORK5CYII=");
        String image = Base64.getEncoder().encodeToString(imageProcessor.normalize(sourceImage));
        String passwordHash = users.findByUsername("snapshot-admin").orElseThrow().getPasswordHash();
        String valid = completeSnapshot(suffix, passwordHash, image)
                .replace("\"users\":[", "\"users\":[" + userJson("snapshot-admin-key", "snapshot-admin",
                        passwordHash, "ADMIN") + ",");
        JsonNode before = exportedSnapshot(token);

        for (String invalidField : List.of("missing-duration", "null-duration", "missing-takeoff")) {
            ObjectNode malformedRoot = (ObjectNode) MAPPER.readTree(valid);
            ObjectNode flight = (ObjectNode) malformedRoot.path("flights").get(0);
            if (invalidField.equals("missing-duration")) {
                flight.remove("durationSeconds");
            } else if (invalidField.equals("null-duration")) {
                flight.putNull("durationSeconds");
            } else {
                flight.remove("takeoffAt");
            }
            String content = MAPPER.writeValueAsString(malformedRoot);
            for (String mode : List.of("merge", "replace")) {
                var response = mode.equals("replace") ? replacePreview(content, token) : preview(content, token);
                MvcResult rejected = response.andExpect(status().isBadRequest()).andReturn();
                JsonNode error = MAPPER.readTree(rejected.getResponse().getContentAsByteArray());
                assertTrue(error.path("timestamp").isTextual(), invalidField + " " + mode);
                assertEquals(400, error.path("status").intValue(), invalidField + " " + mode);
                assertTrue(error.path("error").isTextual(), invalidField + " " + mode);
                assertTrue(error.path("message").isTextual(), invalidField + " " + mode);
                assertTrue(error.path("fieldErrors").isObject(), invalidField + " " + mode);
                assertEquals(before, exportedSnapshot(token), invalidField + " " + mode + " writes no state");
            }
        }
    }

    @Test
    void versionedBackupCommitWaitingForCreateSeesCommittedFlightState() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        Pilot pilot = new Pilot("Concurrent backup pilot " + suffix, null, null);
        pilot.setTransferKey("concurrent-backup-pilot-" + suffix);
        Pilot savedPilot = pilots.saveAndFlush(pilot);
        AircraftModel model = new AircraftModel(savedPilot, "Concurrent backup model " + suffix, null,
                ModelStatus.READY, ModelType.PLANE);
        model.setTransferKey("concurrent-backup-model-" + suffix);
        AircraftModel savedModel = models.saveAndFlush(model);
        Airfield field = new Airfield("Concurrent backup field " + suffix, 1.0, 2.0);
        field.setTransferKey("concurrent-backup-field-" + suffix);
        Airfield savedField = airfields.saveAndFlush(field);
        Battery historyBattery = new Battery(savedPilot, "Concurrent backup battery " + suffix, 4,
                new BigDecimal("3000"), new BigDecimal("40"));
        historyBattery.setTransferKey("concurrent-backup-battery-" + suffix);
        historyBattery.initializeDevelopmentState(5, BatteryStatus.ACTIVE);
        historyBattery.setPurchaseDate(LocalDate.of(2041, 4, 30));
        Battery savedHistoryBattery = batteries.saveAndFlush(historyBattery);
        charges.saveAndFlush(new Charge(savedHistoryBattery.getId(), Instant.parse("2041-04-30T09:00:00Z"),
                new BigDecimal("1800"), List.of(new BigDecimal("4.1"), new BigDecimal("4.1"),
                        new BigDecimal("4.1"), new BigDecimal("4.1")), null));
        comments.saveAndFlush(new Comment(EntityType.MODEL, savedModel.getId(), "snapshot-admin",
                "Existing history around backup conflict", Instant.parse("2041-04-30T09:01:00Z")));
        assertEquals(5, batteries.findById(savedHistoryBattery.getId()).orElseThrow().getCycles());
        assertEquals(1, charges.findByBatteryId(savedHistoryBattery.getId(),
                org.springframework.data.domain.PageRequest.of(0, 10)).getTotalElements());
        String flightKey = "concurrent-backup-flight-" + suffix;
        ObjectNode document = (ObjectNode) exportedSnapshot(token);
        ObjectNode incomingFlight = MAPPER.createObjectNode();
        incomingFlight.put("key", flightKey);
        incomingFlight.put("pilotKey", savedPilot.getTransferKey());
        incomingFlight.put("airfieldKey", savedField.getTransferKey());
        incomingFlight.put("modelKey", savedModel.getTransferKey());
        incomingFlight.set("batteryKeys", MAPPER.createArrayNode());
        incomingFlight.put("takeoffAt", "2041-05-01T10:00:00Z");
        incomingFlight.put("durationSeconds", 600);
        incomingFlight.put("takeoffLandingCount", 1);
        incomingFlight.put("event", "concurrent versioned backup flight");
        incomingFlight.putNull("batteryConnectionMode");
        ((com.fasterxml.jackson.databind.node.ArrayNode) document.path("flights")).add(incomingFlight);
        String content = MAPPER.writeValueAsString(document);
        JsonNode beforePreview = exportedSnapshot(token);
        assertTrue(java.util.stream.StreamSupport.stream(
                        beforePreview.path("comments").spliterator(), false)
                .anyMatch(comment -> "Existing history around backup conflict".equals(comment.path("text").asText())));
        assertTrue(java.util.stream.StreamSupport.stream(
                        beforePreview.path("charges").spliterator(), false)
                .anyMatch(charge -> savedHistoryBattery.getTransferKey().equals(charge.path("batteryKey").asText())));
        JsonNode preview = MAPPER.readTree(preview(content, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(beforePreview, exportedSnapshot(token), "Valid versioned backup preview is read-only");
        String previewToken = preview.path("previewToken").asText();

        CountDownLatch writeComplete = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);
        AtomicReference<Integer> writerSession = new AtomicReference<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<BackupRaceResult> created = executor.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        try {
                            writerSession.set(jdbcTemplate.queryForObject("select session_id()", Integer.class));
                            MvcResult response = mockMvc.perform(post("/api/flights")
                                            .header(HttpHeaders.AUTHORIZATION, bearer(token))
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(MAPPER.writeValueAsBytes(Map.of("pilotId", savedPilot.getId(),
                                                    "airfieldId", savedField.getId(), "modelId", savedModel.getId(),
                                                    "batteryIds", List.of(), "takeoffAt", "2041-05-01T10:00:00Z",
                                                    "durationSeconds", 600, "event", "concurrent backup competing create"))))
                                    .andReturn();
                            assertEquals(201, response.getResponse().getStatus());
                            Long id = MAPPER.readTree(response.getResponse().getContentAsByteArray()).path("id").longValue();
                            writeComplete.countDown();
                            if (!releaseLock.await(30, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("Winning write was not released");
                            }
                            return new BackupRaceResult(201, response.getResponse().getContentAsString(), id);
                        } catch (Exception exception) {
                            throw new IllegalStateException(exception);
                        }
                    }));
            assertTrue(writeComplete.await(10, TimeUnit.SECONDS));
            Future<BackupRaceResult> imported = executor.submit(() -> {
                MvcResult response = importFile(content, token, previewToken).andReturn();
                return new BackupRaceResult(response.getResponse().getStatus(),
                        response.getResponse().getContentAsString(), null);
            });
            awaitH2LockWait(writerSession.get(), "versioned backup import");
            releaseLock.countDown();
            BackupRaceResult createResult = created.get(30, TimeUnit.SECONDS);
            BackupRaceResult importResult = imported.get(30, TimeUnit.SECONDS);
            assertEquals(201, createResult.status());
            assertEquals(409, importResult.status());
            JsonNode error = MAPPER.readTree(importResult.body());
            assertConflictShape(error);
            assertEquals("The aircraft model is already flying during this interval", error.path("message").asText());
            JsonNode after = exportedSnapshot(token);
            assertEquals(beforePreview.path("flights").size() + 1, after.path("flights").size());
            assertEquals(beforePreview.path("auditEntries").size() + 1, after.path("auditEntries").size(),
                    "Only the winning operation adds one audit");
            String winnerKey = jdbcTemplate.queryForObject("select transfer_key from flights where id = ?",
                    String.class, createResult.flightId());
            Set<String> oldAuditKeys = java.util.stream.StreamSupport.stream(
                            beforePreview.path("auditEntries").spliterator(), false)
                    .map(audit -> audit.path("key").asText()).collect(java.util.stream.Collectors.toSet());
            List<JsonNode> newAudits = java.util.stream.StreamSupport.stream(
                            after.path("auditEntries").spliterator(), false)
                    .filter(audit -> !oldAuditKeys.contains(audit.path("key").asText())).toList();
            assertEquals(1, newAudits.size());
            assertEquals("FLIGHT_RECORDED", newAudits.getFirst().path("action").asText());
            assertEquals(beforePreview, withoutCreatedFlightAndAudit(after, winnerKey, false, oldAuditKeys),
                    "The losing commit has no flight, audit, history, or unrelated resource effects");
            assertEquals(1, jdbcTemplate.queryForObject("select count(*) from flights where model_id = ?",
                    Integer.class, savedModel.getId()));
        } finally {
            releaseLock.countDown();
            executor.shutdownNow();
        }
    }

    private void awaitH2LockWait(int writerSession, String operation) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            Integer waiting = jdbcTemplate.queryForObject(
                    "select count(*) from information_schema.sessions where blocker_id = ? "
                            + "and lower(executing_statement) like '%models%' "
                            + "and lower(executing_statement) like '%for update%'",
                    Integer.class, writerSession);
            if (waiting != null && waiting == 1) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError(operation + " did not wait for the writer's model-row lock");
    }

    private JsonNode withoutCreatedFlightAndAudit(JsonNode snapshot, String flightKey, boolean backupImportWon,
            Set<String> oldAuditKeys) {
        ObjectNode result = snapshot.deepCopy();
        for (String collection : List.of("flights", "auditEntries")) {
            com.fasterxml.jackson.databind.node.ArrayNode records =
                    (com.fasterxml.jackson.databind.node.ArrayNode) result.path(collection);
            for (int index = records.size() - 1; index >= 0; index--) {
                JsonNode record = records.get(index);
                if (flightKey.equals(record.path("key").asText())
                        || flightKey.equals(record.path("targetKey").asText())
                        || backupImportWon && "BACKUP_MERGE_APPLIED".equals(record.path("action").asText())
                        && !oldAuditKeys.contains(record.path("key").asText())) {
                    records.remove(index);
                }
            }
        }
        return result;
    }

    private void assertConflictShape(JsonNode body) {
        assertTrue(body.path("timestamp").isTextual());
        assertEquals(409, body.path("status").intValue());
        assertEquals("Conflict", body.path("error").asText());
        assertTrue(body.path("message").isTextual());
        assertTrue(body.path("fieldErrors").isObject());
    }

    private record BackupRaceResult(int status, String body, Long flightId) {
    }

    @Test
    void orphanHistoricalTargetDeclarationsAreRejectedWithoutChangingExportOrAudits() throws Exception {
            String token = login("snapshot-admin", PASSWORD);
            String orphan = emptySnapshot(1).replace("\"historicalTargets\":[]",
                    "\"historicalTargets\":[{\"type\":\"MODEL\",\"key\":\"orphan-"
                            + UUID.randomUUID() + "\",\"removed\":true}]");
            JsonNode before = exportedSnapshot(token);
            long auditCount = audits.count();

            MvcResult rejectedPreview = preview(orphan, token).andExpect(status().isBadRequest()).andReturn();
            assertTrue(rejectedPreview.getResponse().getContentAsString()
                    .contains("referenced by retained history"));
            MvcResult rejectedImport = importFile(orphan, token, "unused-preview-token")
                    .andExpect(status().isBadRequest()).andReturn();
            assertTrue(rejectedImport.getResponse().getContentAsString()
                    .contains("referenced by retained history"));
            assertEquals(before, exportedSnapshot(token));
            assertEquals(auditCount, audits.count());
    }

    @Test
    void versionedSchemaAndCredentialFailuresLeaveTheCompleteExportUnchanged() throws Exception {
            String token = login("snapshot-admin", PASSWORD);
            JsonNode before = exportedSnapshot(token);
            String validHash = users.findByUsername("snapshot-admin").orElseThrow().getPasswordHash();
            String lateInvalid = emptySnapshot(1).replace("\"users\":[]",
                    "\"users\":[{\"key\":\"valid-first-import\",\"username\":\"valid-first-import\","
                            + "\"passwordHash\":\"" + validHash + "\",\"role\":\"PILOT\"}]")
                    .replace("\"pilots\":[]",
                            "\"pilots\":[{\"key\":\"late-invalid-pilot\",\"name\":\"Late invalid pilot\","
                                    + "\"description\":null,\"registration\":null,\"managerKeys\":[]}]")
                    .replace("\"models\":[]",
                            "\"models\":[{\"key\":\"late-invalid-model\",\"name\":\"Late invalid model\","
                                    + "\"buildDate\":null,\"type\":\"PLANE\",\"status\":\"READY\","
                                    + "\"pilotKeys\":[\"late-invalid-pilot\"],\"batteryCompatibility\":null}]")
                    .replace("\"modelImages\":[]",
                            "\"modelImages\":[{\"key\":\"invalid-later-import\","
                                    + "\"modelKey\":\"late-invalid-model\","
                                    + "\"imageBase64\":\"not-base64\"}]");
            List<String> invalid = List.of(
                    emptySnapshot(1).replace(",\"flights\":[]", ""),
                    emptySnapshot(1).replace("\"historicalTargets\":[]",
                            "\"historicalTargets\":[],\"unknownCollection\":[]"),
                    emptySnapshot(1).replace("\"users\":[]",
                            "\"users\":[{\"key\":\"same\",\"username\":\"one\",\"passwordHash\":\""
                                    + validHash + "\",\"role\":\"PILOT\",\"unrecognized\":true}]"),
                    emptySnapshot(1).replace("\"users\":[]",
                            "\"users\":[{\"key\":\"missing-hash\",\"username\":\"missing-hash\","
                                    + "\"role\":\"PILOT\"}]"),
                    emptySnapshot(1).replace("\"users\":[]",
                            "\"users\":[{\"key\":\"same\",\"username\":\"one\",\"passwordHash\":\""
                                    + validHash + "\",\"password\":\"plaintext\",\"role\":\"PILOT\"}]"),
                    emptySnapshot(1).replace("\"users\":[]",
                            "\"users\":[{\"key\":\"same\",\"username\":\"one\",\"passwordHash\":\""
                                    + validHash + "\",\"role\":\"PILOT\"},{\"key\":\"same\","
                                    + "\"username\":\"two\",\"passwordHash\":\"" + validHash
                                    + "\",\"role\":\"PILOT\"}]"),
                    duplicateManagerReferenceSnapshot(validHash),
                    duplicateModelPilotReferenceSnapshot(validHash),
                    danglingFlightSnapshot("t13-dangling-" + UUID.randomUUID()),
                    imageSnapshot("t13-bad-image-" + UUID.randomUUID(), "not-base64"),
                    danglingHistorySnapshot("t13-dangling-history-" + UUID.randomUUID()), lateInvalid);
            for (String content : invalid) {
                MvcResult response = preview(content, token).andExpect(status().isBadRequest()).andReturn();
                JsonNode error = MAPPER.readTree(response.getResponse().getContentAsString());
                assertEquals(400, error.path("status").intValue());
                assertFalse(response.getResponse().getContentAsString().contains("plaintext"));
                assertFalse(response.getResponse().getContentAsString().contains(validHash));
                assertEquals(before, exportedSnapshot(token));
            }
            long auditCount = audits.count();
            String validPreviewToken = MAPPER.readTree(preview(emptySnapshot(1), token).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
            MvcResult lateImport = importFile(lateInvalid, token, validPreviewToken)
                    .andExpect(status().isBadRequest()).andReturn();
            assertTrue(lateImport.getResponse().getContentAsString().contains("Versioned model image is invalid"));
            assertEquals(before, exportedSnapshot(token));
            assertEquals(auditCount, audits.count());
    }

    @Test
    void versionedHttpAuthorizationStaleBindingsAndUniqueConflictsAreEnforced() throws Exception {
            String adminToken = login("snapshot-admin", PASSWORD);
            String suffix = UUID.randomUUID().toString().replace("-", "");
            UserAccount pilot = new UserAccount("versioned-pilot-" + suffix,
                    passwordEncoder.encode("VersionedPilot2026!"), UserRole.PILOT);
            pilot.setTransferKey("versioned-pilot-" + suffix);
            users.saveAndFlush(pilot);
            UserAccount viewer = new UserAccount("versioned-viewer-" + suffix,
                    passwordEncoder.encode("VersionedViewer2026!"), UserRole.VIEWER);
            viewer.setTransferKey("versioned-viewer-" + suffix);
            users.saveAndFlush(viewer);
            UserAccount otherAdmin = new UserAccount("versioned-admin-" + suffix,
                    passwordEncoder.encode("VersionedAdmin2026!"), UserRole.ADMIN);
            otherAdmin.setTransferKey("versioned-admin-" + suffix);
            users.saveAndFlush(otherAdmin);
            String pilotToken = login(pilot.getUsername(), "VersionedPilot2026!");
            String viewerToken = login(viewer.getUsername(), "VersionedViewer2026!");
            String otherAdminToken = login(otherAdmin.getUsername(), "VersionedAdmin2026!");
            String empty = emptySnapshot(1);
            JsonNode before = exportedSnapshot(adminToken);

            mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(empty)).param("mode", "merge"))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(empty)).param("mode", "merge")
                            .param("previewToken", "unused"))
                    .andExpect(status().isUnauthorized());
            preview(empty, pilotToken).andExpect(status().isForbidden());
            preview(empty, viewerToken).andExpect(status().isForbidden());
            importFile(empty, pilotToken, "unused").andExpect(status().isForbidden());
            importFile(empty, viewerToken, "unused").andExpect(status().isForbidden());
            preview(empty, adminToken).andExpect(status().isOk());

            String filePreview = MAPPER.readTree(preview(empty, adminToken).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
            importFile(empty + " ", adminToken, filePreview).andExpect(status().isConflict());
            assertEquals(before, exportedSnapshot(adminToken));

            String statePreview = MAPPER.readTree(preview(empty, adminToken).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
            Airfield changed = new Airfield("Preview state mutation", 1.0, 1.0);
            changed.setTransferKey("preview-state-" + suffix);
            airfields.saveAndFlush(changed);
            JsonNode beforeStaleImport = exportedSnapshot(adminToken);
            importFile(empty, adminToken, statePreview).andExpect(status().isConflict());
            assertEquals(beforeStaleImport, exportedSnapshot(adminToken));

            String identityPreview = MAPPER.readTree(preview(empty, adminToken).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
            importFile(empty, otherAdminToken, identityPreview).andExpect(status().isConflict());
            assertEquals(beforeStaleImport, exportedSnapshot(adminToken));

            String conflictUsername = "versioned-conflict-" + suffix;
            UserAccount owner = new UserAccount(conflictUsername,
                    passwordEncoder.encode("ConflictOwner2026!"), UserRole.PILOT);
            owner.setTransferKey("conflict-owner-" + suffix);
            users.saveAndFlush(owner);
            String conflict = versionedUsersSnapshot(List.of(userJson("conflict-incoming-" + suffix,
                    conflictUsername, passwordEncoder.encode("ConflictIncoming2026!"), "PILOT")));
            JsonNode beforeConflict = exportedSnapshot(adminToken);
            MvcResult conflictResult = preview(conflict, adminToken).andReturn();
            assertEquals(409, conflictResult.getResponse().getStatus(),
                    conflictResult.getResponse().getContentAsString());
            assertFalse(conflictResult.getResponse().getContentAsString().contains(conflictUsername));
            assertEquals(beforeConflict, exportedSnapshot(adminToken));

            Pilot registrationOwner = new Pilot("Existing registration owner", null, "REG-" + suffix);
            registrationOwner.setTransferKey("registration-owner-" + suffix);
            pilots.saveAndFlush(registrationOwner);
            String registrationConflict = emptySnapshot(1).replace("\"pilots\":[]",
                    "\"pilots\":[{\"key\":\"registration-incoming-" + suffix
                            + "\",\"name\":\"Incoming registration\",\"description\":null,\"registration\":\"REG-"
                            + suffix + "\",\"managerKeys\":[]}]");
            JsonNode beforeRegistrationConflict = exportedSnapshot(adminToken);
            MvcResult registrationResult = preview(registrationConflict, adminToken).andReturn();
            assertEquals(409, registrationResult.getResponse().getStatus(),
                    registrationResult.getResponse().getContentAsString());
            assertEquals(beforeRegistrationConflict, exportedSnapshot(adminToken));
    }

    @Test
    void versionedTransferFileLimitIsInclusiveAtThePublicHttpBoundary() throws Exception {
            String token = login("snapshot-admin", PASSWORD);
            JsonNode before = exportedSnapshot(token);
            byte[] validPrefix = emptySnapshot(1).getBytes(StandardCharsets.UTF_8);
            int limit = 64 * 1024 * 1024;
            byte[] exactlyAtLimit = java.util.Arrays.copyOf(validPrefix, limit);
            java.util.Arrays.fill(exactlyAtLimit, validPrefix.length, exactlyAtLimit.length, (byte) ' ');
            MvcResult accepted = preview(exactlyAtLimit, token).andReturn();
            assertEquals(200, accepted.getResponse().getStatus(), accepted.getResponse().getContentAsString());
            byte[] oneByteOver = java.util.Arrays.copyOf(exactlyAtLimit, limit + 1);
            MvcResult rejected = preview(oneByteOver, token).andReturn();
            assertEquals(400, rejected.getResponse().getStatus(), rejected.getResponse().getContentAsString());
            assertTrue(rejected.getResponse().getContentAsString().contains("64 MiB"));
            assertEquals(before, exportedSnapshot(token));
    }

    @Test
    void testOwnedCompleteSnapshotMergesIntoDestinationAndIsIdempotentAcrossCollections() throws Exception {
            String token = login("snapshot-admin", PASSWORD);
            String key = "t13-roundtrip-" + UUID.randomUUID();
            String batteryKey = "battery-" + key;
            String airfieldKey = "airfield-" + key;
            String restoredPassword = "Roundtrip2026!";
            String restoredHash = passwordEncoder.encode(restoredPassword);

            Airfield matching = new Airfield("Before snapshot", 1.0, 2.0);
            matching.setTransferKey(airfieldKey);
            airfields.saveAndFlush(matching);
            long matchingId = matching.getId();
            Airfield absent = new Airfield("Destination-only field", 3.0, 4.0);
            absent.setTransferKey("destination-only-" + key);
            airfields.saveAndFlush(absent);
            long absentId = absent.getId();

            // Use a generated PNG so the source fixture is valid independently of the import reader.
            BufferedImage pixel = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
            pixel.setRGB(0, 0, 0xff336699);
            ByteArrayOutputStream pngOutput = new ByteArrayOutputStream();
            assertTrue(ImageIO.write(pixel, "png", pngOutput));
            byte[] imageBytes = imageProcessor.normalize(pngOutput.toByteArray());
            String snapshot = completeSnapshot(key, restoredHash, Base64.getEncoder().encodeToString(imageBytes));
            JsonNode source = MAPPER.readTree(snapshot);
            JsonNode destinationBeforeImport = exportedSnapshot(token);
            long sourceAuditCount = audits.count();

            MvcResult previewResult = preview(snapshot, token).andReturn();
            assertEquals(200, previewResult.getResponse().getStatus(),
                    previewResult.getResponse().getContentAsString());
            String previewJson = previewResult.getResponse().getContentAsString();
            JsonNode preview = MAPPER.readTree(previewJson);
            for (String collection : List.of("users", "pilots", "models", "batteries", "airfields", "flights",
                    "charges", "maintenanceEntries", "modelImages", "pilotImages", "comments", "auditEntries",
                    "historicalTargets")) {
                assertEquals(1, preview.path("collections").path(collection).path("create").intValue()
                                + preview.path("collections").path(collection).path("update").intValue(),
                        "fixture contributes one item to " + collection);
            }
            importFile(snapshot, token, preview.path("previewToken").asText()).andExpect(status().isOk());

            JsonNode afterFirstImport = exportedSnapshot(token);
            for (String collection : List.of("users", "pilots", "models", "batteries", "airfields", "flights",
                    "charges", "maintenanceEntries", "modelImages", "pilotImages", "comments", "auditEntries")) {
                JsonNode expected = source.path(collection).get(0);
                if (collection.equals("airfields")) {
                    expected = expected.deepCopy();
                    completeLegacyAirfield((com.fasterxml.jackson.databind.node.ObjectNode) expected);
                }
                assertEquals(1, countByKey(afterFirstImport.path(collection), expected.path("key").asText()),
                        "one source key survives in " + collection);
                assertEquals(expected, findByKey(afterFirstImport.path(collection), expected.path("key").asText()),
                        "complete exported fields and relationships in " + collection);
            }

            for (String collection : List.of("users", "pilots", "models", "batteries", "airfields", "flights",
                    "charges", "maintenanceEntries", "modelImages", "pilotImages", "comments", "auditEntries",
                    "historicalTargets")) {
                boolean historicalTargets = collection.equals("historicalTargets");
                Set<String> expectedKeys = typedKeys(destinationBeforeImport.path(collection), historicalTargets);
                expectedKeys.addAll(typedKeys(source.path(collection), historicalTargets));
                if (collection.equals("auditEntries")) {
                    Set<String> generatedAuditKeys = new HashSet<>();
                    afterFirstImport.path(collection).forEach(record -> {
                        String recordKey = record.path("key").asText();
                        if ("BACKUP_MERGE_APPLIED".equals(record.path("action").asText())
                                && !expectedKeys.contains(recordKey)) {
                            generatedAuditKeys.add(recordKey);
                        }
                    });
                    assertEquals(1, generatedAuditKeys.size(),
                            "one separately identified local merge audit is generated");
                    expectedKeys.addAll(generatedAuditKeys);
                }
                assertEquals(expectedKeys, typedKeys(afterFirstImport.path(collection), historicalTargets),
                        "complete destination plus snapshot typed-key inventory in " + collection);
            }
            JsonNode expectedTarget = source.path("historicalTargets").get(0);
            assertEquals(1, countByKey(afterFirstImport.path("historicalTargets"),
                    expectedTarget.path("key").asText()));
            assertEquals(expectedTarget, findByKey(afterFirstImport.path("historicalTargets"),
                    expectedTarget.path("key").asText()));
            assertEquals(matchingId, airfields.findAll().stream()
                    .filter(row -> row.getTransferKey().equals(airfieldKey)).findFirst().orElseThrow().getId());
            assertEquals("Destination-only field", airfields.findById(absentId).orElseThrow().getName());
            assertEquals(restoredHash, users.findByUsername("roundtrip-" + key).orElseThrow().getPasswordHash());
            assertEquals(13, flights.findAll().stream()
                    .filter(row -> row.getTransferKey().equals("flight-" + key)).findFirst().orElseThrow()
                    .getTakeoffLandingCount());
            assertEquals(17, batteries.findAll().stream()
                    .filter(row -> row.getTransferKey().equals(batteryKey)).findFirst().orElseThrow().getCycles());
            assertFalse(login("roundtrip-" + key, restoredPassword).isBlank());
            assertEquals(sourceAuditCount + 2, audits.count(),
                    "one imported source audit plus one locally generated merge audit are retained");

            Map<String, Long> idsAfterFirstImport = recordIdsForSnapshot(key);
            long auditCountAfterFirstImport = audits.count();
            JsonNode secondPreview = MAPPER.readTree(preview(snapshot, token).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString());
            importFile(snapshot, token, secondPreview.path("previewToken").asText()).andExpect(status().isOk());
            assertEquals(auditCountAfterFirstImport, audits.count());
            assertEquals(afterFirstImport, exportedSnapshot(token),
                    "reimport leaves complete exported histories, identities, fields and relationships unchanged");
            assertEquals(idsAfterFirstImport, recordIdsForSnapshot(key),
                    "reimport preserves each persisted record ID");
            assertEquals(sourceAuditCount + 2, auditCountAfterFirstImport);
    }

    @Test
    void versionedAccountImportInvalidatesChangedSessionsAndPreservesUnchangedAdminSession() throws Exception {
        String adminToken = login("snapshot-admin", PASSWORD);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String identityKey = "identity-" + suffix;
        String passwordKey = "password-" + suffix;
        String roleKey = "role-" + suffix;
        String unchangedKey = "unchanged-" + suffix;
        String identityPassword = "Identity2026!";
        String oldPassword = "OldSecret2026!";
        String newPassword = "NewSecret2026!";
        String rolePassword = "RoleSecret2026!";
        String unchangedPassword = "Unchanged2026!";
        String identityUsername = "identity-" + suffix;
        String renamedUsername = "renamed-" + suffix;
        String passwordUsername = "password-" + suffix;
        String roleUsername = "role-" + suffix;
        String unchangedUsername = "unchanged-admin-" + suffix;

        UserAccount identity = new UserAccount(identityUsername, passwordEncoder.encode(identityPassword), UserRole.PILOT);
        identity.setTransferKey(identityKey);
        users.saveAndFlush(identity);
        UserAccount password = new UserAccount(passwordUsername, passwordEncoder.encode(oldPassword), UserRole.PILOT);
        password.setTransferKey(passwordKey);
        users.saveAndFlush(password);
        UserAccount role = new UserAccount(roleUsername, passwordEncoder.encode(rolePassword), UserRole.PILOT);
        role.setTransferKey(roleKey);
        users.saveAndFlush(role);
        UserAccount unchanged = new UserAccount(unchangedUsername,
                passwordEncoder.encode(unchangedPassword), UserRole.ADMIN);
        unchanged.setTransferKey(unchangedKey);
        users.saveAndFlush(unchanged);

        String identityToken = login(identityUsername, identityPassword);
        String passwordToken = login(passwordUsername, oldPassword);
        String roleToken = login(roleUsername, rolePassword);
        String unchangedToken = login(unchangedUsername, unchangedPassword);
        UserAccount admin = users.findByUsername("snapshot-admin").orElseThrow();
        String newAdminUsername = "snapshot-admin-" + suffix;
        String newAdminPassword = "ChangedAdmin2026!";
        String adminHash = passwordEncoder.encode(newAdminPassword);
        String identityHash = identity.getPasswordHash();
        String newPasswordHash = passwordEncoder.encode(newPassword);
        String roleHash = role.getPasswordHash();

        String snapshot = versionedUsersSnapshot(List.of(
                userJson(admin.getTransferKey(), newAdminUsername, adminHash, "ADMIN"),
                userJson(identityKey, renamedUsername, identityHash, "PILOT"),
                userJson(passwordKey, passwordUsername, newPasswordHash, "PILOT"),
                userJson(roleKey, roleUsername, roleHash, "VIEWER")));
        JsonNode preview = MAPPER.readTree(preview(snapshot, adminToken).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode result = MAPPER.readTree(importFile(snapshot, adminToken, preview.path("previewToken").asText())
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertTrue(result.path("currentUserMustReauthenticate").booleanValue());
        assertEquals(adminHash, users.findByUsername(newAdminUsername).orElseThrow().getPasswordHash());
        assertEquals(identityHash, users.findByUsername(renamedUsername).orElseThrow().getPasswordHash());
        assertEquals(newPasswordHash, users.findByUsername(passwordUsername).orElseThrow().getPasswordHash());
        assertEquals(roleHash, users.findByUsername(roleUsername).orElseThrow().getPasswordHash());

        for (String staleToken : List.of(adminToken, identityToken, passwordToken, roleToken)) {
            mockMvc.perform(get("/api/data-transfers/backup")
                            .header(HttpHeaders.AUTHORIZATION, bearer(staleToken)))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(get("/api/data-transfers/backup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(unchangedToken)))
                .andExpect(status().isOk());
        assertFalse(login(newAdminUsername, newAdminPassword).isBlank());
        assertFalse(login(renamedUsername, identityPassword).isBlank());
        assertFalse(login(passwordUsername, newPassword).isBlank());
        assertFalse(login(roleUsername, rolePassword).isBlank());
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
            byte[] normalizedImageBytes = imageProcessor.normalize(imageBytes);
            ModelImage image = new ModelImage(model, normalizedImageBytes);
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
            byte[] exportedImageBytes = java.util.Base64.getDecoder().decode(
                    findByKey(export.path("modelImages"), "snapshot-image-key").path("imageBase64").asText());
            assertTrue(java.util.Arrays.equals(normalizedImageBytes, exportedImageBytes),
                    "the valid source export contains the exact stored normalized image bytes");
            assertEquals("removed-model-key", export.path("comments").get(0).path("targetKey").asText());
            assertEquals("removed-model-key", java.util.stream.StreamSupport.stream(
                    export.path("auditEntries").spliterator(), false)
                    .filter(row -> row.path("key").asText().equals("snapshot-audit-key"))
                    .findFirst().orElseThrow().path("targetKey").asText());
            assertTrue(export.path("historicalTargets").toString().contains("removed-model-key"));
            Comment retained = comments.findAll().stream()
                    .filter(row -> row.getTransferKey().equals("snapshot-comment-key")).findFirst().orElseThrow();
            assertEquals(model.getId(), retained.getEntityId());
            assertEquals("removed-model-key", retained.getHistoricalTargetKey());
            assertFalse(model.getTransferKey().equals("removed-model-key"),
                    "the numeric target ID belongs to a different live typed key");

            field.update("Mutated after export", 42.25, -73.5);
            airfields.saveAndFlush(field);
            long publicFieldId = field.getId();
            MvcResult previewResult = preview(exported, adminToken).andReturn();
            assertEquals(200, previewResult.getResponse().getStatus(),
                    previewResult.getResponse().getContentAsString());
            String previewToken = MAPPER.readTree(previewResult.getResponse().getContentAsString())
                    .path("previewToken").asText();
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
            assertTrue(java.util.Arrays.equals(exportedImageBytes,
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


    @Test
    void versionedPilotImagesRoundTripCountsAndConflictAtThePublicBoundary() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String key = "t30-pilot-image-" + UUID.randomUUID();
        String pilotKey = "pilot-" + key;
        String imageKey = "pilot-image-" + key;
        byte[] first = normalizedTestImage(0x336699);
        String valid = pilotImageSnapshot(pilotKey, List.of(pilotRecord(pilotKey, "Pilot image roundtrip")),
                pilotImageRecord(imageKey, pilotKey, Base64.getEncoder().encodeToString(first)));
        JsonNode preview = MAPPER.readTree(preview(valid, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(1, preview.path("collections").path("pilotImages").path("create").intValue());
        assertEquals(0, preview.path("collections").path("pilotImages").path("update").intValue());
        JsonNode imported = MAPPER.readTree(importFile(valid, token, preview.path("previewToken").asText())
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, imported.path("collections").path("pilotImages").path("create").intValue());
        JsonNode exported = exportedSnapshot(token);
        JsonNode record = findByKey(exported.path("pilotImages"), imageKey);
        assertEquals(pilotKey, record.path("pilotKey").asText());
        assertTrue(record.path("pilotKey").isTextual());
        assertTrue(java.util.Arrays.equals(first,
                Base64.getDecoder().decode(record.path("imageBase64").asText())));
        PilotImage stored = pilotImages.findAll().stream()
                .filter(row -> row.getTransferKey().equals(imageKey)).findFirst().orElseThrow();
        assertTrue(java.util.Arrays.equals(first, stored.getContent()));

        byte[] second = normalizedTestImage(0x993366);
        assertFalse(java.util.Arrays.equals(first, second));
        String updated = pilotImageSnapshot(pilotKey, List.of(pilotRecord(pilotKey, "Pilot image roundtrip")),
                pilotImageRecord(imageKey, pilotKey, Base64.getEncoder().encodeToString(second)));
        JsonNode updatePreview = MAPPER.readTree(preview(updated, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(1, updatePreview.path("collections").path("pilotImages").path("update").intValue());
        assertEquals(0, updatePreview.path("collections").path("pilotImages").path("create").intValue());
        JsonNode updateImported = MAPPER.readTree(importFile(updated, token,
                        updatePreview.path("previewToken").asText())
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, updateImported.path("collections").path("pilotImages").path("update").intValue());
        JsonNode reExported = exportedSnapshot(token);
        assertTrue(java.util.Arrays.equals(second, Base64.getDecoder().decode(
                findByKey(reExported.path("pilotImages"), imageKey).path("imageBase64").asText())));

        ObjectNode conflictRoot = (ObjectNode) MAPPER.readTree(updated);
        ((com.fasterxml.jackson.databind.node.ArrayNode) conflictRoot.path("pilotImages")).get(0)
                .deepCopy();
        ObjectNode conflictRecord = MAPPER.createObjectNode();
        conflictRecord.put("key", "different-pilot-image-" + key);
        conflictRecord.put("pilotKey", pilotKey);
        conflictRecord.put("imageBase64", Base64.getEncoder().encodeToString(second));
        ((com.fasterxml.jackson.databind.node.ArrayNode) conflictRoot.path("pilotImages")).removeAll();
        ((com.fasterxml.jackson.databind.node.ArrayNode) conflictRoot.path("pilotImages")).add(conflictRecord);
        String conflict = MAPPER.writeValueAsString(conflictRoot);
        JsonNode beforeConflict = exportedSnapshot(token);
        long auditsBeforeConflict = audits.count();
        preview(conflict, token).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"));
        importFile(conflict, token, "unused-preview-token").andExpect(status().isConflict());
        assertEquals(beforeConflict, exportedSnapshot(token));
        assertEquals(auditsBeforeConflict, audits.count());
    }

    @Test
    void legacyBackupOmittingPilotImagesIsAcceptedAndPreservesMergeAndClearsOnReplace() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String key = "t30-legacy-pilot-image-" + UUID.randomUUID();
        String pilotKey = "pilot-" + key;
        String imageKey = "pilot-image-" + key;
        byte[] normalized = normalizedTestImage(0x4477aa);
        String initial = pilotImageSnapshot(pilotKey, List.of(pilotRecord(pilotKey, "Legacy image pilot")),
                pilotImageRecord(imageKey, pilotKey, Base64.getEncoder().encodeToString(normalized)));
        JsonNode initialPreview = MAPPER.readTree(preview(initial, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        importFile(initial, token, initialPreview.path("previewToken").asText())
                .andExpect(status().isOk());
        Long pilotId = jdbcTemplate.queryForObject(
                "select id from pilots where transfer_key = ?", Long.class, pilotKey);

        JsonNode beforeLegacy = exportedSnapshot(token);
        int imagesBeforeLegacy = beforeLegacy.path("pilotImages").size();
        ObjectNode legacy = (ObjectNode) beforeLegacy.deepCopy();
        legacy.remove("pilotImages");
        ObjectNode newPilot = MAPPER.createObjectNode();
        String newPilotKey = "legacy-new-pilot-" + key;
        newPilot.put("key", newPilotKey);
        newPilot.put("name", "Legacy new pilot");
        newPilot.putNull("description");
        newPilot.putNull("registration");
        newPilot.putArray("managerKeys");
        ((com.fasterxml.jackson.databind.node.ArrayNode) legacy.path("pilots")).add(newPilot);
        String legacyInput = MAPPER.writeValueAsString(legacy);

        JsonNode mergePreview = MAPPER.readTree(preview(legacyInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(0, mergePreview.path("collections").path("pilotImages").path("create").intValue());
        assertEquals(0, mergePreview.path("collections").path("pilotImages").path("update").intValue());
        importFile(legacyInput, token, mergePreview.path("previewToken").asText())
                .andExpect(status().isOk());
        JsonNode merged = exportedSnapshot(token);
        assertEquals(imagesBeforeLegacy, merged.path("pilotImages").size());
        assertTrue(java.util.Arrays.equals(normalized, Base64.getDecoder().decode(
                findByKey(merged.path("pilotImages"), imageKey).path("imageBase64").asText())));
        assertNotNull(findByKey(merged.path("pilots"), newPilotKey));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "select count(*) from pilot_images where pilot_id = "
                        + "(select id from pilots where transfer_key = ?)", Long.class, newPilotKey));
        byte[] served = mockMvc.perform(get("/api/pilots/{id}/image", pilotId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(java.util.Arrays.equals(normalized, served));

        JsonNode replacePreview = MAPPER.readTree(replacePreview(legacyInput, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(imagesBeforeLegacy,
                replacePreview.path("replacement").path("pilotImages").path("existing").intValue());
        assertEquals(0, replacePreview.path("replacement").path("pilotImages").path("incoming").intValue());
        JsonNode replaceResponse = MAPPER.readTree(replaceImport(legacyInput, token,
                        replacePreview.path("previewToken").asText(), true)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(imagesBeforeLegacy,
                replaceResponse.path("replacement").path("pilotImages").path("existing").intValue());
        assertEquals(0, replaceResponse.path("replacement").path("pilotImages").path("incoming").intValue());
        String restoredToken = login("snapshot-admin", PASSWORD);
        JsonNode replaced = exportedSnapshot(restoredToken);
        assertEquals(0, replaced.path("pilotImages").size());
        Long restoredPilotId = jdbcTemplate.queryForObject(
                "select id from pilots where transfer_key = ?", Long.class, pilotKey);
        byte[] placeholder = mockMvc.perform(get("/api/pilots/{id}/image", restoredPilotId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(restoredToken)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType("image/svg+xml"))
                .andReturn().getResponse().getContentAsByteArray();
        try (java.io.InputStream input = new ClassPathResource("pilot-images/default.svg").getInputStream()) {
            assertTrue(java.util.Arrays.equals(input.readAllBytes(), placeholder));
        }
    }

    @Test
    void invalidPilotImageRecordsAreRejectedAtomically() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String key = "t30-invalid-pilot-image-" + UUID.randomUUID();
        String pilotKey = "pilot-" + key;
        byte[] normalized = normalizedTestImage(0x669933);
        String validBase64 = Base64.getEncoder().encodeToString(normalized);
        List<String> pilotRecords = List.of(pilotRecord(pilotKey, "Invalid image pilot"));
        String duplicateKeys = pilotImageSnapshot(pilotKey, pilotRecords,
                pilotImageRecord("duplicate-" + key, pilotKey, validBase64) + ","
                        + pilotImageRecord("duplicate-" + key, pilotKey, validBase64));
        String unresolvedPilot = pilotImageSnapshot(pilotKey, pilotRecords,
                pilotImageRecord("image-" + key, "missing-pilot-" + key, validBase64));
        String malformedBase64 = pilotImageSnapshot(pilotKey, pilotRecords,
                pilotImageRecord("image-" + key, pilotKey, "not-base64"));
        String missingContent = pilotImageSnapshot(pilotKey, pilotRecords,
                "{\"key\":\"image-" + key + "\",\"pilotKey\":\"" + pilotKey + "\"}");
        String nonPng = pilotImageSnapshot(pilotKey, pilotRecords,
                pilotImageRecord("image-" + key, pilotKey,
                        Base64.getEncoder().encodeToString("not a png".getBytes(StandardCharsets.UTF_8))));
        BufferedImage source = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(source, "jpeg", jpeg));
        byte[] nonNormalized = jpeg.toByteArray();
        assertFalse(java.util.Arrays.equals(nonNormalized, imageProcessor.normalize(nonNormalized)));
        String nonCanonical = pilotImageSnapshot(pilotKey, pilotRecords,
                pilotImageRecord("image-" + key, pilotKey,
                        Base64.getEncoder().encodeToString(nonNormalized)));
        byte[] overLimit = Arrays.copyOf(normalized, (int) ModelImageProcessor.MAX_UPLOAD_BYTES + 1);
        String overLimitDocument = pilotImageSnapshot(pilotKey, pilotRecords,
                pilotImageRecord("image-" + key, pilotKey,
                        Base64.getEncoder().encodeToString(overLimit)));
        List<String> invalid = List.of(duplicateKeys, unresolvedPilot, malformedBase64, missingContent,
                nonPng, nonCanonical, overLimitDocument);
        JsonNode before = exportedSnapshot(token);
        long auditsBefore = audits.count();
        String previewToken = MAPPER.readTree(preview(emptySnapshot(1), token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
        for (String content : invalid) {
            preview(content, token).andExpect(status().isBadRequest());
            importFile(content, token, previewToken).andExpect(status().isBadRequest());
            assertEquals(before, exportedSnapshot(token));
            assertEquals(auditsBefore, audits.count());
        }
    }

    @Test
    void addingChangingOrRemovingAPilotImageInvalidatesAStalePreviewToken() throws Exception {
        String token = login("snapshot-admin", PASSWORD);
        String pilotJson = mockMvc.perform(post("/api/pilots")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Stale image pilot\",\"description\":null,\"registration\":null}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long pilotId = MAPPER.readTree(pilotJson).path("id").longValue();
        String empty = emptySnapshot(1);
        byte[] first = normalizedUploadBytes(3, 2, 0x1177aa);
        byte[] second = normalizedUploadBytes(4, 3, 0xaa7711);
        assertFalse(java.util.Arrays.equals(first, second));

        String addToken = MAPPER.readTree(preview(empty, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/pilots/{id}/image", pilotId)
                        .file(new MockMultipartFile("file", "first.png", "image/png", first))
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        JsonNode afterAdd = exportedSnapshot(token);
        long auditsAfterAdd = audits.count();
        importFile(empty, token, addToken).andExpect(status().isConflict());
        assertEquals(afterAdd, exportedSnapshot(token));
        assertEquals(auditsAfterAdd, audits.count());

        String changeToken = MAPPER.readTree(preview(empty, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/pilots/{id}/image", pilotId)
                        .file(new MockMultipartFile("file", "second.png", "image/png", second))
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        JsonNode afterChange = exportedSnapshot(token);
        long auditsAfterChange = audits.count();
        importFile(empty, token, changeToken).andExpect(status().isConflict());
        assertEquals(afterChange, exportedSnapshot(token));
        assertEquals(auditsAfterChange, audits.count());

        String removeToken = MAPPER.readTree(preview(empty, token).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("previewToken").asText();
        mockMvc.perform(delete("/api/pilots/{id}/image", pilotId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        JsonNode afterRemove = exportedSnapshot(token);
        long auditsAfterRemove = audits.count();
        importFile(empty, token, removeToken).andExpect(status().isConflict());
        assertEquals(afterRemove, exportedSnapshot(token));
        assertEquals(auditsAfterRemove, audits.count());
    }

    private byte[] normalizedTestImage(int color) throws Exception {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, color);
        image.setRGB(1, 0, color ^ 0x111111);
        image.setRGB(0, 1, color ^ 0x222222);
        image.setRGB(1, 1, color ^ 0x333333);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", output));
        return imageProcessor.normalize(output.toByteArray());
    }

    private byte[] normalizedUploadBytes(int width, int height, int color) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                image.setRGB(x, y, color + x * 13 + y * 7);
            }
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", output));
        return imageProcessor.normalize(output.toByteArray());
    }

    private String pilotImageSnapshot(String pilotKey, List<String> pilotsJson, String pilotImagesJson) {
        return emptySnapshot(1)
                .replace("\"pilots\":[]", "\"pilots\":[" + String.join(",", pilotsJson) + "]")
                .replace("\"pilotImages\":[]", "\"pilotImages\":[" + pilotImagesJson + "]");
    }

    private String pilotRecord(String key, String name) {
        return "{\"key\":\"" + key + "\",\"name\":\"" + name
                + "\",\"description\":null,\"registration\":null,\"managerKeys\":[]}";
    }

    private String pilotImageRecord(String key, String pilotKey, String imageBase64) {
        return "{\"key\":\"" + key + "\",\"pilotKey\":\"" + pilotKey
                + "\",\"imageBase64\":\"" + imageBase64 + "\"}";
    }

    private String emptySnapshot(int version) {
        return "{\"formatVersion\":" + version
                + ",\"users\":[],\"pilots\":[],\"models\":[],\"batteries\":[],\"airfields\":[],\"flights\":[],"
                + "\"charges\":[],\"maintenanceEntries\":[],\"modelImages\":[],\"pilotImages\":[],"
                + "\"comments\":[],\"auditEntries\":[],\"historicalTargets\":[]}";
    }

    private String imageSnapshot(String key, String imageBase64) {
        String pilotKey = "pilot-" + key;
        String modelKey = "model-" + key;
        return "{\"formatVersion\":1,\"users\":[],"
                + "\"pilots\":[{\"key\":\"" + pilotKey + "\",\"name\":\"Synthetic Pilot\","
                + "\"description\":null,\"registration\":null,\"managerKeys\":[]}],"
                + "\"models\":[{\"key\":\"" + modelKey + "\",\"name\":\"Synthetic Model\","
                + "\"buildDate\":null,\"type\":\"PLANE\",\"status\":\"READY\","
                + "\"pilotKeys\":[\"" + pilotKey + "\"],\"batteryCompatibility\":null}],"
                + "\"batteries\":[],\"airfields\":[],\"flights\":[],\"charges\":[],"
                + "\"maintenanceEntries\":[],\"modelImages\":[{\"key\":\"image-" + key
                + "\",\"modelKey\":\"" + modelKey + "\",\"imageBase64\":\"" + imageBase64 + "\"}],"
                + "\"pilotImages\":[],\"comments\":[],\"auditEntries\":[],\"historicalTargets\":[]}";
    }

    private String duplicateBatteryReferenceSnapshot(String key) {
        String pilotKey = "pilot-" + key;
        String modelKey = "model-" + key;
        String batteryKey = "battery-" + key;
        String airfieldKey = "airfield-" + key;
        return "{\"formatVersion\":1,\"users\":[],"
                + "\"pilots\":[{\"key\":\"" + pilotKey + "\",\"name\":\"Synthetic Pilot\","
                + "\"description\":null,\"registration\":null,\"managerKeys\":[]}],"
                + "\"models\":[{\"key\":\"" + modelKey + "\",\"name\":\"Synthetic Model\","
                + "\"buildDate\":null,\"type\":\"PLANE\",\"status\":\"READY\","
                + "\"pilotKeys\":[\"" + pilotKey + "\"],\"batteryCompatibility\":null}],"
                + "\"batteries\":[{\"key\":\"" + batteryKey + "\",\"pilotKeys\":[\"" + pilotKey
                + "\"],\"name\":\"Synthetic Battery\",\"cellCount\":2,\"capacity\":2200.00,"
                + "\"cRating\":45.00,\"weightGrams\":null,\"cycles\":0,\"purchaseDate\":\"2025-01-01\","
                + "\"status\":\"ACTIVE\"}],"
                + "\"airfields\":[{\"key\":\"" + airfieldKey + "\",\"name\":\"Synthetic Airfield\","
                + "\"latitude\":0,\"longitude\":0}],"
                + "\"flights\":[{\"key\":\"flight-" + key + "\",\"pilotKey\":\"" + pilotKey
                + "\",\"airfieldKey\":\"" + airfieldKey + "\",\"modelKey\":\"" + modelKey
                + "\",\"batteryKeys\":[\"" + batteryKey + "\",\"" + batteryKey
                + "\"],\"takeoffAt\":\"2025-01-01T10:00:00Z\",\"durationSeconds\":60,"
                + "\"event\":null,\"batteryConnectionMode\":\"SERIES\"}],"
                + "\"charges\":[],\"maintenanceEntries\":[],\"modelImages\":[],\"pilotImages\":[],"
                + "\"comments\":[],\"auditEntries\":[],\"historicalTargets\":[]}";
    }

    private String duplicateManagerReferenceSnapshot(String passwordHash) {
        String key = "duplicate-manager-" + UUID.randomUUID();
        return emptySnapshot(1).replace("\"users\":[]", "\"users\":[{\"key\":\"user-" + key
                + "\",\"username\":\"manager-" + key + "\",\"passwordHash\":\"" + passwordHash
                + "\",\"role\":\"PILOT\"}]")
                .replace("\"pilots\":[]", "\"pilots\":[{\"key\":\"pilot-" + key
                        + "\",\"name\":\"Duplicate manager pilot\",\"description\":null,\"registration\":null,"
                        + "\"managerKeys\":[\"user-" + key + "\",\"user-" + key + "\"]}]");
    }

    private String duplicateModelPilotReferenceSnapshot(String passwordHash) {
        String key = "duplicate-model-pilot-" + UUID.randomUUID();
        return emptySnapshot(1).replace("\"users\":[]", "\"users\":[{\"key\":\"user-" + key
                + "\",\"username\":\"manager-" + key + "\",\"passwordHash\":\"" + passwordHash
                + "\",\"role\":\"PILOT\"}]")
                .replace("\"pilots\":[]", "\"pilots\":[{\"key\":\"pilot-" + key
                        + "\",\"name\":\"Duplicate model pilot\",\"description\":null,\"registration\":null,"
                        + "\"managerKeys\":[\"user-" + key + "\"]}]")
                .replace("\"models\":[]", "\"models\":[{\"key\":\"model-" + key
                        + "\",\"name\":\"Duplicate model\",\"buildDate\":null,\"type\":\"PLANE\","
                        + "\"status\":\"READY\",\"pilotKeys\":[\"pilot-" + key + "\",\"pilot-" + key
                        + "\"],\"batteryCompatibility\":null}]");
    }

    private String danglingFlightSnapshot(String key) {
        String input = duplicateBatteryReferenceSnapshot(key);
        String batteryKey = "battery-" + key;
        return input.replace("\"batteryKeys\":[\"" + batteryKey + "\",\"" + batteryKey
                + "\"]", "\"batteryKeys\":[\"missing-battery\"]");
    }

    private String danglingHistorySnapshot(String key) {
        return emptySnapshot(1).replace("\"comments\":[]", "\"comments\":[{\"key\":\"comment-" + key
                + "\",\"targetType\":\"MODEL\",\"targetKey\":\"missing-target-" + key
                + "\",\"authorUsername\":\"synthetic-author\",\"text\":\"synthetic comment\","
                + "\"createdAt\":\"2025-01-01T00:00:00Z\"}]");
    }

    private String completeSnapshot(String key, String passwordHash, String imageBase64) {
        String pilotUserKey = "user-" + key;
        String pilotKey = "pilot-" + key;
        String modelKey = "model-" + key;
        String batteryKey = "battery-" + key;
        String airfieldKey = "airfield-" + key;
        String removedKey = "removed-model-" + key;
        return "{\"formatVersion\":1,"
                + "\"users\":[{\"key\":\"" + pilotUserKey + "\",\"username\":\"roundtrip-" + key
                + "\",\"name\":\"roundtrip-" + key + "\",\"email\":null,\"passwordHash\":\"" + passwordHash
                + "\",\"role\":\"PILOT\"}],"
                + "\"pilots\":[{\"key\":\"" + pilotKey + "\",\"name\":\"Roundtrip Pilot\","
                + "\"description\":\"source pilot description\",\"registration\":null,"
                + "\"managerKeys\":[\"" + pilotUserKey + "\"]}],"
                + "\"models\":[{\"key\":\"" + modelKey + "\",\"name\":\"Roundtrip Model\","
                + "\"buildDate\":\"2020-02-03\",\"type\":\"PLANE\",\"status\":\"READY\","
                + "\"pilotKeys\":[\"" + pilotKey + "\"],\"batteryCompatibility\":null,"
                + "\"wingspanMm\":null,\"lengthMm\":null,\"weightGrams\":null,"
                + "\"manufacturer\":null,\"sourceUrl\":null,\"notes\":null}],"
                + "\"batteries\":[{\"key\":\"" + batteryKey + "\",\"pilotKeys\":[\"" + pilotKey
                + "\"],\"name\":\"Roundtrip Battery\",\"cellCount\":2,\"capacity\":2200.00,"
                + "\"cRating\":45.00,\"chargeCRating\":null,\"maxDischargeCRating\":null,"
                + "\"manufacturer\":null,\"batteryType\":null,"
                + "\"weightGrams\":145.25,\"cycles\":17,\"purchaseDate\":\"2020-03-04\","
                + "\"status\":\"ACTIVE\"}],"
                + "\"airfields\":[{\"key\":\"airfield-" + key + "\",\"name\":\"Roundtrip Field\","
                + "\"latitude\":42.25,\"longitude\":-73.5,\"elevationMeters\":null,"
                + "\"types\":[],\"websiteUrl\":null,\"madbId\":null,"
                + "\"ownerPilotKey\":\"" + pilotKey + "\",\"visibility\":\"PRIVATE\"}],"
                + "\"flights\":[{\"key\":\"flight-" + key + "\",\"pilotKey\":\"" + pilotKey
                + "\",\"airfieldKey\":\"airfield-" + key + "\",\"modelKey\":\"" + modelKey
                + "\",\"batteryKeys\":[\"" + batteryKey + "\"],\"takeoffAt\":\"2024-06-07T08:09:10Z\","
                + "\"durationSeconds\":240,\"takeoffLandingCount\":13,\"event\":\"source flight\","
                + "\"batteryConnectionMode\":\"SERIES\",\"purpose\":null,\"weather\":null,"
                + "\"temperatureCelsius\":null,\"windSpeedKmh\":null,\"windGustKmh\":null,"
                + "\"windDirectionDegrees\":null,\"airPressureHpa\":null,\"humidityPercent\":null,"
                + "\"sunDurationSeconds\":null,\"weatherCategory\":null,\"energyUsedWh\":null,"
                + "\"fuelUsedMl\":null,\"motorRunTimeSeconds\":null}],"
                + "\"charges\":[{\"key\":\"charge-" + key + "\",\"batteryKey\":\"" + batteryKey
                + "\",\"chargedAt\":\"2024-06-07T08:10:00Z\",\"capacityCharged\":750.00,"
                + "\"cellVoltages\":[3.710,3.720],\"cellResistances\":[0.001000001,0.002000002]}],"
                + "\"maintenanceEntries\":[{\"key\":\"maintenance-" + key + "\",\"modelKey\":\"" + modelKey
                + "\",\"date\":\"2024-05-06\",\"testEntry\":true}],"
                + "\"modelImages\":[{\"key\":\"image-" + key + "\",\"modelKey\":\"" + modelKey
                + "\",\"imageBase64\":\"" + imageBase64 + "\"}],"
                + "\"pilotImages\":[{\"key\":\"pilot-image-" + key + "\",\"pilotKey\":\"" + pilotKey
                + "\",\"imageBase64\":\"" + imageBase64 + "\"}],"
                + "\"comments\":[{\"key\":\"comment-" + key + "\",\"targetType\":\"MODEL\","
                + "\"targetKey\":\"" + removedKey + "\",\"authorUsername\":\"source-author\","
                + "\"text\":\"source comment\",\"createdAt\":\"2024-06-08T09:10:11Z\"}],"
                + "\"auditEntries\":[{\"key\":\"audit-" + key + "\",\"targetType\":\"MODEL\","
                + "\"targetKey\":\"" + removedKey + "\",\"actorUsername\":\"source-actor\","
                + "\"action\":\"SOURCE_ACTION\",\"summary\":\"source summary\","
                + "\"createdAt\":\"2024-06-08T09:11:12Z\"}],"
                + "\"historicalTargets\":[{\"type\":\"MODEL\",\"key\":\"" + removedKey
                + "\",\"removed\":true}]}";
    }

    private JsonNode exportedSnapshot(String token) throws Exception {
        String snapshot = mockMvc.perform(get("/api/data-transfers/backup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(snapshot);
    }

    private JsonNode findByKey(JsonNode records, String key) {
        return java.util.stream.StreamSupport.stream(records.spliterator(), false)
                .filter(row -> row.path("key").asText().equals(key)).findFirst().orElseThrow();
    }

    private long countByKey(JsonNode records, String key) {
        return java.util.stream.StreamSupport.stream(records.spliterator(), false)
                .filter(row -> row.path("key").asText().equals(key)).count();
    }

    private Set<String> typedKeys(JsonNode records, boolean historicalTargets) {
        Set<String> keys = new HashSet<>();
        records.forEach(record -> keys.add(historicalTargets
                ? record.path("type").asText() + ":" + record.path("key").asText()
                : record.path("key").asText()));
        return keys;
    }

    private Map<String, Long> recordIdsForSnapshot(String key) {
        return Map.ofEntries(
                Map.entry("user", idByTransferKey(users.findAll(), "user-" + key)),
                Map.entry("pilot", idByTransferKey(pilots.findAll(), "pilot-" + key)),
                Map.entry("model", idByTransferKey(models.findAll(), "model-" + key)),
                Map.entry("battery", idByTransferKey(batteries.findAll(), "battery-" + key)),
                Map.entry("airfield", idByTransferKey(airfields.findAll(), "airfield-" + key)),
                Map.entry("flight", idByTransferKey(flights.findAll(), "flight-" + key)),
                Map.entry("charge", idByTransferKey(charges.findAll(), "charge-" + key)),
                Map.entry("maintenance", idByTransferKey(maintenance.findAll(), "maintenance-" + key)),
                Map.entry("image", idByTransferKey(images.findAll(), "image-" + key)),
                Map.entry("pilotImage", idByTransferKey(pilotImages.findAll(), "pilot-image-" + key)),
                Map.entry("comment", idByTransferKey(comments.findAll(), "comment-" + key)),
                Map.entry("audit", idByTransferKey(audits.findAll(), "audit-" + key)));
    }

    private long idByTransferKey(List<? extends BaseEntity> records, String key) {
        return records.stream().filter(record -> record.getTransferKey().equals(key))
                .findFirst().orElseThrow().getId();
    }

    private org.springframework.test.web.servlet.ResultActions preview(String content, String token) throws Exception {
        return mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(content))
                .param("mode", "merge").header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private org.springframework.test.web.servlet.ResultActions replacePreview(String content, String token)
            throws Exception {
        return mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(content))
                .param("mode", "replace").header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private org.springframework.test.web.servlet.ResultActions replaceImport(String content, String token,
            String previewToken, boolean confirmation) throws Exception {
        return importMode(content, token, previewToken, "replace", confirmation);
    }

    private org.springframework.test.web.servlet.ResultActions importMode(String content, String token,
            String previewToken, String mode, boolean confirmation) throws Exception {
        return mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(content))
                .param("mode", mode).param("previewToken", previewToken)
                .param("confirmReplace", Boolean.toString(confirmation))
                .header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private org.springframework.test.web.servlet.ResultActions preview(byte[] content, String token) throws Exception {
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
        return file(content.getBytes(StandardCharsets.UTF_8));
    }

    private MockMultipartFile file(byte[] content) {
        return new MockMultipartFile("file", "snapshot.json", MediaType.APPLICATION_JSON_VALUE, content);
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

    private void ensureSnapshotAdmin() {
        if (users.findByUsername("snapshot-admin").isEmpty()) {
            UserAccount admin = new UserAccount("snapshot-admin", passwordEncoder.encode(PASSWORD), UserRole.ADMIN);
            admin.setTransferKey("snapshot-admin-key");
            users.saveAndFlush(admin);
        }
    }

    private JsonNode withCompleteShareSets(JsonNode snapshot) {
        JsonNode copy = snapshot.deepCopy();
        copy.path("airfields").forEach(field ->
                completeLegacyAirfield((com.fasterxml.jackson.databind.node.ObjectNode) field));
        return copy;
    }

    private void completeLegacyAirfield(com.fasterxml.jackson.databind.node.ObjectNode field) {
        field.putArray("sharedPilotKeys");
        if (!field.has("aeroclub")) {
            field.putNull("aeroclub");
        }
    }

    private AircraftModel saveBackupModel(Pilot pilot, String name, ModelStatus status) {
        return models.saveAndFlush(new AircraftModel(pilot, name, LocalDate.of(2024, 2, 3), status,
                ModelType.PLANE));
    }

    private void assertBackupModelFieldSets(JsonNode snapshot) {
        assertTrue(snapshot.path("models").isArray(), "models must be an array");
        Set<String> expected = Set.of("key", "name", "buildDate", "type", "status", "pilotKeys",
                "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                "sourceUrl", "notes");
        for (JsonNode record : snapshot.path("models")) {
            Set<String> fields = new HashSet<>();
            record.fieldNames().forEachRemaining(fields::add);
            assertEquals(expected, fields, "Model backup record fields");
        }
    }

    private Set<String> modelStatuses(JsonNode snapshot) {
        Set<String> statuses = new HashSet<>();
        snapshot.path("models").forEach(record -> statuses.add(record.path("status").asText()));
        return statuses;
    }
}
