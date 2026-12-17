package com.flightlog.backend.datatransfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotImage;
import com.flightlog.backend.pilot.PilotImageRepository;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=snapshot-admin",
        "flightlog.bootstrap-admin.password=SyntheticSnapshotAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-backup-snapshot;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class BackupSnapshotConcurrencyTest {
    private static final String ADMIN_PASSWORD = "SyntheticSnapshotAdmin2026!";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private PilotRepository pilotRepository;

    @Autowired
    private PilotImageRepository pilotImageRepository;

    @Autowired
    private AircraftModelRepository modelRepository;

    @Autowired
    private BatteryRepository batteryRepository;

    @Autowired
    private AirfieldRepository airfieldRepository;

    @Autowired
    private FlightRepository flightRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoSpyBean
    private BackupDirectorySnapshotReader directorySnapshotReader;

    @Test
    void concurrentLaterCollectionWriteProducesAConsistentSnapshotOrExplicitFailure() throws Exception {
        UserAccount admin = userRepository.findByUsername("snapshot-admin").orElseThrow();
        admin.setTransferKey("user-snapshot-admin");
        userRepository.saveAndFlush(admin);

        Pilot baselinePilot = new Pilot("Synthetic snapshot baseline pilot", null, null);
        baselinePilot.setTransferKey("pilot-snapshot-baseline");
        baselinePilot = pilotRepository.saveAndFlush(baselinePilot);
        PilotImage pilotImage = new PilotImage(baselinePilot, new byte[] {4, 5, 6});
        pilotImage.setTransferKey("pilot-image-snapshot-baseline");
        pilotImageRepository.saveAndFlush(pilotImage);
        AircraftModel model = new AircraftModel(
                baselinePilot, "Synthetic snapshot model", LocalDate.of(2024, 1, 2),
                ModelStatus.MAINTENANCE_NEEDED, ModelType.DRONE);
        model.setTransferKey("model-snapshot-baseline");
        model = modelRepository.saveAndFlush(model);
        Battery snapshotBattery = new Battery(baselinePilot, "Synthetic snapshot battery", 3,
                new java.math.BigDecimal("2200"), new java.math.BigDecimal("45"));
        snapshotBattery.setTransferKey("battery-snapshot-baseline");
        snapshotBattery = batteryRepository.saveAndFlush(snapshotBattery);
        Airfield airfield = new Airfield("Synthetic snapshot field", 41.0, -72.0);
        airfield.setTransferKey("airfield-snapshot-baseline");
        airfield = airfieldRepository.saveAndFlush(airfield);
        Long modelId = model.getId();
        Long airfieldId = airfield.getId();
        String adminToken = login();

        CountDownLatch directoriesRead = new CountDownLatch(1);
        CountDownLatch allowSnapshotToContinue = new CountDownLatch(1);
        CountDownLatch writerFinished = new CountDownLatch(1);
        AtomicReference<Throwable> writerFailure = new AtomicReference<>();
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            directoriesRead.countDown();
            if (!allowSnapshotToContinue.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("The controlled snapshot writer did not finish.");
            }
            return result;
        }).when(directorySnapshotReader).read();

        Thread writer = new Thread(() -> {
            try {
                if (!directoriesRead.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("The backup did not finish its directory reads.");
                }
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    UserAccount lateUser = new UserAccount(
                            "snapshot-late-user", "synthetic-concurrent-hash", UserRole.PILOT);
                    lateUser.setTransferKey("user-snapshot-late");
                    lateUser = userRepository.saveAndFlush(lateUser);
                    Pilot latePilot = new Pilot("Synthetic concurrent pilot", null, null);
                    latePilot.setTransferKey("pilot-snapshot-late");
                    latePilot.getManagers().add(lateUser);
                    latePilot = pilotRepository.saveAndFlush(latePilot);
                    Airfield storedAirfield = airfieldRepository.findById(airfieldId).orElseThrow();
                    AircraftModel storedModel = modelRepository.findById(modelId).orElseThrow();
                    Flight lateFlight = new Flight(latePilot, storedAirfield, storedModel, Set.of());
                    lateFlight.setTransferKey("flight-snapshot-late");
                    lateFlight.setFlightDetails(Instant.parse("2025-02-03T04:05:06Z"), 60,
                            "Synthetic concurrent flight", null);
                    flightRepository.saveAndFlush(lateFlight);
                });
            } catch (Throwable failure) {
                writerFailure.set(failure);
            } finally {
                writerFinished.countDown();
                allowSnapshotToContinue.countDown();
            }
        }, "synthetic-backup-snapshot-writer");
        writer.start();

        MvcResult result;
        try {
            result = mockMvc.perform(get("/api/data-transfers/backup")
                            .accept(MediaType.APPLICATION_JSON)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andReturn();
        } finally {
            allowSnapshotToContinue.countDown();
            writer.join(5_000);
        }

        assertTrue(writerFinished.await(1, TimeUnit.SECONDS), "The concurrent writer must finish.");
        assertNull(writerFailure.get(), "The synthetic concurrent write must commit.");
        int status = result.getResponse().getStatus();
        if (status == 200) {
            JsonNode snapshot = MAPPER.readTree(result.getResponse().getContentAsByteArray());
            assertCompleteBaselineSnapshot(snapshot);
            assertFalse(snapshotKeys(snapshot.path("users")).contains("user-snapshot-late"));
            assertFalse(snapshotKeys(snapshot.path("pilots")).contains("pilot-snapshot-late"));
            assertFalse(snapshotKeys(snapshot.path("flights")).contains("flight-snapshot-late"));
        } else {
            assertEquals(500, status);
            JsonNode failure = MAPPER.readTree(result.getResponse().getContentAsByteArray());
            assertTrue(failure.path("message").asText().contains("complete backup snapshot"));
            assertFalse(result.getResponse().getContentAsString().contains("\"formatVersion\""));
        }
    }

    private String login() throws Exception {
        String request = MAPPER.writeValueAsString(
                Map.of("username", "snapshot-admin", "password", ADMIN_PASSWORD));
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("token").asText();
    }

    private void assertCompleteBaselineSnapshot(JsonNode snapshot) {
        List<String> collections = List.of(
                "users", "pilots", "models", "batteries", "airfields", "flights", "charges",
                "maintenanceEntries", "modelImages", "pilotImages", "comments", "auditEntries",
                "historicalTargets");
        assertTrue(snapshot.isObject(), "A successful concurrent snapshot must be an object.");
        for (String collection : collections) {
            JsonNode records = snapshot.get(collection);
            assertNotNull(records, collection + " must be present.");
            assertTrue(records.isArray(), collection + " must be an array.");
            records.forEach(record -> assertTrue(record.isObject(), collection + " members must be objects."));
        }

        assertEquals(Set.of("user-snapshot-admin"), snapshotKeys(snapshot.path("users")));
        assertEquals(Set.of("pilot-snapshot-baseline"), snapshotKeys(snapshot.path("pilots")));
        assertEquals(Set.of("model-snapshot-baseline"), snapshotKeys(snapshot.path("models")));
        assertEquals(Set.of("battery-snapshot-baseline"), snapshotKeys(snapshot.path("batteries")));
        assertEquals(Set.of("airfield-snapshot-baseline"), snapshotKeys(snapshot.path("airfields")));
        assertEquals(Set.of("pilot-image-snapshot-baseline"), snapshotKeys(snapshot.path("pilotImages")));
        assertTrue(snapshot.path("flights").isEmpty(), "No baseline flight exists in the fixture.");

        JsonNode user = findByKey(snapshot.path("users"), "user-snapshot-admin");
        assertTrue(user.path("username").isTextual());
        assertEquals("snapshot-admin", user.path("username").textValue());
        assertTrue(user.path("passwordHash").isTextual());
        assertTrue(user.path("role").isTextual());
        assertEquals("ADMIN", user.path("role").textValue());

        JsonNode pilot = findByKey(snapshot.path("pilots"), "pilot-snapshot-baseline");
        assertTrue(pilot.path("name").isTextual());
        assertEquals("Synthetic snapshot baseline pilot", pilot.path("name").textValue());
        assertTrue(pilot.path("managerKeys").isArray());
        assertTrue(pilot.path("managerKeys").isEmpty());
        assertTrue(pilot.path("description").isNull());
        assertTrue(pilot.path("registration").isNull());
        JsonNode pilotImage = findByKey(snapshot.path("pilotImages"), "pilot-image-snapshot-baseline");
        assertTrue(pilotImage.path("pilotKey").isTextual());
        assertEquals("pilot-snapshot-baseline", pilotImage.path("pilotKey").textValue());
        assertTrue(pilotImage.path("imageBase64").isTextual());
        assertEquals(java.util.Base64.getEncoder().encodeToString(new byte[] {4, 5, 6}),
                pilotImage.path("imageBase64").textValue());

        JsonNode model = findByKey(snapshot.path("models"), "model-snapshot-baseline");
        assertTrue(model.path("name").isTextual());
        assertEquals("Synthetic snapshot model", model.path("name").textValue());
        assertTrue(model.path("pilotKeys").isArray());
        assertEquals(Set.of("pilot-snapshot-baseline"), stringValues(model.path("pilotKeys")));
        assertTrue(model.path("buildDate").isTextual());
        assertEquals("2024-01-02", model.path("buildDate").textValue());
        assertTrue(model.path("type").isTextual());
        assertEquals(ModelType.DRONE.name(), model.path("type").textValue());
        assertTrue(model.path("status").isTextual());
        assertEquals(ModelStatus.MAINTENANCE_NEEDED.name(), model.path("status").textValue());
        JsonNode batteryCompatibility = model.path("batteryCompatibility");
        assertTrue(batteryCompatibility.isNull() || batteryCompatibility.isObject());

        JsonNode battery = findByKey(snapshot.path("batteries"), "battery-snapshot-baseline");
        assertTrue(battery.path("pilotKeys").isArray());
        assertEquals(Set.of("pilot-snapshot-baseline"), stringValues(battery.path("pilotKeys")));
        assertFalse(battery.has("pilotKey"));
        JsonNode airfield = findByKey(snapshot.path("airfields"), "airfield-snapshot-baseline");
        assertTrue(airfield.path("name").isTextual());
        assertEquals("Synthetic snapshot field", airfield.path("name").textValue());
        assertTrue(airfield.path("latitude").isNumber());
        assertEquals(41.0, airfield.path("latitude").doubleValue());
        assertTrue(airfield.path("longitude").isNumber());
        assertEquals(-72.0, airfield.path("longitude").doubleValue());
    }

    private Set<String> snapshotKeys(JsonNode records) {
        Set<String> keys = new HashSet<>();
        records.forEach(record -> {
            assertTrue(record.isObject(), "Snapshot records must be objects.");
            JsonNode key = record.get("key");
            assertNotNull(key, "Every baseline record must have a stable key.");
            assertTrue(key.isTextual(), "Stable keys must be strings.");
            keys.add(key.textValue());
        });
        return keys;
    }

    private Set<String> stringValues(JsonNode array) {
        assertTrue(array.isArray());
        Set<String> values = new HashSet<>();
        array.forEach(value -> {
            assertTrue(value.isTextual(), "Relationship keys must be strings.");
            values.add(value.textValue());
        });
        return values;
    }

    private JsonNode findByKey(JsonNode records, String key) {
        for (JsonNode record : records) {
            if (key.equals(record.path("key").asText())) {
                return record;
            }
        }
        throw new AssertionError("Expected baseline snapshot record was not present.");
    }
}
