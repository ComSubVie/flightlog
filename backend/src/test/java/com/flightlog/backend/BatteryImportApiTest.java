package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
        Battery createdBattery = batteryRepository.findAllWithPilots().stream()
                .filter(battery -> "battery-new".equals(battery.getTransferKey())).findFirst().orElseThrow();
        assertNotNull(createdBattery.getId());
        assertEquals("New pack", createdBattery.getName());
        assertEquals(4, createdBattery.getCycles());
        assertEquals(List.of(pilotB.getId()), pilotIds(createdBattery));
        Battery unchanged = batteryRepository.findWithPilotsById(absent.getId()).orElseThrow();
        assertEquals("Absent pack", unchanged.getName());
        assertEquals(5, unchanged.getCycles());
        assertEquals(List.of(pilotA.getId(), pilotB.getId()), pilotIds(unchanged));
        Charge updatedCharge = chargeRepository.findById(existingCharge.getId()).orElseThrow();
        assertEquals(merged.getId(), updatedCharge.getBatteryId());
        assertEquals(Instant.parse("2025-06-07T08:09:10Z"), updatedCharge.getChargedAt());
        assertEquals(0, updatedCharge.getCapacityCharged().compareTo(new BigDecimal("1234.5")));
        Charge createdCharge = chargeRepository.findAll().stream()
                .filter(charge -> "charge-new".equals(charge.getTransferKey())).findFirst().orElseThrow();
        assertEquals(1, chargeRepository.findWithVoltagesByIdIn(List.of(createdCharge.getId())).size());
        assertEquals(createdBattery.getId(), createdCharge.getBatteryId());
        Charge unchangedCharge = chargeRepository.findById(noOpCharge.getId()).orElseThrow();
        assertEquals(absent.getId(), unchangedCharge.getBatteryId());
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
        byte[] sqlite = sqliteDocument(List.of(pilot.getTransferKey()));
        mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, sqlite, "batteries.sqlite",
                        "application/vnd.sqlite3", "sqlite", List.of(pilot.getId()), null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.create").value(1))
                .andExpect(jsonPath("$.counts.charges.create").value(1));
        String preview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, sqlite,
                        "batteries.sqlite", "application/vnd.sqlite3", "sqlite", List.of(pilot.getId()),
                        null, null))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = MAPPER.readTree(preview).path("previewToken").asText();
        mockMvc.perform(importRequest("/api/battery-transfers/import", admin, sqlite, "batteries.sqlite",
                        "application/vnd.sqlite3", "sqlite", List.of(pilot.getId()), null, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.create").value(1))
                .andExpect(jsonPath("$.counts.charges.create").value(1));
        Battery battery = batteryRepository.findAllWithPilots().stream()
                .filter(item -> "sqlite-battery".equals(item.getTransferKey())).findFirst().orElseThrow();
        assertEquals("SQLite pack", battery.getName());
        assertEquals(3, battery.getCycles());
        assertEquals(List.of(pilot.getId()), pilotIds(battery));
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

        mockMvc.perform(importRequest("/api/battery-transfers/preview", null, file, "auth.json",
                        "application/json", "json", List.of(managed.getId()), null, null))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(importRequest("/api/battery-transfers/preview", viewerToken, file, "auth.json",
                        "application/json", "json", List.of(managed.getId()), null, null))
                .andExpect(status().isForbidden());
        mockMvc.perform(importRequest("/api/battery-transfers/preview", managerToken, file, "auth.json",
                        "application/json", "json", List.of(unmanaged.getId()), null, null))
                .andExpect(status().isForbidden());
        String override = "{\"auth-new\":[" + unmanaged.getId() + "]}";
        mockMvc.perform(importRequest("/api/battery-transfers/preview", managerToken, file, "auth.json",
                        "application/json", "json", List.of(managed.getId()), override, null))
                .andExpect(status().isForbidden());
        mockMvc.perform(importRequest("/api/battery-transfers/preview", managerToken, file, "auth.json",
                        "application/json", "json", List.of(managed.getId()), null, null))
                .andExpect(status().isOk());

        jdbc.update("insert into battery_pilots (battery_id, pilot_id) values (?, ?)",
                existing.getId(), unmanaged.getId());
        mockMvc.perform(importRequest("/api/battery-transfers/preview", managerToken, file, "auth.json",
                        "application/json", "json", List.of(managed.getId()), null, null))
                .andExpect(status().isForbidden());
        assertEquals(1, batteryRepository.count());
        assertEquals(0, auditCount());

        mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, file, "auth.json",
                        "application/json", "json", List.of(managed.getId()), null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.batteries.update").value(1))
                .andExpect(jsonPath("$.counts.batteries.create").value(1));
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
        ObjectNode document = document(List.of(batteryNode("stale-battery", "Changed pack", 2, "2100",
                        null, null, null, null, null, null, 2, null, "ACTIVE", List.of())), List.of());
        byte[] file = jsonBytes(document);
        String preview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, file,
                        "stale.json", "application/json", "json", List.of(pilotA.getId()), null, null))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = MAPPER.readTree(preview).path("previewToken").asText();

        ObjectNode changed = document(List.of(batteryNode("stale-battery", "Other pack", 2, "2100",
                        null, null, null, null, null, null, 2, null, "ACTIVE", List.of())), List.of());
        byte[] changedFile = jsonBytes(changed);
        assertConflict(importRequest("/api/battery-transfers/import", admin, changedFile, "stale.json",
                "application/json", "json", List.of(pilotA.getId()), null, token));
        assertConflict(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                "application/json", "sqlite", List.of(pilotA.getId()), null, token));
        assertConflict(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                "application/json", "json", List.of(pilotB.getId()), null, token));
        assertConflict(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                "application/json", "json", List.of(pilotA.getId()),
                "{\"stale-battery\":[" + pilotB.getId() + "]}", token));
        String otherToken = login(otherAdmin.getUsername(), USER_PASSWORD);
        assertConflict(importRequest("/api/battery-transfers/import", otherToken, file, "stale.json",
                "application/json", "json", List.of(pilotA.getId()), null, token));
        jdbc.update("update batteries set cycles = 50 where id = ?", existing.getId());
        assertConflict(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                "application/json", "json", List.of(pilotA.getId()), null, token));
        assertEquals(1, batteryRepository.count());
        assertEquals(0, auditCount());

        String freshPreview = mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, file,
                        "stale.json", "application/json", "json", List.of(pilotA.getId()), null, null))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String freshToken = MAPPER.readTree(freshPreview).path("previewToken").asText();
        mockMvc.perform(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                        "application/json", "json", List.of(pilotA.getId()), null, freshToken))
                .andExpect(status().isOk());
        int audits = auditCount();
        assertConflict(importRequest("/api/battery-transfers/import", admin, file, "stale.json",
                "application/json", "json", List.of(pilotA.getId()), null, freshToken));
        assertEquals(audits, auditCount());
        assertEquals(1, batteryRepository.count());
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
        for (Object[] entry : invalidDocuments) {
            mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, (byte[]) entry[1],
                            "invalid.json", "application/json", "json", List.of(pilot.getId()), null, null))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
        byte[] badSqlite = sqliteDocumentWithVersion(2);
        mockMvc.perform(importRequest("/api/battery-transfers/preview", admin, badSqlite, "bad.sqlite",
                        "application/vnd.sqlite3", "sqlite", List.of(pilot.getId()), null, null))
                .andExpect(status().isBadRequest());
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
        assertEquals(0, batteryRepository.count());
        assertEquals(0, auditCount());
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
        return sqliteDocument(1, pilotKeys);
    }

    private byte[] sqliteDocumentWithVersion(int version) throws Exception {
        return sqliteDocument(version, List.of());
    }

    private byte[] sqliteDocument(int version, List<String> pilotKeys) throws Exception {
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
                for (String pilotKey : pilotKeys) {
                    statement.execute("insert into battery_pilots (battery_key, pilot_key) values "
                            + "('sqlite-battery', '" + pilotKey + "')");
                }
                statement.execute("insert into charges (key, battery_key, charged_at, capacity_charged, "
                        + "cell_voltages, cell_resistances) values ('sqlite-charge', 'sqlite-battery', "
                        + "'2025-07-08T09:10:11Z', '500.5', '[3.8,3.9]', '[10,11]')");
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
