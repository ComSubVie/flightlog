package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryImportService;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.battery.ChargeRepository;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockPart;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.RequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=battery-import-admin",
        "flightlog.bootstrap-admin.password=SyntheticBatteryImportAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:battery-import-tests;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class BatteryImportApiTest {
    private static final String ADMIN_USERNAME = "battery-import-admin";
    private static final String ADMIN_PASSWORD = "SyntheticBatteryImportAdmin2026!";
    private static final String USER_PASSWORD = "SyntheticBatteryImportUser2026!";
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private BatteryRepository batteryRepository;
    @Autowired
    private ChargeRepository chargeRepository;
    @Autowired
    private PilotRepository pilotRepository;
    @Autowired
    private UserAccountRepository userAccountRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void clearData() {
        jdbc.update("delete from audit_entries");
        jdbc.update("delete from charge_cell_voltages");
        jdbc.update("delete from charge_cell_resistances");
        jdbc.update("delete from charges");
        jdbc.update("delete from flight_batteries");
        jdbc.update("delete from battery_pilots");
        jdbc.update("delete from batteries");
        jdbc.update("delete from pilot_managers");
        jdbc.update("delete from pilots");
    }

    @Test
    void batteryExportFormatsAndBackupDocumentsOmitDerivedHealthFields() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        UserAccount manager = createUser("export-manager", UserRole.PILOT);
        Pilot pilot = createPilot("Export pilot", manager);
        Battery battery = createBattery("export-battery", pilot, List.of(pilot),
                "Export pack", 2, "1500", 1, BatteryStatus.ACTIVE);
        createCharge("export-charge", battery, "2025-01-01T00:00:00Z", "750",
                List.of("3.7", "3.8"), List.of("11", "12"));
        String batteryId = Long.toString(battery.getId());
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder chargeRequest = post(
                "/api/batteries/{id}/charges", battery.getId());
        assertEquals(201, mockMvc.perform(chargeRequest.header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"chargedAt":"2025-01-02T00:00:00Z","capacityCharged":750,
                         "cellVoltages":[3.7,3.8],"cellResistances":[11,12]}
                        """)).andReturn().getResponse().getStatus());
        assertNotNull(batteryRepository.findById(Long.parseLong(batteryId)).orElseThrow().getHealthScore());

        byte[] json = exportBytes(admin, "json");
        JsonNode jsonDocument = MAPPER.readTree(json);
        assertNoHealthFields(jsonDocument.path("batteries"), jsonDocument.path("charges"));
        assertFalse(new String(json, StandardCharsets.UTF_8).contains("healthScore"));

        String csv = new String(exportBytes(admin, "csv"), StandardCharsets.UTF_8);
        assertFalse(csv.toLowerCase(java.util.Locale.ROOT).contains("health"));
        assertFalse(csv.startsWith("\uFEFF"));

        assertNoHealthInSqlite(exportBytes(admin, "sqlite"));
        assertNoHealthInXlsx(exportBytes(admin, "xlsx"));

        String backup = mockMvc.perform(get("/api/data-transfers/backup")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode backupDocument = MAPPER.readTree(backup);
        assertNoHealthFields(backupDocument.path("batteries"), backupDocument.path("charges"));
        assertFalse(backup.contains("healthScore"));
    }

    private byte[] exportBytes(String token, String format) throws Exception {
        return mockMvc.perform(get("/api/battery-transfers/export").param("format", format)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    }

    private void assertNoHealthFields(JsonNode batteries, JsonNode charges) {
        for (JsonNode battery : batteries) {
            for (String name : List.of("health", "healthScore", "healthStatus", "healthTrend",
                    "healthAlgorithmVersion")) {
                assertFalse(battery.has(name), "battery export contains " + name);
            }
        }
        for (JsonNode charge : charges) {
            for (String name : List.of("health", "healthScore", "healthAlgorithmVersion")) {
                assertFalse(charge.has(name), "charge export contains " + name);
            }
        }
    }

    private void assertNoHealthInSqlite(byte[] content) throws Exception {
        Path file = Files.createTempFile("battery-health-export-", ".sqlite");
        try {
            Files.write(file, content);
            try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
                    Statement statement = connection.createStatement()) {
                for (String table : List.of("batteries", "charges", "battery_pilots")) {
                    try (ResultSet columns = statement.executeQuery("pragma table_info(" + table + ")")) {
                        while (columns.next()) {
                            String column = columns.getString("name");
                            assertFalse(column.toLowerCase(java.util.Locale.ROOT).contains("health"),
                                    table + " contains " + column);
                        }
                    }
                }
                try (ResultSet rows = statement.executeQuery("select * from batteries")) {
                    while (rows.next()) {
                        for (int index = 1; index <= rows.getMetaData().getColumnCount(); index++) {
                            Object value = rows.getObject(index);
                            if (value != null) {
                                assertFalse(value.toString().contains("health"));
                            }
                        }
                    }
                }
            }
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private void assertNoHealthInXlsx(byte[] content) throws Exception {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            ZipEntry entry;
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            while ((entry = zip.getNextEntry()) != null) {
                buffer.reset();
                zip.transferTo(buffer);
                String text = buffer.toString(StandardCharsets.UTF_8);
                assertFalse(text.toLowerCase(java.util.Locale.ROOT).contains("health"),
                        "XLSX entry " + entry.getName() + " contains health");
            }
        }
    }

    @Test
    void previewAndMergeJsonBatteriesAndChargesWithDefaultsOverridesAndNoOps() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        UserAccount manager = createUser("merge-manager", UserRole.PILOT);
        Pilot pilotA = createPilot("Managed A", manager);
        Pilot pilotB = createPilot("Managed B", manager);
        Battery existing = createBattery("battery-existing", pilotA, List.of(pilotA),
                "Old pack", 3, "1500", 2, BatteryStatus.ACTIVE);
        Battery absent = createBattery("battery-absent", pilotA, List.of(pilotA, pilotB),
                "Absent pack", 2, "2000", 5, BatteryStatus.ACTIVE);
        Charge existingCharge = createCharge("charge-existing", absent, "2025-01-01T00:00:00Z",
                "100", List.of("3.5", "3.6"), null);
        Charge noOpCharge = createCharge("charge-noop", absent, "2025-01-02T00:00:00Z",
                "200", List.of("3.6", "3.7"), null);
        Charge absentCharge = createCharge("charge-absent", absent, "2025-01-03T00:00:00Z",
                "300", List.of("3.6", "3.7"), null);

        ObjectNode document = document(
                List.of(batteryNode("battery-existing", "Updated pack", 2, "2300",
                                "25", "3.5", "45.5", " New Mfr ", "LiPo", "150.5", 9,
                                "2024-05-06", "RETIRED", List.of("pilot-unknown-key")),
                        batteryNode("battery-new", "New pack", 2, "1100",
                                "20", null, null, null, "LiIon", null, 4, null, "ACTIVE", List.of()),
                        batteryNode("battery-absent", "Absent pack", 2, "2000",
                                null, null, null, null, null, null, 5, null, "ACTIVE", List.of())),
                List.of(chargeNode("charge-existing", "battery-existing", "2025-06-07T08:09:10Z",
                                "1234.5", List.of("3.7", "3.8"), List.of("11", "12")),
                        chargeNode("charge-new", "battery-new", "2025-06-08T08:09:10Z",
                                "500", List.of("3.8", "3.9"), null),
                        chargeNode("charge-noop", "battery-absent", "2025-01-02T00:00:00Z",
                                "200", List.of("3.6", "3.7"), null)));
        byte[] file = MAPPER.writeValueAsBytes(document);
        String assignments = "{\"battery-new\":[" + pilotB.getId() + "]}";
        String preview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, file,
                        "batteries.json", "application/json", "json",
                        List.of(pilotA.getId(), pilotB.getId()), assignments, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previewToken").isString())
                .andExpect(jsonPath("$.counts.batteries.create").value(1))
                .andExpect(jsonPath("$.counts.batteries.update").value(1))
                .andExpect(jsonPath("$.counts.batteries.noOp").value(1))
                .andExpect(jsonPath("$.counts.charges.create").value(1))
                .andExpect(jsonPath("$.counts.charges.update").value(1))
                .andExpect(jsonPath("$.counts.charges.noOp").value(1))
                .andReturn().getResponse().getContentAsString();
        JsonNode previewJson = MAPPER.readTree(preview);
        String token = previewJson.path("previewToken").asText();
        JsonNode previewBatteries = previewJson.path("batteries");
        assertEquals(3, previewBatteries.size());
        assertPreviewBattery(previewBatteries.get(0), "battery-existing", "Updated pack", "update",
                List.of(pilotA.getId()), List.of(pilotA.getName()));
        assertPreviewBattery(previewBatteries.get(1), "battery-new", "New pack", "create",
                List.of(), List.of());
        assertPreviewBattery(previewBatteries.get(2), "battery-absent", "Absent pack", "noOp",
                List.of(pilotA.getId(), pilotB.getId()), List.of(pilotA.getName(), pilotB.getName()));
        assertEquals(2, batteryRepository.count());
        assertEquals(3, chargeRepository.count());
        assertEquals(0, auditCount());
        assertNull(batteryRepository.findById(existing.getId()).orElseThrow().getHealthAlgorithmVersion());
        assertNull(chargeRepository.findById(existingCharge.getId()).orElseThrow().getHealthAlgorithmVersion());
        assertNull(chargeRepository.findById(noOpCharge.getId()).orElseThrow().getHealthAlgorithmVersion());

        mockMvc.perform(importRequest("/api/battery-transfers/import", admin, file, "batteries.json",
                        "application/json", "json", List.of(pilotA.getId(), pilotB.getId()), assignments, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.create").value(1))
                .andExpect(jsonPath("$.counts.batteries.update").value(1))
                .andExpect(jsonPath("$.counts.batteries.noOp").value(1))
                .andExpect(jsonPath("$.counts.charges.create").value(1))
                .andExpect(jsonPath("$.counts.charges.update").value(1))
                .andExpect(jsonPath("$.counts.charges.noOp").value(1));

        batteryRepository.flush();
        chargeRepository.flush();
        Battery merged = batteryRepository.findWithPilotsById(existing.getId()).orElseThrow();
        assertEquals(existing.getTransferKey(), merged.getTransferKey());
        assertEquals("Updated pack", merged.getName());
        assertEquals(2, merged.getCellCount());
        assertEquals(0, merged.getCapacity().compareTo(new BigDecimal("2300")));
        assertEquals(0, merged.getCRating().compareTo(new BigDecimal("25")));
        assertEquals(0, merged.getChargeCRating().compareTo(new BigDecimal("3.5")));
        assertEquals(0, merged.getMaxDischargeCRating().compareTo(new BigDecimal("45.5")));
        assertEquals("New Mfr", merged.getManufacturer());
        assertEquals("LiPo", merged.getBatteryType());
        assertEquals(0, merged.getWeightGrams().compareTo(new BigDecimal("150.5")));
        assertEquals(9, merged.getCycles());
        assertEquals(LocalDate.of(2024, 5, 6), merged.getPurchaseDate());
        assertEquals(BatteryStatus.RETIRED, merged.getStatus());
        assertEquals(List.of(pilotA.getId(), pilotB.getId()), pilotIds(merged));
        assertEquals(70, merged.getHealthScore());
        assertEquals(com.flightlog.backend.battery.BatteryHealthStatus.FAIR, merged.getHealthStatus());
        assertEquals(com.flightlog.backend.battery.BatteryHealthTrend.UNKNOWN, merged.getHealthTrend());
        assertEquals(1, merged.getHealthAlgorithmVersion());
        Battery createdBattery = batteryRepository.findAllWithPilots().stream()
                .filter(battery -> "battery-new".equals(battery.getTransferKey())).findFirst().orElseThrow();
        assertNotNull(createdBattery.getId());
        assertEquals("New pack", createdBattery.getName());
        assertEquals(4, createdBattery.getCycles());
        assertEquals(List.of(pilotB.getId()), pilotIds(createdBattery));
        assertEquals(61, createdBattery.getHealthScore());
        assertEquals(com.flightlog.backend.battery.BatteryHealthStatus.POOR, createdBattery.getHealthStatus());
        assertEquals(com.flightlog.backend.battery.BatteryHealthTrend.UNKNOWN, createdBattery.getHealthTrend());
        assertEquals(1, createdBattery.getHealthAlgorithmVersion());
        Battery unchanged = batteryRepository.findWithPilotsById(absent.getId()).orElseThrow();
        assertEquals("Absent pack", unchanged.getName());
        assertEquals(5, unchanged.getCycles());
        assertEquals(List.of(pilotA.getId(), pilotB.getId()), pilotIds(unchanged));
        assertNull(unchanged.getHealthAlgorithmVersion(), "no-op import leaves health unchanged");
        Charge updatedCharge = chargeRepository.findById(existingCharge.getId()).orElseThrow();
        assertEquals(merged.getId(), updatedCharge.getBatteryId());
        assertEquals(Instant.parse("2025-06-07T08:09:10Z"), updatedCharge.getChargedAt());
        assertEquals(0, updatedCharge.getCapacityCharged().compareTo(new BigDecimal("1234.5")));
        assertEquals(70, updatedCharge.getHealthScore());
        assertEquals(1, updatedCharge.getHealthAlgorithmVersion());
        Charge createdCharge = chargeRepository.findAll().stream()
                .filter(charge -> "charge-new".equals(charge.getTransferKey())).findFirst().orElseThrow();
        assertEquals(1, chargeRepository.findWithVoltagesByIdIn(List.of(createdCharge.getId())).size());
        assertEquals(createdBattery.getId(), createdCharge.getBatteryId());
        assertEquals(61, createdCharge.getHealthScore());
        assertEquals(1, createdCharge.getHealthAlgorithmVersion());
        Charge unchangedCharge = chargeRepository.findById(noOpCharge.getId()).orElseThrow();
        assertEquals(absent.getId(), unchangedCharge.getBatteryId());
        assertNull(unchangedCharge.getHealthScore(), "no-op import leaves charge health unchanged");
        assertNotNull(chargeRepository.findById(absentCharge.getId()).orElseThrow());
        assertEquals(4, auditCount());
        List<String> auditActions = jdbc.query("select action from audit_entries order by id",
                (result, row) -> result.getString(1));
        assertEquals(List.of("BATTERY_UPDATED", "BATTERY_CREATED", "CHARGE_UPDATED", "CHARGE_CREATED"),
                auditActions);
        assertEquals(List.of(ADMIN_USERNAME, ADMIN_USERNAME, ADMIN_USERNAME, ADMIN_USERNAME),
                jdbc.query("select actor_username from audit_entries order by id",
                        (result, row) -> result.getString(1)));
    }

    @Test
    void importsSqliteDocumentsAndPreservesRelationships() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        UserAccount manager = createUser("sqlite-manager", UserRole.PILOT);
        Pilot pilot = createPilot("SQLite pilot", manager);
        Pilot secondPilot = createPilot("SQLite pilot two", manager);
        byte[] sqlite = sqliteDocument(List.of(pilot.getTransferKey(), secondPilot.getTransferKey()));
        List<Long> defaults = List.of(pilot.getId(), secondPilot.getId());
        mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, sqlite, "batteries.sqlite",
                        "application/vnd.sqlite3", "sqlite", defaults, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.create").value(2))
                .andExpect(jsonPath("$.counts.charges.create").value(1));
        String preview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, sqlite,
                        "batteries.sqlite", "application/vnd.sqlite3", "sqlite", defaults, null, null))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode previewJson = MAPPER.readTree(preview);
        String token = previewJson.path("previewToken").asText();
        JsonNode previewBatteries = previewJson.path("batteries");
        assertEquals(2, previewBatteries.size());
        assertTrue(previewBatteries.findValuesAsText("name")
                .contains("SQLite Ω \"pack\",\nline"));
        mockMvc.perform(importRequest("/api/battery-transfers/import", admin, sqlite, "batteries.sqlite",
                        "application/vnd.sqlite3", "sqlite", defaults, null, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.create").value(2))
                .andExpect(jsonPath("$.counts.charges.create").value(1));
        batteryRepository.flush();
        chargeRepository.flush();
        Battery battery = batteryRepository.findAllWithPilots().stream()
                .filter(item -> "sqlite-battery".equals(item.getTransferKey())).findFirst().orElseThrow();
        assertEquals("SQLite pack", battery.getName());
        assertEquals(3, battery.getCycles());
        assertEquals(List.of(pilot.getId(), secondPilot.getId()), pilotIds(battery));
        Battery emptyBattery = batteryRepository.findAllWithPilots().stream()
                .filter(item -> "sqlite-battery-empty".equals(item.getTransferKey()))
                .findFirst().orElseThrow();
        assertEquals("SQLite Ω \"pack\",\nline", emptyBattery.getName());
        assertEquals(List.of(pilot.getId(), secondPilot.getId()), pilotIds(emptyBattery));
        assertTrue(chargeRepository.findAll().stream()
                .noneMatch(item -> emptyBattery.getId().equals(item.getBatteryId())));
        Charge charge = chargeRepository.findAll().stream()
                .filter(item -> "sqlite-charge".equals(item.getTransferKey())).findFirst().orElseThrow();
        assertEquals(battery.getId(), charge.getBatteryId());
        assertEquals(0, charge.getCapacityCharged().compareTo(new BigDecimal("500.5")));
        Charge withVoltages = chargeRepository.findWithVoltagesByIdIn(List.of(charge.getId())).getFirst();
        assertDecimals(List.of("3.8", "3.9"), withVoltages.getCellVoltages());
        Charge withResistances = chargeRepository.findWithResistancesByIdIn(List.of(charge.getId())).getFirst();
        assertDecimals(List.of("10", "11"), withResistances.getCellResistances());
    }

    @Test
    void previewsAndImportsLaterPageSizedJsonInventoryForManagingPilot() throws Exception {
        UserAccount manager = createUser("bulk-manager", UserRole.PILOT);
        Pilot pilotA = createPilot("Bulk pilot A", manager);
        Pilot pilotB = createPilot("Bulk pilot B", manager);
        Battery existing = createBattery("bulk-existing", pilotA, List.of(pilotA),
                "Stale bulk pack", 2, "1000", 3, BatteryStatus.ACTIVE);
        Battery absent = createBattery("bulk-absent", pilotA, List.of(pilotA, pilotB),
                "Absent bulk pack", 2, "1500", 4, BatteryStatus.ACTIVE);
        Charge absentCharge = createCharge("bulk-absent-charge", absent, "2024-01-01T00:00:00Z",
                "100", List.of("3.5", "3.6"), null);
        String managerToken = login(manager.getUsername(), USER_PASSWORD);

        String unicodeName = "Pack Ω \"quoted\",\nline";
        List<ObjectNode> batteries = new ArrayList<>();
        List<ObjectNode> charges = new ArrayList<>();
        batteries.add(batteryNode("bulk-existing", "Updated bulk pack", 2, "2100.50",
                "25", "3.5", "45.5", "Bulk Maker", "LiPo", "150.25", 9,
                "2024-05-06", "RETIRED", List.of("unknown-bulk-pilot-key")));
        int chargeIndex = 0;
        for (int index = 0; index < 103; index++) {
            String key = String.format("bulk-battery-%03d", index);
            String name = index == 0 ? "Double charge bulk pack" : "Bulk pack " + index;
            batteries.add(batteryNode(key, name, 2, "2000.25",
                    "20", "2.5", "30", "Bulk Maker", "LiIon", "120.5", 5,
                    "2024-01-02", "ACTIVE", List.of("unknown-bulk-pilot-key")));
            int chargeCount = index == 0 ? 2 : 1;
            for (int chargeNumber = 0; chargeNumber < chargeCount; chargeNumber++) {
                String chargedAt = Instant.parse("2025-02-01T00:00:00Z")
                        .plusSeconds(chargeIndex * 60L).toString();
                charges.add(chargeNode(String.format("bulk-charge-%03d-%d", index, chargeNumber),
                        key, chargedAt, "500.25", List.of("3.75", "3.85"),
                        chargeIndex % 2 == 0 ? List.of("10.5", "11.25") : null));
                chargeIndex++;
            }
        }
        batteries.add(batteryNode("bulk-zero-charge", unicodeName, 2, "1800.00",
                null, null, null, null, null, null, 8, null, "ACTIVE",
                List.of("unknown-bulk-pilot-key")));
        assertEquals(105, batteries.size());
        assertEquals(104, charges.size());
        byte[] file = jsonBytes(document(batteries, charges));
        List<Long> defaults = List.of(pilotA.getId(), pilotB.getId());

        String preview = mockMvc.perform(importRequest("/api/battery-transfers/preview", managerToken, file,
                        "bulk.json", "application/json", "json", defaults, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previewToken").isString())
                .andExpect(jsonPath("$.counts.batteries.create").value(104))
                .andExpect(jsonPath("$.counts.batteries.update").value(1))
                .andExpect(jsonPath("$.counts.batteries.noOp").value(0))
                .andExpect(jsonPath("$.counts.charges.create").value(104))
                .andExpect(jsonPath("$.counts.charges.update").value(0))
                .andExpect(jsonPath("$.counts.charges.noOp").value(0))
                .andReturn().getResponse().getContentAsString();
        JsonNode previewJson = MAPPER.readTree(preview);
        JsonNode previewBatteries = previewJson.path("batteries");
        assertEquals(105, previewBatteries.size());
        JsonNode existingPreview = null;
        JsonNode zeroChargePreview = null;
        int previewCreateCount = 0;
        int previewUpdateCount = 0;
        for (JsonNode entry : previewBatteries) {
            assertTrue(entry.has("key"), "preview battery key");
            assertTrue(entry.has("name"), "preview battery name");
            assertTrue(entry.has("action"), "preview battery action");
            assertTrue(entry.has("existingPilots"), "preview battery existingPilots");
            assertTrue(entry.path("existingPilots").isArray(), "preview battery existingPilots array");
            assertEquals(4, entry.size(), "preview battery field count");
            String action = entry.path("action").asText();
            if ("create".equals(action)) {
                previewCreateCount++;
            } else if ("update".equals(action)) {
                previewUpdateCount++;
            }
            if ("bulk-existing".equals(entry.path("key").asText())) {
                existingPreview = entry;
            }
            if ("bulk-zero-charge".equals(entry.path("key").asText())) {
                zeroChargePreview = entry;
            }
        }
        assertEquals(104, previewCreateCount);
        assertEquals(1, previewUpdateCount);
        assertNotNull(existingPreview);
        assertNotNull(zeroChargePreview);
        assertPreviewBattery(existingPreview, "bulk-existing", "Updated bulk pack", "update",
                List.of(pilotA.getId()), List.of(pilotA.getName()));
        assertPreviewBattery(zeroChargePreview, "bulk-zero-charge", unicodeName, "create",
                List.of(), List.of());
        assertEquals(2, batteryRepository.count());
        assertEquals(1, chargeRepository.count());
        assertEquals(0, auditCount());

        mockMvc.perform(importRequest("/api/battery-transfers/import", managerToken, file, "bulk.json",
                        "application/json", "json", defaults, null,
                        previewJson.path("previewToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.create").value(104))
                .andExpect(jsonPath("$.counts.batteries.update").value(1))
                .andExpect(jsonPath("$.counts.batteries.noOp").value(0))
                .andExpect(jsonPath("$.counts.charges.create").value(104))
                .andExpect(jsonPath("$.counts.charges.update").value(0))
                .andExpect(jsonPath("$.counts.charges.noOp").value(0));

        batteryRepository.flush();
        chargeRepository.flush();
        assertEquals(106, batteryRepository.count());
        assertEquals(105, chargeRepository.count());
        assertEquals(2, pilotRepository.count());
        assertEquals(209, auditCount());
        assertEquals(209, jdbc.queryForObject(
                "select count(*) from audit_entries where actor_username = ?",
                Integer.class, manager.getUsername()));
        assertEquals(105, batteryRepository.findAllWithPilots().stream()
                .filter(battery -> !"bulk-absent".equals(battery.getTransferKey())).count());
        assertEquals(104, chargeRepository.findAll().stream()
                .filter(charge -> charge.getTransferKey().startsWith("bulk-charge-")).count());
        Battery mergedExisting = batteryRepository.findWithPilotsById(existing.getId()).orElseThrow();
        assertEquals("bulk-existing", mergedExisting.getTransferKey());
        assertEquals("Updated bulk pack", mergedExisting.getName());
        assertEquals(9, mergedExisting.getCycles());
        assertEquals(BatteryStatus.RETIRED, mergedExisting.getStatus());
        assertEquals(List.of(pilotA.getId(), pilotB.getId()), pilotIds(mergedExisting));
        Battery zeroChargeBattery = batteryRepository.findAllWithPilots().stream()
                .filter(battery -> "bulk-zero-charge".equals(battery.getTransferKey()))
                .findFirst().orElseThrow();
        assertNotNull(zeroChargeBattery.getId());
        assertEquals(unicodeName, zeroChargeBattery.getName());
        assertEquals(8, zeroChargeBattery.getCycles());
        assertEquals(List.of(pilotA.getId(), pilotB.getId()), pilotIds(zeroChargeBattery));
        assertTrue(chargeRepository.findAll().stream()
                .noneMatch(charge -> zeroChargeBattery.getId().equals(charge.getBatteryId())));
        Battery doubleChargeBattery = batteryRepository.findAllWithPilots().stream()
                .filter(battery -> "bulk-battery-000".equals(battery.getTransferKey()))
                .findFirst().orElseThrow();
        assertEquals(5, doubleChargeBattery.getCycles());
        assertEquals(List.of(pilotA.getId(), pilotB.getId()), pilotIds(doubleChargeBattery));
        List<Charge> doubleCharges = chargeRepository.findAll().stream()
                .filter(charge -> doubleChargeBattery.getId().equals(charge.getBatteryId())).toList();
        assertEquals(2, doubleCharges.size());
        assertEquals(2, doubleCharges.stream().map(Charge::getTransferKey).distinct().count());
        Charge resistanceCharge = chargeRepository.findAll().stream()
                .filter(charge -> "bulk-charge-000-0".equals(charge.getTransferKey()))
                .findFirst().orElseThrow();
        assertEquals(doubleChargeBattery.getId(), resistanceCharge.getBatteryId());
        assertEquals(0, resistanceCharge.getCapacityCharged().compareTo(new BigDecimal("500.25")));
        Charge loadedResistance = chargeRepository
                .findWithResistancesByIdIn(List.of(resistanceCharge.getId())).getFirst();
        assertDecimals(List.of("10.5", "11.25"), loadedResistance.getCellResistances());
        Charge withoutResistance = chargeRepository.findAll().stream()
                .filter(charge -> "bulk-charge-000-1".equals(charge.getTransferKey()))
                .findFirst().orElseThrow();
        Charge loadedWithoutResistance = chargeRepository
                .findWithResistancesByIdIn(List.of(withoutResistance.getId())).getFirst();
        assertNull(loadedWithoutResistance.getCellResistances());
        Battery unchangedAbsent = batteryRepository.findWithPilotsById(absent.getId()).orElseThrow();
        assertEquals("Absent bulk pack", unchangedAbsent.getName());
        assertEquals(4, unchangedAbsent.getCycles());
        assertEquals(List.of(pilotA.getId(), pilotB.getId()), pilotIds(unchangedAbsent));
        Charge unchangedAbsentCharge = chargeRepository.findById(absentCharge.getId()).orElseThrow();
        assertEquals(absent.getId(), unchangedAbsentCharge.getBatteryId());
        assertEquals("bulk-absent-charge", unchangedAbsentCharge.getTransferKey());
    }

    @Test
    void pilotAuthorizationDependsOnEverySelectedAndExistingAssociationWhileAdminIsUnrestricted() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        UserAccount manager = createUser("auth-manager", UserRole.PILOT);
        UserAccount viewer = createUser("auth-viewer", UserRole.VIEWER);
        Pilot managed = createPilot("Managed pilot", manager);
        Pilot unmanaged = createPilot("Unmanaged pilot");
        Battery existing = createBattery("auth-battery", managed, List.of(managed),
                "Auth pack", 2, "2000", 0, BatteryStatus.ACTIVE);
        ObjectNode document = document(List.of(batteryNode("auth-battery", "Child pack", 2, "2000",
                        null, null, null, null, null, null, 0, null, "ACTIVE", List.of()),
                batteryNode("auth-new", "New pack", 2, "1000", null, null, null, null, null, null,
                        0, null, "ACTIVE", List.of())),
                List.of());
        byte[] file = jsonBytes(document);
        String managerToken = login(manager.getUsername(), USER_PASSWORD);
        String viewerToken = login(viewer.getUsername(), USER_PASSWORD);
        String[] leakedValues = {"Unmanaged pilot", "Child pack", "New pack", "auth-battery", "auth-new"};

        mockMvc.perform(importRequest("/api/battery-transfers/preview", null, file, "auth.json",
                        "application/json", "json", List.of(managed.getId()), null, null))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(importRequest("/api/battery-transfers/preview", viewerToken, file, "auth.json",
                        "application/json", "json", List.of(managed.getId()), null, null))
                .andExpect(status().isForbidden());
        ImportStateSnapshot initialState = snapshotImportState();
        assertForbiddenWithoutDisclosure(importRequest("/api/battery-transfers/preview", managerToken, file,
                "auth.json", "application/json", "json", List.of(unmanaged.getId()), null, null), leakedValues);
        assertEquals(initialState, snapshotImportState());
        String override = "{\"auth-new\":[" + unmanaged.getId() + "]}";
        assertForbiddenWithoutDisclosure(importRequest("/api/battery-transfers/preview", managerToken, file,
                "auth.json", "application/json", "json", List.of(managed.getId()), override, null),
                leakedValues);
        assertEquals(initialState, snapshotImportState());
        mockMvc.perform(importRequest("/api/battery-transfers/preview", managerToken, file, "auth.json",
                        "application/json", "json", List.of(managed.getId()), null, null))
                .andExpect(status().isOk());
        assertEquals(initialState, snapshotImportState());

        String adminUnmanagedPreview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin,
                        file, "auth.json", "application/json", "json", List.of(unmanaged.getId()), null, null))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String adminUnmanagedToken = MAPPER.readTree(adminUnmanagedPreview).path("previewToken").asText();
        ImportStateSnapshot beforeUnmanagedDefaultCommit = snapshotImportState();
        assertForbiddenWithoutDisclosure(importRequest("/api/battery-transfers/import", managerToken, file,
                "auth.json", "application/json", "json", List.of(unmanaged.getId()), null,
                adminUnmanagedToken), leakedValues);
        assertEquals(beforeUnmanagedDefaultCommit, snapshotImportState());

        jdbc.update("insert into battery_pilots (battery_id, pilot_id) values (?, ?)",
                existing.getId(), unmanaged.getId());
        ImportStateSnapshot withUnmanagedAssociation = snapshotImportState();
        assertForbiddenWithoutDisclosure(importRequest("/api/battery-transfers/preview", managerToken, file,
                "auth.json", "application/json", "json", List.of(managed.getId()), null, null),
                leakedValues);
        assertEquals(withUnmanagedAssociation, snapshotImportState());
        assertEquals(1, batteryRepository.count());
        assertEquals(0, auditCount());

        String adminPreview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, file,
                        "auth.json", "application/json", "json", List.of(managed.getId()), null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.update").value(1))
                .andExpect(jsonPath("$.counts.batteries.create").value(1))
                .andReturn().getResponse().getContentAsString();
        String adminToken = MAPPER.readTree(adminPreview).path("previewToken").asText();
        ImportStateSnapshot beforeExistingAssociationCommit = snapshotImportState();
        assertForbiddenWithoutDisclosure(importRequest("/api/battery-transfers/import", managerToken, file,
                "auth.json", "application/json", "json", List.of(managed.getId()), null, adminToken),
                leakedValues);
        assertEquals(beforeExistingAssociationCommit, snapshotImportState());
        assertEquals(1, batteryRepository.count());
        assertEquals(0, auditCount());
    }

    @Test
    void staleTokensAndChangedInputsFailWithConflictAndNoWrites() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        UserAccount otherAdmin = createUser("other-admin", UserRole.ADMIN);
        UserAccount manager = createUser("stale-manager", UserRole.PILOT);
        Pilot pilotA = createPilot("Stale A", manager);
        Pilot pilotB = createPilot("Stale B", manager);
        Battery existing = createBattery("stale-battery", pilotA, List.of(pilotA),
                "Stale pack", 2, "2000", 1, BatteryStatus.ACTIVE);
        Charge existingCharge = createCharge("stale-charge", existing, "2025-01-01T00:00:00Z",
                "100", List.of("3.5", "3.6"), null);
        ObjectNode document = document(List.of(batteryNode("stale-battery", "Changed pack", 2, "2100",
                        null, null, null, null, null, null, 2, null, "ACTIVE", List.of())), List.of());
        byte[] file = jsonBytes(document);
        String preview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, file,
                        "stale.json", "application/json", "json", List.of(pilotA.getId()), null, null))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = MAPPER.readTree(preview).path("previewToken").asText();
        ImportStateSnapshot initial = snapshotImportState();

        ObjectNode changed = document(List.of(batteryNode("stale-battery", "Other pack", 2, "2100",
                        null, null, null, null, null, null, 2, null, "ACTIVE", List.of())), List.of());
        byte[] changedFile = jsonBytes(changed);
        assertConflict(importRequest("/api/battery-transfers/import", admin, changedFile, "stale.json",
                "application/json", "json", List.of(pilotA.getId()), null, token));
        assertEquals(initial, snapshotImportState());
        assertConflict(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                "application/json", "sqlite", List.of(pilotA.getId()), null, token));
        assertEquals(initial, snapshotImportState());
        assertConflict(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                "application/json", "json", List.of(pilotB.getId()), null, token));
        assertEquals(initial, snapshotImportState());
        assertConflict(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                "application/json", "json", List.of(pilotA.getId()),
                "{\"stale-battery\":[" + pilotB.getId() + "]}", token));
        assertEquals(initial, snapshotImportState());
        String otherToken = login(otherAdmin.getUsername(), USER_PASSWORD);
        assertConflict(importRequest("/api/battery-transfers/import", otherToken, file, "stale.json",
                "application/json", "json", List.of(pilotA.getId()), null, token));
        assertEquals(initial, snapshotImportState());
        jdbc.update("update batteries set cycles = 50 where id = ?", existing.getId());
        ImportStateSnapshot afterBatteryChange = snapshotImportState();
        assertConflict(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                "application/json", "json", List.of(pilotA.getId()), null, token));
        assertEquals(afterBatteryChange, snapshotImportState());
        assertEquals(1, batteryRepository.count());
        assertEquals(1, chargeRepository.count());
        assertEquals(0, auditCount());

        String chargePreview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, file,
                        "stale.json", "application/json", "json", List.of(pilotA.getId()), null, null))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String chargeToken = MAPPER.readTree(chargePreview).path("previewToken").asText();
        jdbc.update("update charges set capacity_charged = ? where id = ?",
                new BigDecimal("777.77"), existingCharge.getId());
        ImportStateSnapshot afterChargeChange = snapshotImportState();
        assertConflict(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                "application/json", "json", List.of(pilotA.getId()), null, chargeToken));
        assertEquals(afterChargeChange, snapshotImportState());
        assertEquals(1, chargeRepository.count());
        assertEquals(0, auditCount());

        String associationPreview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin,
                        file, "stale.json", "application/json", "json", List.of(pilotA.getId()), null, null))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String associationToken = MAPPER.readTree(associationPreview).path("previewToken").asText();
        jdbc.update("insert into battery_pilots (battery_id, pilot_id) values (?, ?)",
                existing.getId(), pilotB.getId());
        ImportStateSnapshot afterAssociationChange = snapshotImportState();
        assertConflict(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                "application/json", "json", List.of(pilotA.getId()), null, associationToken));
        assertEquals(afterAssociationChange, snapshotImportState());
        assertEquals(0, auditCount());

        String freshPreview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, file,
                        "stale.json", "application/json", "json", List.of(pilotA.getId()), null, null))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String freshToken = MAPPER.readTree(freshPreview).path("previewToken").asText();
        mockMvc.perform(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                        "application/json", "json", List.of(pilotA.getId()), null, freshToken))
                .andExpect(status().isOk());
        batteryRepository.flush();
        chargeRepository.flush();
        ImportStateSnapshot afterCommit = snapshotImportState();
        int audits = auditCount();
        assertConflict(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                "application/json", "json", List.of(pilotA.getId()), null, freshToken));
        assertEquals(afterCommit, snapshotImportState());
        assertEquals(audits, auditCount());
        assertEquals(1, batteryRepository.count());
        assertEquals(1, chargeRepository.count());
    }

    @Test
    void mergeAddsSelectedPilotsWithoutRemovingExistingAssociationsAndIsIdempotent() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        UserAccount manager = createUser("merge-additive-manager", UserRole.PILOT);
        Pilot pilotA = createPilot("Merge A", manager);
        Pilot pilotB = createPilot("Merge B", manager);
        Battery existing = createBattery("merge-existing", pilotA, List.of(pilotA),
                "Merge pack", 2, "2000", 3, BatteryStatus.ACTIVE);
        byte[] file = jsonBytes(document(List.of(
                batteryNode("merge-existing", "Merge pack", 2, "2000", null, null, null, null, null,
                        null, 3, null, "ACTIVE", List.of()),
                batteryNode("merge-new", "Merge new pack", 2, "2000", null, null, null, null, null,
                        null, 0, null, "ACTIVE", List.of())), List.of()));
        List<Long> defaults = List.of(pilotA.getId(), pilotB.getId());
        String assignments = "{\"merge-existing\":[" + pilotB.getId() + "]}";

        String firstPreview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, file,
                        "merge.json", "application/json", "json", defaults, assignments, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.create").value(1))
                .andExpect(jsonPath("$.counts.batteries.update").value(1))
                .andExpect(jsonPath("$.counts.batteries.noOp").value(0))
                .andReturn().getResponse().getContentAsString();
        JsonNode firstPreviewJson = MAPPER.readTree(firstPreview);
        JsonNode firstPreviewBatteries = firstPreviewJson.path("batteries");
        assertEquals(2, firstPreviewBatteries.size());
        assertPreviewBattery(firstPreviewBatteries.get(0), "merge-existing", "Merge pack", "update",
                List.of(pilotA.getId()), List.of(pilotA.getName()));
        assertPreviewBattery(firstPreviewBatteries.get(1), "merge-new", "Merge new pack", "create",
                List.of(), List.of());
        mockMvc.perform(importRequest("/api/battery-transfers/import", admin, file, "merge.json",
                        "application/json", "json", defaults, assignments,
                        firstPreviewJson.path("previewToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.create").value(1))
                .andExpect(jsonPath("$.counts.batteries.update").value(1))
                .andExpect(jsonPath("$.counts.batteries.noOp").value(0));
        batteryRepository.flush();
        Battery mergedExisting = batteryRepository.findWithPilotsById(existing.getId()).orElseThrow();
        assertEquals(existing.getTransferKey(), mergedExisting.getTransferKey());
        assertEquals(List.of(pilotA.getId(), pilotB.getId()), pilotIds(mergedExisting));
        Battery createdBattery = batteryRepository.findAllWithPilots().stream()
                .filter(battery -> "merge-new".equals(battery.getTransferKey())).findFirst().orElseThrow();
        assertNotNull(createdBattery.getId());
        assertEquals(List.of(pilotA.getId(), pilotB.getId()), pilotIds(createdBattery));
        assertEquals(2, auditCount());
        List<String> firstAuditActions = jdbc.query("select action from audit_entries order by id",
                (result, row) -> result.getString(1));
        assertEquals(List.of("BATTERY_UPDATED", "BATTERY_CREATED"), firstAuditActions);

        String secondPreview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, file,
                        "merge.json", "application/json", "json", defaults, assignments, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.create").value(0))
                .andExpect(jsonPath("$.counts.batteries.update").value(0))
                .andExpect(jsonPath("$.counts.batteries.noOp").value(2))
                .andReturn().getResponse().getContentAsString();
        JsonNode secondPreviewJson = MAPPER.readTree(secondPreview);
        JsonNode secondPreviewBatteries = secondPreviewJson.path("batteries");
        assertEquals(2, secondPreviewBatteries.size());
        assertPreviewBattery(secondPreviewBatteries.get(0), "merge-existing", "Merge pack", "noOp",
                List.of(pilotA.getId(), pilotB.getId()),
                List.of(pilotA.getName(), pilotB.getName()));
        assertPreviewBattery(secondPreviewBatteries.get(1), "merge-new", "Merge new pack", "noOp",
                List.of(pilotA.getId(), pilotB.getId()),
                List.of(pilotA.getName(), pilotB.getName()));
        mockMvc.perform(importRequest("/api/battery-transfers/import", admin, file, "merge.json",
                        "application/json", "json", defaults, assignments,
                        secondPreviewJson.path("previewToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.create").value(0))
                .andExpect(jsonPath("$.counts.batteries.update").value(0))
                .andExpect(jsonPath("$.counts.batteries.noOp").value(2));
        batteryRepository.flush();
        assertEquals(2, auditCount());
        assertEquals(firstAuditActions, jdbc.query("select action from audit_entries order by id",
                (result, row) -> result.getString(1)));
        assertEquals(List.of(pilotA.getId(), pilotB.getId()),
                pilotIds(batteryRepository.findWithPilotsById(existing.getId()).orElseThrow()));
        assertEquals(List.of(pilotA.getId(), pilotB.getId()), pilotIds(
                batteryRepository.findAllWithPilots().stream()
                        .filter(battery -> "merge-new".equals(battery.getTransferKey()))
                        .findFirst().orElseThrow()));

        byte[] newBatteryFile = jsonBytes(document(List.of(
                batteryNode("merge-needs-pilot", "Needs pilot", 2, "1000", null, null, null, null,
                        null, null, 0, null, "ACTIVE", List.of())), List.of()));
        mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, newBatteryFile,
                        "needs-pilot.json", "application/json", "json", List.of(), null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mockMvc.perform(multipart("/api/battery-transfers/preview")
                        .file(new MockMultipartFile("file", "needs-pilot.json", "application/json",
                                newBatteryFile))
                        .param("format", "json")
                        .param("defaultPilotIds", "")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        String needsPilotPreview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin,
                        newBatteryFile, "needs-pilot.json", "application/json", "json",
                        List.of(pilotA.getId()), null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.create").value(1))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(importRequest("/api/battery-transfers/import", admin, newBatteryFile,
                        "needs-pilot.json", "application/json", "json", List.of(), null,
                        MAPPER.readTree(needsPilotPreview).path("previewToken").asText()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        assertEquals(2, batteryRepository.count());
        assertEquals(0, chargeRepository.count());
        assertEquals(2, auditCount());
    }

    @Test
    void malformedDocumentsAndMissingParametersReturnBadRequestWithoutWrites() throws Exception {
        String admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        UserAccount manager = createUser("invalid-manager", UserRole.PILOT);
        Pilot pilot = createPilot("Invalid pilot", manager);
        List<Object[]> invalidDocuments = new ArrayList<>();
        invalidDocuments.add(new Object[]{"malformed", "{not json".getBytes(StandardCharsets.UTF_8)});
        ObjectNode unknown = document(List.of(batteryNode("b-1", "Pack", 2, "1000",
                null, null, null, null, null, null, 0, null, "ACTIVE", List.of())), List.of());
        ((ObjectNode) unknown.get("batteries").get(0)).put("unknownProperty", true);
        invalidDocuments.add(new Object[]{"unknown property",
                jsonBytes(unknown)});
        ObjectNode duplicateBattery = document(List.of(
                batteryNode("b-1", "First", 2, "1000", null, null, null, null, null, null, 0,
                        null, "ACTIVE", List.of()),
                batteryNode("b-1", "Second", 2, "1000", null, null, null, null, null, null, 0,
                        null, "ACTIVE", List.of())), List.of());
        invalidDocuments.add(new Object[]{"duplicate battery key",
                jsonBytes(duplicateBattery)});
        ObjectNode unresolved = document(List.of(batteryNode("b-1", "Pack", 2, "1000",
                        null, null, null, null, null, null, 0, null, "ACTIVE", List.of())),
                List.of(chargeNode("c-1", "missing-battery", "2025-01-01T00:00:00Z", "100",
                        List.of("3.8", "3.9"), null)));
        invalidDocuments.add(new Object[]{"unresolved charge",
                jsonBytes(unresolved)});
        ObjectNode wrongCells = document(List.of(batteryNode("b-1", "Pack", 2, "1000",
                        null, null, null, null, null, null, 0, null, "ACTIVE", List.of())),
                List.of(chargeNode("c-1", "b-1", "2025-01-01T00:00:00Z", "100",
                        List.of("3.8"), null)));
        invalidDocuments.add(new Object[]{"wrong cell count",
                jsonBytes(wrongCells)});
        ObjectNode invalidResistance = document(List.of(batteryNode("b-1", "Pack", 2, "1000",
                        null, null, null, null, null, null, 0, null, "ACTIVE", List.of())),
                List.of(chargeNode("c-1", "b-1", "2025-01-01T00:00:00Z", "100",
                        List.of("3.8", "3.9"), List.of("10", "0"))));
        invalidDocuments.add(new Object[]{"invalid resistance",
                jsonBytes(invalidResistance)});
        ObjectNode duplicateCharge = document(List.of(batteryNode("b-dup-charge", "Pack", 2, "1000",
                        null, null, null, null, null, null, 0, null, "ACTIVE", List.of())),
                List.of(chargeNode("c-dup", "b-dup-charge", "2025-01-01T00:00:00Z", "100",
                                List.of("3.8", "3.9"), null),
                        chargeNode("c-dup", "b-dup-charge", "2025-01-02T00:00:00Z", "200",
                                List.of("3.8", "3.9"), null)));
        invalidDocuments.add(new Object[]{"duplicate charge key", jsonBytes(duplicateCharge)});
        ObjectNode blankPilotKey = document(List.of(batteryNode("b-blank-pilot", "Pack", 2, "1000",
                        null, null, null, null, null, null, 0, null, "ACTIVE", List.of("   "))), List.of());
        invalidDocuments.add(new Object[]{"blank pilot key", jsonBytes(blankPilotKey)});
        ObjectNode overlengthPilotKey = document(List.of(batteryNode("b-long-pilot", "Pack", 2, "1000",
                        null, null, null, null, null, null, 0, null, "ACTIVE",
                        List.of("p".repeat(81)))), List.of());
        invalidDocuments.add(new Object[]{"overlength pilot key", jsonBytes(overlengthPilotKey)});
        ObjectNode duplicatePilotKey = document(List.of(batteryNode("b-dup-pilot", "Pack", 2, "1000",
                        null, null, null, null, null, null, 0, null, "ACTIVE",
                        List.of("dup-pilot", "dup-pilot"))), List.of());
        invalidDocuments.add(new Object[]{"duplicate pilot key", jsonBytes(duplicatePilotKey)});
        for (Object[] entry : invalidDocuments) {
            mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, (byte[]) entry[1],
                            "invalid.json", "application/json", "json", List.of(pilot.getId()), null, null))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
        byte[] validFile = jsonBytes(document(List.of(batteryNode("b-missing-defaults", "Pack", 2,
                "1000", null, null, null, null, null, null, 0, null, "ACTIVE", List.of())), List.of()));
        mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, validFile, "valid.json",
                        "application/json", "json", List.of(), null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        for (String path : List.of("/api/battery-transfers/preview", "/api/battery-transfers/import")) {
            String previewToken = "/api/battery-transfers/import".equals(path)
                    ? "nonblank-preview-token" : null;
            for (List<Long> invalidDefaults : List.of(
                    List.<Long>of(),
                    List.of(pilot.getId(), pilot.getId()),
                    List.of(0L),
                    List.of(-1L))) {
                mockMvc.perform(importRequest(path, admin, validFile, "valid.json", "application/json",
                                "json", invalidDefaults, null, previewToken))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.status").value(400));
            }
            MockMultipartHttpServletRequestBuilder blankDefaults = multipart(path)
                    .file(new MockMultipartFile("file", "valid.json", "application/json", validFile))
                    .param("format", "json")
                    .param("defaultPilotIds", "")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin);
            if (previewToken != null) {
                blankDefaults.param("previewToken", previewToken);
            }
            mockMvc.perform(blankDefaults)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
            for (String assignments : List.of(
                    MAPPER.writeValueAsString(Map.of("b-missing-defaults", List.of())),
                    MAPPER.writeValueAsString(Map.of("b-missing-defaults",
                            List.of(pilot.getId(), pilot.getId()))),
                    MAPPER.writeValueAsString(Map.of("b-missing-defaults", List.of(0L))),
                    MAPPER.writeValueAsString(Map.of("b-missing-defaults", List.of(-1L))))) {
                mockMvc.perform(importRequest(path, admin, validFile, "valid.json", "application/json",
                                "json", List.of(pilot.getId()), assignments, previewToken))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.status").value(400));
            }
        }
        byte[] badSqlite = sqliteDocumentWithVersion(2);
        mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, badSqlite, "bad.sqlite",
                        "application/vnd.sqlite3", "sqlite", List.of(pilot.getId()), null, null))
                .andExpect(status().isBadRequest());
        byte[] unknownTableSqlite = sqliteDocumentWithExtraSql("create table unexpected (id integer)");
        mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, unknownTableSqlite,
                        "unknown-table.sqlite", "application/vnd.sqlite3", "sqlite",
                        List.of(pilot.getId()), null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        byte[] unknownColumnSqlite = sqliteDocumentWithExtraSql(
                "alter table batteries add column extra text");
        mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, unknownColumnSqlite,
                        "unknown-column.sqlite", "application/vnd.sqlite3", "sqlite",
                        List.of(pilot.getId()), null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mockMvc.perform(multipart("/api/battery-transfers/preview")
                        .file(new MockMultipartFile("file", "bad.json", "application/json", new byte[]{'1'}))
                        .param("format", "json"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(multipart("/api/battery-transfers/preview")
                        .file(new MockMultipartFile("file", "bad.json", "application/json", new byte[]{'1'}))
                        .param("format", "json")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/api/battery-transfers/preview")
                        .file(new MockMultipartFile("file", "bad.json", "application/json", new byte[]{'1'}))
                        .param("format", "json")
                        .param("defaultPilotIds", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
                .andExpect(status().isBadRequest());
        byte[] oversized = new byte[(int) BatteryImportService.MAX_FILE_BYTES + 1];
        mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, oversized, "large.json",
                        "application/json", "json", List.of(pilot.getId()), null, null))
                .andExpect(status().isBadRequest());
        mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, oversized, "large.sqlite",
                        "application/vnd.sqlite3", "sqlite", List.of(pilot.getId()), null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        assertEquals(0, batteryRepository.count());
        assertEquals(0, chargeRepository.count());
        assertEquals(0, auditCount());
    }

    private void assertForbiddenWithoutDisclosure(RequestBuilder request, String... forbiddenValues)
            throws Exception {
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isForbidden())
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        for (String value : forbiddenValues) {
            assertFalse(body.contains(value),
                    "Forbidden response disclosed '" + value + "': " + body);
        }
    }

    private ImportStateSnapshot snapshotImportState() {
        return new ImportStateSnapshot(
                jdbc.query("select id, transfer_key, name, cell_count, capacity, c_rating, "
                        + "charge_c_rating, max_discharge_c_rating, manufacturer, battery_type, "
                        + "weight_grams, cycles, purchase_date, status from batteries order by id",
                        (result, row) -> rowValues(result, 14)),
                jdbc.query("select id, transfer_key, battery_id, charged_at, capacity_charged "
                        + "from charges order by id",
                        (result, row) -> rowValues(result, 5)),
                jdbc.query("select charge_id, cell_index, voltage from charge_cell_voltages "
                        + "order by charge_id, cell_index",
                        (result, row) -> rowValues(result, 3)),
                jdbc.query("select charge_id, cell_index, resistance_milliohms "
                        + "from charge_cell_resistances order by charge_id, cell_index",
                        (result, row) -> rowValues(result, 3)),
                jdbc.query("select battery_id, pilot_id from battery_pilots "
                        + "order by battery_id, pilot_id",
                        (result, row) -> rowValues(result, 2)),
                auditCount());
    }

    private String rowValues(java.sql.ResultSet result, int columns) throws java.sql.SQLException {
        StringBuilder values = new StringBuilder();
        for (int index = 1; index <= columns; index++) {
            if (index > 1) {
                values.append('|');
            }
            values.append(result.getObject(index));
        }
        return values.toString();
    }

    private record ImportStateSnapshot(List<String> batteries, List<String> charges,
            List<String> voltages, List<String> resistances, List<String> associations, int audits) {
    }

    private byte[] jsonBytes(Object value) throws Exception {
        return MAPPER.writeValueAsString(value).getBytes(StandardCharsets.UTF_8);
    }

    private void assertDecimals(List<String> expected, List<BigDecimal> actual) {
        assertNotNull(actual);
        assertEquals(expected.size(), actual.size());
        for (int index = 0; index < expected.size(); index++) {
            assertEquals(0, new BigDecimal(expected.get(index)).compareTo(actual.get(index)),
                    "value " + index);
        }
    }

    private void assertPreviewBattery(JsonNode battery, String key, String name, String action,
            List<Long> pilotIds, List<String> pilotNames) {
        assertEquals(key, battery.path("key").asText());
        assertEquals(name, battery.path("name").asText());
        assertEquals(action, battery.path("action").asText());
        JsonNode pilots = battery.path("existingPilots");
        assertEquals(pilotIds.size(), pilots.size());
        for (int index = 0; index < pilotIds.size(); index++) {
            assertEquals(pilotIds.get(index).longValue(), pilots.get(index).path("id").longValue());
            assertEquals(pilotNames.get(index), pilots.get(index).path("name").asText());
        }
    }

    private void assertConflict(RequestBuilder request) throws Exception {
        mockMvc.perform(request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    private UserAccount createUser(String prefix, UserRole role) {
        String username = prefix + "-" + shortId();
        return userAccountRepository.saveAndFlush(new UserAccount(username, username, null,
                passwordEncoder.encode(USER_PASSWORD), role));
    }

    private Pilot createPilot(String name, UserAccount... managers) {
        Pilot pilot = new Pilot(name, null, "REG-" + shortId());
        for (UserAccount manager : managers) {
            pilot.getManagers().add(manager);
        }
        return pilotRepository.saveAndFlush(pilot);
    }

    private Battery createBattery(String key, Pilot primary, List<Pilot> pilots, String name,
            int cells, String capacity, Integer cycles, BatteryStatus status) {
        Battery battery = new Battery(primary, name, cells, new BigDecimal(capacity), null);
        battery.setTransferKey(key);
        battery.setCycles(cycles);
        battery.setStatus(status);
        for (Pilot pilot : pilots) {
            if (!battery.hasPilot(pilot.getId())) {
                battery.addPilot(pilot);
            }
        }
        return batteryRepository.saveAndFlush(battery);
    }

    private Charge createCharge(String key, Battery battery, String chargedAt, String capacity,
            List<String> voltages, List<String> resistances) {
        Charge charge = new Charge(battery.getId(), Instant.parse(chargedAt), new BigDecimal(capacity),
                voltages.stream().map(BigDecimal::new).toList(),
                resistances == null ? null : resistances.stream().map(BigDecimal::new).toList());
        charge.setTransferKey(key);
        return chargeRepository.saveAndFlush(charge);
    }

    private List<Long> pilotIds(Battery battery) {
        return battery.getPilots().stream().map(Pilot::getId).sorted(Comparator.naturalOrder()).toList();
    }

    private ObjectNode document(List<ObjectNode> batteries, List<ObjectNode> charges) {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("formatVersion", 1);
        ArrayNode batteryArray = root.putArray("batteries");
        batteries.forEach(batteryArray::add);
        ArrayNode chargeArray = root.putArray("charges");
        charges.forEach(chargeArray::add);
        return root;
    }

    private ObjectNode batteryNode(String key, String name, int cellCount, String capacity,
            String cRating, String chargeCRating, String maxDischargeCRating, String manufacturer,
            String batteryType, String weightGrams, Integer cycles, String purchaseDate, String status,
            List<String> pilotKeys) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("key", key);
        ArrayNode pilots = node.putArray("pilotKeys");
        pilotKeys.forEach(pilots::add);
        node.put("name", name);
        node.put("cellCount", cellCount);
        node.put("capacity", new BigDecimal(capacity));
        putNullableDecimal(node, "cRating", cRating);
        putNullableDecimal(node, "chargeCRating", chargeCRating);
        putNullableDecimal(node, "maxDischargeCRating", maxDischargeCRating);
        putNullableText(node, "manufacturer", manufacturer);
        putNullableText(node, "batteryType", batteryType);
        putNullableDecimal(node, "weightGrams", weightGrams);
        if (cycles == null) {
            node.putNull("cycles");
        } else {
            node.put("cycles", cycles);
        }
        putNullableText(node, "purchaseDate", purchaseDate);
        node.put("status", status);
        return node;
    }

    private ObjectNode chargeNode(String key, String batteryKey, String chargedAt, String capacity,
            List<String> voltages, List<String> resistances) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("key", key);
        node.put("batteryKey", batteryKey);
        node.put("chargedAt", chargedAt);
        node.put("capacityCharged", new BigDecimal(capacity));
        ArrayNode voltageArray = node.putArray("cellVoltages");
        voltages.stream().map(BigDecimal::new).forEach(voltageArray::add);
        if (resistances == null) {
            node.putNull("cellResistances");
        } else {
            ArrayNode resistanceArray = node.putArray("cellResistances");
            resistances.stream().map(BigDecimal::new).forEach(resistanceArray::add);
        }
        return node;
    }

    private void putNullableDecimal(ObjectNode node, String field, String value) {
        if (value == null) {
            node.putNull(field);
        } else {
            node.put(field, new BigDecimal(value));
        }
    }

    private void putNullableText(ObjectNode node, String field, String value) {
        if (value == null) {
            node.putNull(field);
        } else {
            node.put(field, value);
        }
    }

    private byte[] sqliteDocument(List<String> pilotKeys) throws Exception {
        return sqliteDocument(1, pilotKeys, null);
    }

    private byte[] sqliteDocumentWithVersion(int version) throws Exception {
        return sqliteDocument(version, List.of(), null);
    }

    private byte[] sqliteDocumentWithExtraSql(String extraSql) throws Exception {
        return sqliteDocument(1, List.of(), extraSql);
    }

    private byte[] sqliteDocument(int version, List<String> pilotKeys, String extraSql) throws Exception {
        Path file = Files.createTempFile("battery-import-test-", ".sqlite");
        try {
            try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
                    Statement statement = connection.createStatement()) {
                statement.execute("create table battery_transfer_meta (format_version integer not null)");
                statement.execute("create table batteries (key text primary key, name text not null, "
                        + "cell_count integer not null, capacity text not null, c_rating text, charge_c_rating text, "
                        + "max_discharge_c_rating text, manufacturer text, battery_type text, weight_grams text, "
                        + "cycles integer, purchase_date text, status text not null)");
                statement.execute("create table battery_pilots (battery_key text not null, pilot_key text not null)");
                statement.execute("create table charges (key text primary key, battery_key text not null, "
                        + "charged_at text not null, capacity_charged text not null, cell_voltages text not null, "
                        + "cell_resistances text)");
                statement.execute("insert into battery_transfer_meta (format_version) values (" + version + ")");
                statement.execute("insert into batteries (key, name, cell_count, capacity, c_rating, "
                        + "charge_c_rating, max_discharge_c_rating, manufacturer, battery_type, weight_grams, "
                        + "cycles, purchase_date, status) values ('sqlite-battery', 'SQLite pack', 2, '1800.00', "
                        + "null, null, null, null, null, null, 3, null, 'ACTIVE')");
                statement.execute("insert into batteries (key, name, cell_count, capacity, c_rating, "
                        + "charge_c_rating, max_discharge_c_rating, manufacturer, battery_type, weight_grams, "
                        + "cycles, purchase_date, status) values ('sqlite-battery-empty', "
                        + "'SQLite Ω \"pack\",\nline', 2, '1600.00', null, null, null, null, null, null, "
                        + "2, null, 'ACTIVE')");
                for (String pilotKey : pilotKeys) {
                    statement.execute("insert into battery_pilots (battery_key, pilot_key) values "
                            + "('sqlite-battery', '" + pilotKey + "')");
                }
                statement.execute("insert into charges (key, battery_key, charged_at, capacity_charged, "
                        + "cell_voltages, cell_resistances) values ('sqlite-charge', 'sqlite-battery', "
                        + "'2025-07-08T09:10:11Z', '500.5', '[3.8,3.9]', '[10,11]')");
                if (extraSql != null) {
                    statement.execute(extraSql);
                }
            }
            return Files.readAllBytes(file);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private RequestBuilder importRequest(String path, String token, byte[] file,
            String filename, String contentType, String format, List<Long> defaultPilotIds,
            String assignments, String previewToken) {
        MockMultipartHttpServletRequestBuilder request = multipart(path)
                .file(new MockMultipartFile("file", filename, contentType, file));
        request.param("format", format);
        for (Long id : defaultPilotIds) {
            request.param("defaultPilotIds", id.toString());
        }
        if (assignments != null) {
            request.part(new MockPart("assignments", assignments.getBytes(StandardCharsets.UTF_8)));
        }
        if (previewToken != null) {
            request.param("previewToken", previewToken);
        }
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return request;
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn();
        return MAPPER.readTree(result.getResponse().getContentAsString()).path("token").asText();
    }

    private int auditCount() {
        Integer count = jdbc.queryForObject("select count(*) from audit_entries", Integer.class);
        return count == null ? 0 : count;
    }

    private String shortId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }
}
