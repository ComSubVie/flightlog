package com.flightlog.backend.datatransfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.time.Instant;
import java.time.LocalDate;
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
    private AircraftModelRepository modelRepository;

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
        AircraftModel model = new AircraftModel(
                baselinePilot, "Synthetic snapshot model", LocalDate.of(2024, 1, 2),
                ModelStatus.MAINTENANCE_NEEDED, ModelType.DRONE);
        model.setTransferKey("model-snapshot-baseline");
        model = modelRepository.saveAndFlush(model);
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
            assertFalse(snapshot.path("users").findValuesAsText("key").contains("user-snapshot-late"));
            assertFalse(snapshot.path("pilots").findValuesAsText("key").contains("pilot-snapshot-late"));
            assertFalse(snapshot.path("flights").findValuesAsText("key").contains("flight-snapshot-late"));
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
}
