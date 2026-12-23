package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.common.persistence.BaseEntity;
import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.dev.DevSeedService;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;

class DevSeedProfileTest {
    private static final Path TEST_DATA = Path.of("src/test/resources/dev/seed.json");
    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule());
    private static final List<String> MODEL_METADATA_FIELDS = List.of(
            "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes");
    private static final String MODEL_METADATA_DIAGNOSTIC =
            "Dev dataset invalid: models record 'model-one': model metadata is invalid";

    @Test
    void bundledMainSeedStartsAndPersistsItsTwoFlightsAndModels() throws Exception {
        URL bundledResource = Path.of("src/main/resources/dev/seed.json").toRealPath().toUri().toURL();
        ClassLoader parent = Thread.currentThread().getContextClassLoader();
        ClassLoader bundledOnlyLoader = new ClassLoader(parent) {
            @Override
            public URL getResource(String name) {
                return "dev/seed.json".equals(name) ? bundledResource : super.getResource(name);
            }

            @Override
            public Enumeration<URL> getResources(String name) throws IOException {
                return "dev/seed.json".equals(name)
                        ? Collections.enumeration(List.of(bundledResource)) : super.getResources(name);
            }
        };
        assertEquals(bundledResource, new ClassPathResource("dev/seed.json", bundledOnlyLoader).getURL());
        Thread thread = Thread.currentThread();
        ClassLoader originalLoader = thread.getContextClassLoader();
        thread.setContextClassLoader(bundledOnlyLoader);
        try {
            try (ConfigurableApplicationContext context = newWebApplication().run("--spring.profiles.active=dev")) {
                assertFalse(context.getEnvironment().containsProperty("flightlog.dev.data-file"));
                int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
                JsonNode adminLogin = post(port, "/api/auth/login",
                        Map.of("username", "admin", "password", "letmein!"), null);
                JsonNode pilotLogin = post(port, "/api/auth/login",
                        Map.of("username", "dev-pilot", "password", "DevPilot2026!"), null);
                String adminToken = adminLogin.path("token").asText();
                String pilotToken = pilotLogin.path("token").asText();
                assertEquals("ADMIN", adminLogin.path("role").asText());
                assertEquals("PILOT", pilotLogin.path("role").asText());
                assertFalse(adminToken.isBlank());
                assertFalse(pilotToken.isBlank());

                JsonNode userPage = get(port, "/api/users?page=0&size=100", adminToken);
                JsonNode pilotPage = get(port, "/api/pilots?page=0&size=100", adminToken);
                JsonNode modelPage = get(port, "/api/models?page=0&size=100", adminToken);
                JsonNode batteryPage = get(port, "/api/batteries?page=0&size=100", adminToken);
                JsonNode airfieldPage = get(port, "/api/airfields?page=0&size=100", adminToken);
                JsonNode flightPage = get(port, "/api/flights?page=0&size=100", adminToken);
                for (JsonNode page : List.of(userPage, pilotPage, modelPage, batteryPage, airfieldPage, flightPage)) {
                    assertEquals(2L, requiredLong(page, "totalElements"));
                    assertEquals(2, publicRecords(page).size());
                }
                assertEquals(Set.of("admin", "dev-pilot"), usernames(userPage));
                assertEquals("ADMIN", requiredText(findByUsername(userPage, "admin"), "role"));
                assertEquals("PILOT", requiredText(findByUsername(userPage, "dev-pilot"), "role"));
                assertEquals(Set.of("Mara Feldner", "Eva Moser"), names(pilotPage));
                assertEquals(Set.of("E-flite Apprentice STS 1.5m", "DJI Mini 4 Pro"), names(modelPage));
                assertEquals(Set.of("Guide Battery Feldner", "Guide Shared Battery Feldner"), names(batteryPage));
                assertEquals(Set.of("Flugfeld der FMG Amstetten",
                        "Fictional guide field near Graz (Austria)"), names(airfieldPage));
                for (JsonNode airfield : publicRecords(airfieldPage)) {
                    assertEquals("PUBLIC", requiredText(airfield, "visibility"));
                    assertTrue(airfield.path("ownerPilotId").isNull());
                }

                JsonNode pilotReadable = get(port, "/api/pilots?page=0&size=100", pilotToken);
                JsonNode modelReadable = get(port, "/api/models?page=0&size=100", pilotToken);
                JsonNode batteryReadable = get(port, "/api/batteries?page=0&size=100", pilotToken);
                JsonNode airfieldReadable = get(port, "/api/airfields?page=0&size=100", pilotToken);
                JsonNode flightReadable = get(port, "/api/flights?page=0&size=100", pilotToken);
                assertEquals(names(pilotPage), names(pilotReadable));
                assertEquals(names(modelPage), names(modelReadable));
                assertEquals(names(batteryPage), names(batteryReadable));
                assertEquals(names(airfieldPage), names(airfieldReadable));
                for (JsonNode airfield : publicRecords(airfieldReadable)) {
                    assertEquals("PUBLIC", requiredText(airfield, "visibility"));
                    assertTrue(airfield.path("ownerPilotId").isNull());
                }
                assertEquals(2, publicRecords(flightReadable).size());

                Map<String, Long> pilotIds = idsByName(pilotPage);
                Map<String, Long> modelIds = idsByName(modelPage);
                Map<String, Long> batteryIds = idsByName(batteryPage);
                Map<String, Long> airfieldIds = idsByName(airfieldPage);
                JsonNode mara = findByName(pilotPage, "Mara Feldner");
                JsonNode eva = findByName(pilotPage, "Eva Moser");
                assertEquals(Set.of(requiredLong(pilotLogin, "userId")), requiredLongSet(mara, "managerIds"));
                assertEquals(Set.of(requiredLong(pilotLogin, "userId")), requiredLongSet(eva, "managerIds"));
                assertEquals("Fictional development pilot", requiredText(mara, "description"));
                assertEquals("Fictional development pilot", requiredText(eva, "description"));
                assertEquals("SYN-GUIDE-01", requiredText(mara, "registration"));
                assertEquals("SYN-GUIDE-02", requiredText(eva, "registration"));
                assertEquals(1, requiredLongList(mara, "managerIds").size());
                assertEquals(1, requiredLongList(eva, "managerIds").size());

                JsonNode plane = findByName(modelPage, "E-flite Apprentice STS 1.5m");
                JsonNode drone = findByName(modelPage, "DJI Mini 4 Pro");
                assertEquals("READY", requiredText(plane, "status"));
                assertEquals("PLANE", requiredText(plane, "type"));
                assertEquals("2024-04-12", requiredText(plane, "buildDate"));
                assertEquals(Set.of(pilotIds.get("Mara Feldner")), modelPilotIds(plane));
                assertEquals(1, plane.path("pilots").size());
                assertModelPublicFields(plane, modelIds.get("E-flite Apprentice STS 1.5m"),
                        "E-flite Apprentice STS 1.5m", Map.of(pilotIds.get("Mara Feldner"),
                        "Mara Feldner"));
                assertPopulatedModelMetadata(plane);
                assertPopulatedModelMetadata(findByName(modelReadable, "E-flite Apprentice STS 1.5m"));
                assertEquals("READY", requiredText(drone, "status"));
                assertEquals("DRONE", requiredText(drone, "type"));
                assertTrue(drone.path("buildDate").isNull());
                assertEquals(Set.of(pilotIds.get("Mara Feldner"), pilotIds.get("Eva Moser")),
                        modelPilotIds(drone));
                assertEquals(2, drone.path("pilots").size());
                assertModelPublicFields(drone, modelIds.get("DJI Mini 4 Pro"), "DJI Mini 4 Pro",
                        Map.of(pilotIds.get("Mara Feldner"), "Mara Feldner",
                                pilotIds.get("Eva Moser"), "Eva Moser"));
                assertNullModelMetadata(drone);
                assertNullModelMetadata(findByName(modelReadable, "DJI Mini 4 Pro"));

                JsonNode maraBattery = findByName(batteryPage, "Guide Battery Feldner");
                JsonNode sharedBattery = findByName(batteryPage, "Guide Shared Battery Feldner");
                assertBatteryPublicFields(maraBattery, pilotIds.get("Mara Feldner"),
                        3, 1800, 35, "2026-02-01");
                assertBatteryPublicFields(sharedBattery, pilotIds.get("Eva Moser"),
                        3, 2000, 40, "2026-01-02");
                JsonNode amstetten = findByName(airfieldPage, "Flugfeld der FMG Amstetten");
                JsonNode fictionalField = findByName(airfieldPage, "Fictional guide field near Graz (Austria)");
                assertEquals(48.10422, requiredNumber(amstetten, "latitude"), 0.000001);
                assertEquals(14.82294, requiredNumber(amstetten, "longitude"), 0.000001);
                assertEquals(47.071, requiredNumber(fictionalField, "latitude"), 0.000001);
                assertEquals(15.441, requiredNumber(fictionalField, "longitude"), 0.000001);

                Map<String, JsonNode> expectedFlights = Map.of(
                        "Synthetic first flight", findByEvent(flightPage, "Synthetic first flight"),
                        "Synthetic second flight", findByEvent(flightPage, "Synthetic second flight"));
                assertEquals(Set.of("Synthetic first flight", "Synthetic second flight"), expectedFlights.keySet());
                JsonNode maraFlight = expectedFlights.get("Synthetic first flight");
                assertEquals(pilotIds.get("Mara Feldner"), requiredLong(maraFlight, "pilotId"));
                assertEquals(airfieldIds.get("Flugfeld der FMG Amstetten"), requiredLong(maraFlight, "airfieldId"));
                assertEquals(modelIds.get("E-flite Apprentice STS 1.5m"),
                        requiredLong(maraFlight, "modelId"));
                assertEquals(List.of(batteryIds.get("Guide Battery Feldner")),
                        requiredLongList(maraFlight, "batteryIds"));
                assertEquals("Synthetic first flight", requiredText(maraFlight, "event"));
                assertEquals("2026-11-14T12:00:00Z", requiredText(maraFlight, "takeoffAt"));
                assertEquals(300L, requiredLong(maraFlight, "durationSeconds"));
                assertEquals(1L, requiredLong(maraFlight, "takeoffLandingCount"));
                assertFlightPublicFields(maraFlight, modelIds.get("E-flite Apprentice STS 1.5m"),
                        pilotIds.get("Mara Feldner"), airfieldIds.get("Flugfeld der FMG Amstetten"),
                        List.of(batteryIds.get("Guide Battery Feldner")));
                JsonNode evaFlight = expectedFlights.get("Synthetic second flight");
                assertEquals(pilotIds.get("Eva Moser"), requiredLong(evaFlight, "pilotId"));
                assertEquals(airfieldIds.get("Fictional guide field near Graz (Austria)"),
                        requiredLong(evaFlight, "airfieldId"));
                assertEquals(modelIds.get("DJI Mini 4 Pro"), requiredLong(evaFlight, "modelId"));
                assertEquals(List.of(batteryIds.get("Guide Shared Battery Feldner")),
                        requiredLongList(evaFlight, "batteryIds"));
                assertEquals("Synthetic second flight", requiredText(evaFlight, "event"));
                assertEquals("2026-11-14T12:10:00Z", requiredText(evaFlight, "takeoffAt"));
                assertEquals(300L, requiredLong(evaFlight, "durationSeconds"));
                assertEquals(1L, requiredLong(evaFlight, "takeoffLandingCount"));
                assertFlightPublicFields(evaFlight, modelIds.get("DJI Mini 4 Pro"),
                        pilotIds.get("Eva Moser"), airfieldIds.get("Fictional guide field near Graz (Austria)"),
                        List.of(batteryIds.get("Guide Shared Battery Feldner")));

                List<JsonNode> flights = publicRecords(flightPage);
                for (int first = 0; first < flights.size(); first++) {
                    Instant firstStart = Instant.parse(flights.get(first).path("takeoffAt").asText());
                    Instant firstEnd = firstStart.plusSeconds(requiredLong(flights.get(first), "durationSeconds"));
                    for (int second = first + 1; second < flights.size(); second++) {
                        if (requiredLong(flights.get(first), "modelId")
                                == requiredLong(flights.get(second), "modelId")) {
                            Instant secondStart = Instant.parse(flights.get(second).path("takeoffAt").asText());
                            Instant secondEnd = secondStart.plusSeconds(
                                    requiredLong(flights.get(second), "durationSeconds"));
                            assertFalse(firstStart.isBefore(secondEnd) && secondStart.isBefore(firstEnd),
                                    "Seeded flight intervals for the same model must not overlap.");
                        }
                    }
                }
            }
        } finally {
            thread.setContextClassLoader(originalLoader);
        }
    }

    @Test
    void testOwnedDefaultResourceIsolation() throws Exception {
        assertTestFixtureResource(Thread.currentThread().getContextClassLoader());
        try (ConfigurableApplicationContext context = start("--spring.profiles.active=dev")) {
            assertFalse(context.getEnvironment().containsProperty("flightlog.dev.data-file"));
            int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
            JsonNode adminLogin = post(port, "/api/auth/login",
                    Map.of("username", "fixture-admin", "password", "FixtureAdmin2026!"), null);
            JsonNode pilotLogin = post(port, "/api/auth/login",
                    Map.of("username", "fixture-pilot", "password", "FixturePilot2026!"), null);
            String adminToken = adminLogin.path("token").asText();
            String pilotToken = pilotLogin.path("token").asText();
            assertFalse(adminToken.isBlank());
            assertFalse(pilotToken.isBlank());
            assertEquals("ADMIN", adminLogin.path("role").asText());
            assertEquals("PILOT", pilotLogin.path("role").asText());

            JsonNode pilotPage = get(port, "/api/pilots?page=0&size=100", adminToken);
            JsonNode userPage = get(port, "/api/users?page=0&size=100", adminToken);
            JsonNode modelPage = get(port, "/api/models?page=0&size=100", adminToken);
            JsonNode batteryPage = get(port, "/api/batteries?page=0&size=100", adminToken);
            JsonNode airfieldPage = get(port, "/api/airfields?page=0&size=100", adminToken);
            JsonNode flightPage = get(port, "/api/flights?page=0&size=100", adminToken);
            assertEquals(Map.of("admin", "fixture-admin", "manager", "fixture-pilot"),
                    transferKeyValues(context.getBean(UserAccountRepository.class).findAll(),
                            UserAccount::getUsername));
            assertEquals(Map.of("pilot-one", "Avery Example", "pilot-two", "Blake Example"),
                    transferKeyValues(context.getBean(PilotRepository.class).findAll(),
                            Pilot::getName));
            assertEquals(Map.of("model-one", "Sparrow Demo", "model-two", "Glider Demo"),
                    transferKeyValues(context.getBean(AircraftModelRepository.class).findAll(),
                            AircraftModel::getName));
            assertEquals(Map.of("battery-one", "Sparrow Pack", "battery-two", "Glider Pack"),
                    transferKeyValues(context.getBean(BatteryRepository.class).findAll(),
                            Battery::getName));
            assertEquals(Map.of("field-one", "North Meadow Demo", "field-two", "South Ridge Demo"),
                    transferKeyValues(context.getBean(AirfieldRepository.class).findAll(),
                            Airfield::getName));
            assertEquals(Map.of("flight-one", "Synthetic first flight", "flight-two", "Synthetic second flight"),
                    transferKeyValues(context.getBean(FlightRepository.class).findAll(),
                            Flight::getEvent));
            for (JsonNode page : List.of(userPage, pilotPage, modelPage, batteryPage, airfieldPage, flightPage)) {
                for (JsonNode record : publicRecords(page)) {
                    assertFalse(record.has("transferKey"));
                }
            }

            assertEquals(Set.of("Avery Example", "Blake Example"), names(pilotPage));
            assertEquals(2L, requiredLong(userPage, "totalElements"));
            assertEquals(Set.of("fixture-admin", "fixture-pilot"), usernames(userPage));
            assertEquals(Set.of("Sparrow Demo", "Glider Demo"), names(modelPage));
            assertEquals(Set.of("Sparrow Pack", "Glider Pack"), names(batteryPage));
            assertEquals(Set.of("North Meadow Demo", "South Ridge Demo"), names(airfieldPage));
            assertEquals(2, publicRecords(flightPage).size());
            assertEquals(2L, requiredLong(pilotPage, "totalElements"));
            assertEquals(2L, requiredLong(modelPage, "totalElements"));
            assertEquals(2L, requiredLong(batteryPage, "totalElements"));
            assertEquals(2L, requiredLong(airfieldPage, "totalElements"));
            assertEquals(2L, requiredLong(flightPage, "totalElements"));

            Map<String, Long> pilotIds = idsByName(pilotPage);
            Map<String, Long> modelIds = idsByName(modelPage);
            Map<String, Long> batteryIds = idsByName(batteryPage);
            Map<String, Long> airfieldIds = idsByName(airfieldPage);
            JsonNode managedPilot = findByName(pilotPage, "Avery Example");
            assertEquals(Set.of(requiredLong(pilotLogin, "userId")), requiredLongSet(managedPilot, "managerIds"));
            JsonNode unmanagedPilot = findByName(pilotPage, "Blake Example");
            assertEquals(Set.of(), requiredLongSet(unmanagedPilot, "managerIds"));
            assertEquals("Synthetic development pilot", managedPilot.path("description").asText());
            assertEquals("DEV-001", managedPilot.path("registration").asText());
            assertTrue(unmanagedPilot.path("description").isNull());
            assertTrue(unmanagedPilot.path("registration").isNull());

            JsonNode sparrow = findByName(modelPage, "Sparrow Demo");
            JsonNode glider = findByName(modelPage, "Glider Demo");
            assertEquals(1, sparrow.path("pilots").size());
            assertEquals(Set.of(pilotIds.get("Avery Example")), modelPilotIds(sparrow));
            assertEquals("PLANE", sparrow.path("type").asText());
            assertEquals("READY", sparrow.path("status").asText());
            assertEquals("2024-04-12", sparrow.path("buildDate").asText());
            assertNullModelMetadata(sparrow);
            assertEquals(Set.of(pilotIds.get("Blake Example")), modelPilotIds(glider));
            assertEquals("OTHER", glider.path("type").asText());
            assertEquals("BUILDING", glider.path("status").asText());
            assertTrue(glider.path("buildDate").isNull());
            assertNullModelMetadata(glider);
            assertEquals(Set.of("Sparrow Pack", "Glider Pack"), names(batteryPage));
            assertEquals("ACTIVE", findByName(batteryPage, "Sparrow Pack").path("status").asText());
            assertEquals("ACTIVE", findByName(batteryPage, "Glider Pack").path("status").asText());
            assertEquals(4L, requiredLong(findByName(batteryPage, "Sparrow Pack"), "cycles"));
            assertEquals(1L, requiredLong(findByName(batteryPage, "Glider Pack"), "cycles"));
            assertEquals(4L, requiredLong(findByName(batteryPage, "Sparrow Pack"), "cellCount"));
            assertEquals(3000, requiredNumber(
                    findByName(batteryPage, "Sparrow Pack"), "capacity"), 0.00001);
            assertEquals(50, requiredNumber(findByName(batteryPage, "Sparrow Pack"), "cRating"), 0.00001);
            assertEquals(3L, requiredLong(findByName(batteryPage, "Glider Pack"), "cellCount"));
            assertEquals(2200, requiredNumber(findByName(batteryPage, "Glider Pack"), "capacity"), 0.00001);
            assertEquals(30, requiredNumber(findByName(batteryPage, "Glider Pack"), "cRating"), 0.00001);
            assertEquals(Set.of(pilotIds.get("Avery Example")),
                    batteryPilotIds(findByName(batteryPage, "Sparrow Pack")));
            assertEquals(Set.of(pilotIds.get("Blake Example")),
                    batteryPilotIds(findByName(batteryPage, "Glider Pack")));
            assertEquals("2025-03-16", findByName(batteryPage, "Sparrow Pack").path("purchaseDate").asText());
            assertEquals("2025-03-17", findByName(batteryPage, "Glider Pack").path("purchaseDate").asText());
            assertEquals(41.25, requiredNumber(
                    findByName(airfieldPage, "North Meadow Demo"), "latitude"), 0.00001);
            assertEquals(-72.5, requiredNumber(
                    findByName(airfieldPage, "North Meadow Demo"), "longitude"), 0.00001);
            assertEquals(40.75, requiredNumber(
                    findByName(airfieldPage, "South Ridge Demo"), "latitude"), 0.00001);
            assertEquals(-71.9, requiredNumber(
                    findByName(airfieldPage, "South Ridge Demo"), "longitude"), 0.00001);

            JsonNode sparrowFlight = findByEvent(flightPage, "Synthetic first flight");
            assertEquals(pilotIds.get("Avery Example"), requiredLong(sparrowFlight, "pilotId"));
            assertEquals(airfieldIds.get("North Meadow Demo"), requiredLong(sparrowFlight, "airfieldId"));
            assertEquals(modelIds.get("Sparrow Demo"), requiredLong(sparrowFlight, "modelId"));
            assertEquals(List.of(batteryIds.get("Sparrow Pack")), requiredLongList(sparrowFlight, "batteryIds"));
            assertEquals(720L, requiredLong(sparrowFlight, "durationSeconds"));
            assertEquals(1L, requiredLong(sparrowFlight, "takeoffLandingCount"));
            assertEquals("2025-06-01T14:30:00Z", sparrowFlight.path("takeoffAt").asText());
            JsonNode gliderFlight = findByEvent(flightPage, "Synthetic second flight");
            assertEquals(pilotIds.get("Blake Example"), requiredLong(gliderFlight, "pilotId"));
            assertEquals(airfieldIds.get("South Ridge Demo"), requiredLong(gliderFlight, "airfieldId"));
            assertEquals(modelIds.get("Glider Demo"), requiredLong(gliderFlight, "modelId"));
            assertEquals(List.of(batteryIds.get("Glider Pack")), requiredLongList(gliderFlight, "batteryIds"));
            assertEquals(540L, requiredLong(gliderFlight, "durationSeconds"));
            assertEquals(1L, requiredLong(gliderFlight, "takeoffLandingCount"));
            assertEquals("2025-06-02T15:15:00Z", gliderFlight.path("takeoffAt").asText());

            UserAccountRepository users = context.getBean(UserAccountRepository.class);
            PasswordEncoder encoder = context.getBean(PasswordEncoder.class);
            var storedAdmin = users.findByUsername("fixture-admin").orElseThrow();
            var storedPilot = users.findByUsername("fixture-pilot").orElseThrow();
            assertNotEquals("FixtureAdmin2026!", storedAdmin.getPasswordHash());
            assertNotEquals("FixturePilot2026!", storedPilot.getPasswordHash());
            assertTrue(encoder.matches("FixtureAdmin2026!", storedAdmin.getPasswordHash()));
            assertTrue(encoder.matches("FixturePilot2026!", storedPilot.getPasswordHash()));
            assertEquals("fixture-admin", storedAdmin.getName());
            assertEquals("fixture-pilot", storedPilot.getName());
            assertNull(storedAdmin.getEmail());
            assertNull(storedPilot.getEmail());

            EntityExchangeResult<String> update = exchange(port, "/api/pilots/" + pilotIds.get("Avery Example"),
                    HttpMethod.PUT, Map.of("name", "Avery Example", "description", "Updated synthetic pilot",
                            "registration", "DEV-001"), pilotToken);
            assertEquals(200, update.getStatus().value());
            assertEquals("Updated synthetic pilot", findByName(
                    get(port, "/api/pilots?page=0&size=100", adminToken), "Avery Example")
                    .path("description").asText());
            assertEquals(403, exchange(port,
                    "/api/pilots/" + pilotIds.get("Blake Example"), HttpMethod.PUT,
                    Map.of("name", "Blake Example", "description", "Not managed", "registration", "DEV-002"),
                    pilotToken).getStatus().value());
        }
    }

    @Test
    void testOwnedDefaultResourceIgnoresLowerPriorityCompetingResource() throws Exception {
        URL testResource = new ClassPathResource("dev/seed.json").getURL();
        Path competingDirectory = Files.createTempDirectory("flightlog competing dev resource ");
        Path competingFile = competingDirectory.resolve("seed.json");
        ObjectNode competingData = (ObjectNode) readTestFixture().deepCopy();
        ((ObjectNode) findByKey(competingData.path("pilots"), "pilot-one")).put("name", "Lower Priority Pilot");
        Files.writeString(competingFile, MAPPER.writeValueAsString(competingData));
        URL competingResource = competingFile.toUri().toURL();

        ClassLoader parent = Thread.currentThread().getContextClassLoader();
        ClassLoader controlledLoader = new ClassLoader(parent) {
            @Override
            public URL getResource(String name) {
                if ("dev/seed.json".equals(name)) {
                    try {
                        Enumeration<URL> orderedResources = getResources(name);
                        return orderedResources.hasMoreElements() ? orderedResources.nextElement() : null;
                    } catch (IOException exception) {
                        throw new IllegalStateException("Unable to resolve ordered synthetic resources", exception);
                    }
                }
                return super.getResource(name);
            }

            @Override
            public Enumeration<URL> getResources(String name) throws IOException {
                if ("dev/seed.json".equals(name)) {
                    return Collections.enumeration(List.of(testResource, competingResource));
                }
                return super.getResources(name);
            }
        };
        assertTestFixtureResource(controlledLoader);
        assertEquals(List.of(testResource, competingResource),
                Collections.list(controlledLoader.getResources("dev/seed.json")));
        assertNotEquals(testResource, competingResource);
        assertEquals("Lower Priority Pilot",
                findByKey(competingData.path("pilots"), "pilot-one").path("name").asText());

        SpringApplication application = newWebApplication();
        Thread thread = Thread.currentThread();
        ClassLoader originalLoader = thread.getContextClassLoader();
        thread.setContextClassLoader(controlledLoader);
        try {
            ClassPathResource effectiveResource = new ClassPathResource(
                    "dev/seed.json", thread.getContextClassLoader());
            assertEquals(testResource, effectiveResource.getURL());
            assertTestFixtureResource(thread.getContextClassLoader());
            try (ConfigurableApplicationContext context = application.run("--spring.profiles.active=dev")) {
                assertFalse(context.getEnvironment().containsProperty("flightlog.dev.data-file"));
                int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
                JsonNode admin = post(port, "/api/auth/login",
                        Map.of("username", "fixture-admin", "password", "FixtureAdmin2026!"), null);
                assertEquals("ADMIN", admin.path("role").asText());
                JsonNode pilots = get(port, "/api/pilots?page=0&size=100", admin.path("token").asText());
                assertEquals(Set.of("Avery Example", "Blake Example"), names(pilots));
                assertFalse(names(pilots).contains("Lower Priority Pilot"));
                assertEquals(2, context.getBean(UserAccountRepository.class).count());
                assertEquals(2, context.getBean(PilotRepository.class).count());
            }
        } finally {
            thread.setContextClassLoader(originalLoader);
        }
    }

    @Test
    void testOwnedSeedAcceptsMultiPilotBatteryAssociationsAndValidatesFlightAssociations() throws Exception {
        Path directory = Files.createTempDirectory("flightlog multi pilot seed ");
        JsonNode original = readTestFixture();
        ObjectNode seed = (ObjectNode) original.deepCopy();
        ObjectNode sharedBattery = (ObjectNode) findByKey(seed.path("batteries"), "battery-two");
        sharedBattery.remove("pilotKey");
        sharedBattery.putArray("pilotKeys").add("pilot-two").add("pilot-one");
        ObjectNode firstFlight = (ObjectNode) findByKey(seed.path("flights"), "flight-one");
        firstFlight.putArray("batteryKeys").add("battery-two");
        ObjectNode secondFlight = (ObjectNode) findByKey(seed.path("flights"), "flight-two");
        secondFlight.putArray("batteryKeys").add("battery-two");
        Path file = directory.resolve("multi pilot seed.json");
        Files.writeString(file, MAPPER.writeValueAsString(seed));

        try (ConfigurableApplicationContext context = start(
                "--spring.profiles.active=dev", "--flightlog.dev.data-file=" + file)) {
            int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
            JsonNode adminLogin = post(port, "/api/auth/login",
                    Map.of("username", "fixture-admin", "password", "FixtureAdmin2026!"), null);
            String token = adminLogin.path("token").asText();
            JsonNode pilots = get(port, "/api/pilots?page=0&size=100", token);
            Map<String, Long> pilotIds = idsByName(pilots);
            JsonNode batteries = get(port, "/api/batteries?page=0&size=100", token);
            assertEquals(Set.of("Sparrow Pack", "Glider Pack"), names(batteries));
            JsonNode shared = findByName(batteries, "Glider Pack");
            assertEquals(Set.of(pilotIds.get("Avery Example"), pilotIds.get("Blake Example")),
                    batteryPilotIds(shared));
            assertEquals(2, shared.path("pilots").size());
            JsonNode own = findByName(batteries, "Sparrow Pack");
            assertEquals(Set.of(pilotIds.get("Avery Example")), batteryPilotIds(own));
            long sharedId = requiredLong(shared, "id");
            List<JsonNode> flights = publicRecords(get(port, "/api/flights?page=0&size=100", token));
            for (JsonNode flight : flights) {
                assertEquals(List.of(sharedId), requiredLongList(flight, "batteryIds"));
            }
        }
    }

    @Test
    void testOwnedSeedImportsRetiredModelStatusAndRejectsInvalidStatus() throws Exception {
        Path directory = Files.createTempDirectory("flightlog retired model seed ");
        ObjectNode seed = (ObjectNode) readTestFixture().deepCopy();
        seed.withArray("models").add(MAPPER.readTree("""
                {"key":"model-retired","name":"Retired Demo","buildDate":"2024-07-08","status":"RETIRED",
                 "type":"DRONE","pilotKeys":["pilot-one"]}
                """));
        Path file = directory.resolve("retired model seed.json");
        Files.writeString(file, MAPPER.writeValueAsString(seed));
        try (ConfigurableApplicationContext context = start("--spring.profiles.active=dev",
                "--flightlog.dev.data-file=" + file)) {
            int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
            String token = post(port, "/api/auth/login",
                    Map.of("username", "fixture-admin", "password", "FixtureAdmin2026!"), null)
                    .path("token").asText();
            JsonNode models = get(port, "/api/models?page=0&size=100", token);
            assertEquals(Set.of("Sparrow Demo", "Glider Demo", "Retired Demo"), names(models));
            assertEquals("RETIRED", requiredText(findByName(models, "Retired Demo"), "status"));
            assertEquals("READY", requiredText(findByName(models, "Sparrow Demo"), "status"));
            assertEquals("BUILDING", requiredText(findByName(models, "Glider Demo"), "status"));
        }
        ObjectNode invalid = seed.deepCopy();
        ((ObjectNode) findByKey(invalid.path("models"), "model-retired")).put("status", "FLYING");
        Path invalidFile = directory.resolve("invalid model status seed.json");
        Files.writeString(invalidFile, MAPPER.writeValueAsString(invalid));
        expectStartupFailure(invalidFile, "models");
    }

    @Test
    void testOwnedResourceGuard() throws Exception {
        assertTestFixtureResource(Thread.currentThread().getContextClassLoader());
        JsonNode fixture = readTestFixture();
        assertEquals(6, fixture.size());
        for (String collection : List.of("users", "pilots", "models", "batteries", "airfields", "flights")) {
            assertEquals(2, fixture.path(collection).size(), collection);
        }

        Path selected = Files.createTempDirectory("flightlog selected fixture ").resolve("valid seed.json");
        Files.copy(TEST_DATA, selected);
        try (ConfigurableApplicationContext context = start("--spring.profiles.active=dev",
                "--flightlog.dev.data-file=" + selected)) {
            int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
            JsonNode adminLogin = post(port, "/api/auth/login",
                    Map.of("username", "fixture-admin", "password", "FixtureAdmin2026!"), null);
            assertEquals("ADMIN", adminLogin.path("role").asText());
            String token = adminLogin.path("token").asText();
            assertEquals(Set.of("fixture-admin", "fixture-pilot"),
                    usernames(get(port, "/api/users?page=0&size=100", token)));
            assertEquals(Set.of("Avery Example", "Blake Example"),
                    names(get(port, "/api/pilots?page=0&size=100", token)));
        }
        Path missing = selected.resolveSibling("missing selected seed.json");
        expectStartupFailure(missing, "Selected dev dataset file");
    }

    @Test
    void testOwnedExternalSelection() throws Exception {
        Path directory = Files.createTempDirectory("flightlog synthetic dev t5 ");
        Path external = directory.resolve("replaceable seed.json");
        JsonNode original = readTestFixture();
        ObjectNode extended = (ObjectNode) original.deepCopy();
        ((ObjectNode) findByKey(extended.path("pilots"), "pilot-one")).put("name", "External Avery");
        extended.withArray("pilots").add(MAPPER.readTree("""
                {"key":"pilot-extra","name":"Casey External","description":"Synthetic extension",
                 "registration":"DEV-003","managerKeys":["manager"]}
                """));
        extended.withArray("models").add(MAPPER.readTree("""
                {"key":"model-extra","name":"Extra Demo","buildDate":"2024-01-02","status":"READY",
                 "type":"DRONE","pilotKeys":["pilot-extra"]}
                """));
        extended.withArray("batteries").add(MAPPER.readTree("""
                {"key":"battery-extra","pilotKey":"pilot-extra","name":"Extra Pack","cellCount":4,
                 "capacity":3000,"cRating":50,"cycles":0,"purchaseDate":"2025-01-02","status":"ACTIVE"}
                """));
        extended.withArray("airfields").add(MAPPER.readTree("""
                {"key":"field-extra","name":"Extra Field","latitude":0.5,"longitude":1.5}
                """));
        extended.withArray("flights").add(MAPPER.readTree("""
                {"key":"flight-extra","pilotKey":"pilot-extra","airfieldKey":"field-extra",
                 "modelKey":"model-extra","batteryKeys":["battery-extra"],
                 "takeoffAt":"2025-06-03T11:00:00Z","durationSeconds":360,
                 "takeoffLandingCount":8,"event":"External flight"}
                """));
        removeByKey(extended, "models", "model-one");
        removeByKey(extended, "batteries", "battery-one");
        removeByKey(extended, "airfields", "field-one");
        removeByKey(extended, "flights", "flight-one");
        reverse(extended, "users");
        reverse(extended, "pilots");
        reverse(extended, "models");
        reverse(extended, "batteries");
        reverse(extended, "airfields");
        reverse(extended, "flights");
        Files.writeString(external, MAPPER.writeValueAsString(extended));

        try (ConfigurableApplicationContext context = start(
                "--spring.profiles.active=dev", "--flightlog.dev.data-file=" + external)) {
            int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
            JsonNode adminLogin = post(port, "/api/auth/login",
                    Map.of("username", "fixture-admin", "password", "FixtureAdmin2026!"), null);
            assertEquals("ADMIN", adminLogin.path("role").asText());
            JsonNode managerLogin = post(port, "/api/auth/login",
                    Map.of("username", "fixture-pilot", "password", "FixturePilot2026!"), null);
            assertEquals("PILOT", managerLogin.path("role").asText());
            String token = adminLogin.path("token").asText();
            JsonNode pilots = get(port, "/api/pilots?page=0&size=100", token);
            assertEquals(Set.of("External Avery", "Blake Example", "Casey External"), names(pilots));
            assertEquals(3L, requiredLong(pilots, "totalElements"));
            JsonNode externalAvery = findByName(pilots, "External Avery");
            assertEquals("Synthetic development pilot", externalAvery.path("description").asText());
            assertEquals("DEV-001", externalAvery.path("registration").asText());
            JsonNode casey = findByName(pilots, "Casey External");
            assertEquals("Synthetic extension", casey.path("description").asText());
            assertEquals("DEV-003", casey.path("registration").asText());
            Map<String, Long> pilotIds = idsByName(pilots);
            assertEquals(Set.of(requiredLong(managerLogin, "userId")),
                    requiredLongSet(externalAvery, "managerIds"));
            JsonNode models = get(port, "/api/models?page=0&size=100", token);
            assertEquals(Set.of("Glider Demo", "Extra Demo"), names(models));
            assertEquals(2L, requiredLong(models, "totalElements"));
            JsonNode gliderModel = findByName(models, "Glider Demo");
            assertEquals(Set.of(pilotIds.get("Blake Example")), modelPilotIds(gliderModel));
            JsonNode batteries = get(port, "/api/batteries?page=0&size=100", token);
            assertEquals(Set.of("Glider Pack", "Extra Pack"), names(batteries));
            assertEquals(2L, requiredLong(batteries, "totalElements"));
            JsonNode gliderBattery = findByName(batteries, "Glider Pack");
            assertEquals(Set.of(pilotIds.get("Blake Example")), batteryPilotIds(gliderBattery));
            JsonNode fields = get(port, "/api/airfields?page=0&size=100", token);
            assertEquals(Set.of("South Ridge Demo", "Extra Field"), names(fields));
            assertEquals(2L, requiredLong(fields, "totalElements"));
            JsonNode selectedFixtureAirfield = findByName(fields, "South Ridge Demo");
            for (String scalar : List.of("elevationMeters", "websiteUrl", "madbId")) {
                assertTrue(selectedFixtureAirfield.has(scalar),
                        "A selected six-array fixture airfield exposes " + scalar);
                assertTrue(selectedFixtureAirfield.get(scalar).isNull(),
                        "A selected six-array fixture defaults " + scalar + " to null");
            }
            assertTrue(selectedFixtureAirfield.has("types"));
            assertTrue(selectedFixtureAirfield.get("types").isArray());
            assertTrue(selectedFixtureAirfield.get("types").isEmpty());
            JsonNode flights = get(port, "/api/flights?page=0&size=100", token);
            assertEquals(2L, requiredLong(flights, "totalElements"));
            assertEquals(Set.of("Synthetic second flight", "External flight"),
                    publicRecords(flights).stream().map(record -> requiredText(record, "event"))
                            .collect(Collectors.toSet()));
            long pilotId = requiredLong(casey, "id");
            assertEquals(Set.of(requiredLong(managerLogin, "userId")),
                    requiredLongSet(casey, "managerIds"));
            long modelId = requiredLong(findByName(models, "Extra Demo"), "id");
            long batteryId = requiredLong(findByName(batteries, "Extra Pack"), "id");
            JsonNode extraModel = findByName(models, "Extra Demo");
            assertEquals("DRONE", extraModel.path("type").asText());
            assertEquals("READY", extraModel.path("status").asText());
            assertEquals("2024-01-02", extraModel.path("buildDate").asText());
            assertEquals(Set.of(pilotId), modelPilotIds(extraModel));
            JsonNode extraBattery = findByName(batteries, "Extra Pack");
            assertEquals(Set.of(pilotId), batteryPilotIds(extraBattery));
            assertEquals("ACTIVE", extraBattery.path("status").asText());
            assertEquals(0L, requiredLong(extraBattery, "cycles"));
            assertEquals(4L, requiredLong(extraBattery, "cellCount"));
            assertEquals(3000, requiredNumber(extraBattery, "capacity"), 0.00001);
            assertEquals(50, requiredNumber(extraBattery, "cRating"), 0.00001);
            assertEquals("2025-01-02", extraBattery.path("purchaseDate").asText());
            JsonNode extraAirfield = findByName(
                    get(port, "/api/airfields?page=0&size=100", token), "Extra Field");
            assertEquals(0.5, requiredNumber(extraAirfield, "latitude"), 0.00001);
            assertEquals(1.5, requiredNumber(extraAirfield, "longitude"), 0.00001);
            JsonNode extraFlight = findByEvent(flights, "External flight");
            assertEquals(pilotId, requiredLong(extraFlight, "pilotId"));
            assertEquals(requiredLong(extraAirfield, "id"), requiredLong(extraFlight, "airfieldId"));
            assertEquals(modelId, requiredLong(extraFlight, "modelId"));
            assertEquals(List.of(batteryId), requiredLongList(extraFlight, "batteryIds"));
            assertEquals(360L, requiredLong(extraFlight, "durationSeconds"));
            assertEquals(8L, requiredLong(extraFlight, "takeoffLandingCount"));
            JsonNode secondFlight = findByEvent(flights, "Synthetic second flight");
            assertEquals(pilotIds.get("Blake Example"), requiredLong(secondFlight, "pilotId"));
            assertEquals(requiredLong(findByName(fields, "South Ridge Demo"), "id"),
                    requiredLong(secondFlight, "airfieldId"));
            assertEquals(requiredLong(gliderModel, "id"), requiredLong(secondFlight, "modelId"));
            assertEquals(List.of(requiredLong(gliderBattery, "id")),
                    requiredLongList(secondFlight, "batteryIds"));
            assertEquals("2025-06-03T11:00:00Z", extraFlight.path("takeoffAt").asText());
            assertFalse(names(models).contains("Sparrow Demo"));
            assertFalse(names(batteries).contains("Sparrow Pack"));
            assertFalse(names(fields).contains("North Meadow Demo"));
            assertEquals(Set.of("fixture-admin", "fixture-pilot"), usernames(
                    get(port, "/api/users?page=0&size=100", token)));
            assertEquals(Map.of("admin", "fixture-admin", "manager", "fixture-pilot"),
                    transferKeyValues(context.getBean(UserAccountRepository.class).findAll(),
                            UserAccount::getUsername));
            assertEquals(Map.of("pilot-one", "External Avery", "pilot-two", "Blake Example",
                            "pilot-extra", "Casey External"),
                    transferKeyValues(context.getBean(PilotRepository.class).findAll(),
                            Pilot::getName));
            assertEquals(Map.of("model-two", "Glider Demo", "model-extra", "Extra Demo"),
                    transferKeyValues(context.getBean(AircraftModelRepository.class).findAll(),
                            AircraftModel::getName));
            assertEquals(Map.of("battery-two", "Glider Pack", "battery-extra", "Extra Pack"),
                    transferKeyValues(context.getBean(BatteryRepository.class).findAll(),
                            Battery::getName));
            assertEquals(Map.of("field-two", "South Ridge Demo", "field-extra", "Extra Field"),
                    transferKeyValues(context.getBean(AirfieldRepository.class).findAll(),
                            Airfield::getName));
            assertEquals(Map.of("flight-two", "Synthetic second flight", "flight-extra", "External flight"),
                    transferKeyValues(context.getBean(FlightRepository.class).findAll(),
                            Flight::getEvent));
        }

        ((ObjectNode) findByKey(extended.path("pilots"), "pilot-extra")).put("name", "Reloaded External Pilot");
        Files.writeString(external, MAPPER.writeValueAsString(extended));
        SpringApplication environmentApplication = newWebApplication();
        StandardEnvironment selectedFileEnvironment = isolatedEnvironment();
        selectedFileEnvironment.getPropertySources().addFirst(new SystemEnvironmentPropertySource(
                "synthetic-selected-file", Map.of("FLIGHTLOG_DEV_DATA_FILE", external.toString())));
        environmentApplication.setEnvironment(selectedFileEnvironment);
        try (ConfigurableApplicationContext context = environmentApplication.run("--spring.profiles.active=dev")) {
            assertEquals(external.toString(), context.getEnvironment().getProperty("flightlog.dev.data-file"));
            int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
            String token = login(port, "fixture-admin", "FixtureAdmin2026!");
            JsonNode pilots = get(port, "/api/pilots?page=0&size=100", token);
            assertEquals(Set.of("External Avery", "Blake Example", "Reloaded External Pilot"), names(pilots));
            assertEquals(3L, requiredLong(pilots, "totalElements"));
        }
    }

    @Test
    void testOwnedFreshRestartDiscardsMutation() throws Exception {
        Map<String, JsonNode> inventoryBeforeRestart;
        try (ConfigurableApplicationContext first = start("--spring.profiles.active=dev")) {
            int port = first.getEnvironment().getProperty("local.server.port", Integer.class);
            String token = login(port, "fixture-admin", "FixtureAdmin2026!");
            inventoryBeforeRestart = publicInventory(port, token);
            assertEquals(Set.of("North Meadow Demo", "South Ridge Demo"),
                    names(get(port, "/api/airfields?page=0&size=100", token)));
            assertEquals(201, exchange(port, "/api/airfields", HttpMethod.POST,
                    Map.of("name", "Ephemeral Field", "latitude", 1.0, "longitude", 2.0), token)
                    .getStatus().value());
            assertEquals(3L, requiredLong(
                    get(port, "/api/airfields?page=0&size=100", token), "totalElements"));
        }
        try (ConfigurableApplicationContext second = start("--spring.profiles.active=dev")) {
            int port = second.getEnvironment().getProperty("local.server.port", Integer.class);
            String token = login(port, "fixture-admin", "FixtureAdmin2026!");
            JsonNode fields = get(port, "/api/airfields?page=0&size=100", token);
            assertEquals(2L, requiredLong(fields, "totalElements"));
            assertEquals(Set.of("North Meadow Demo", "South Ridge Demo"), names(fields));
            JsonNode users = get(port, "/api/users?page=0&size=100", token);
            assertEquals(2L, requiredLong(users, "totalElements"));
            assertEquals(Set.of("fixture-admin", "fixture-pilot"), usernames(users));
            assertEquals(inventoryBeforeRestart, publicInventory(port, token));
        }
    }

    @Test
    void testOwnedDatasourceIsIsolatedFromSyntheticPersistentOverrides() throws Exception {
        Path directory = Files.createTempDirectory("flightlog unsafe datasource ");
        Path environmentDatabase = directory.resolve("environment-db");
        Path commandLineDatabase = directory.resolve("command-line-db");
        SpringApplication application = newWebApplication();
        StandardEnvironment environment = isolatedEnvironment();
        environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource("synthetic-environment", Map.of(
                "SPRING_DATASOURCE_URL", "jdbc:h2:file:" + environmentDatabase,
                "SPRING_JPA_HIBERNATE_DDL_AUTO", "create-drop",
                "SPRING_SQL_INIT_MODE", "always")));
        application.setEnvironment(environment);
        try (ConfigurableApplicationContext context = application.run("--spring.profiles.active=dev")) {
            assertEquals("jdbc:h2:file:" + environmentDatabase,
                    context.getEnvironment().getProperty("spring.datasource.url"));
            assertEquals("create-drop", context.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto"));
            String actualUrl = context.getBean(javax.sql.DataSource.class).getConnection().getMetaData().getURL();
            assertTrue(actualUrl.startsWith("jdbc:h2:mem:flightlog-dev-"), actualUrl);
            assertFalse(Files.exists(Path.of(environmentDatabase + ".mv.db")));
        }
        try (ConfigurableApplicationContext context = start("--spring.profiles.active=dev",
                "--spring.datasource.url=jdbc:h2:file:" + commandLineDatabase,
                "--spring.jpa.hibernate.ddl-auto=create", "--spring.sql.init.mode=always")) {
            assertEquals("jdbc:h2:file:" + commandLineDatabase,
                    context.getEnvironment().getProperty("spring.datasource.url"));
            assertEquals("create", context.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto"));
            String actualUrl = context.getBean(javax.sql.DataSource.class).getConnection().getMetaData().getURL();
            assertTrue(actualUrl.startsWith("jdbc:h2:mem:flightlog-dev-"), actualUrl);
            assertFalse(Files.exists(Path.of(commandLineDatabase + ".mv.db")));
        }
    }

    @Test
    void testOwnedInactiveProfileKeepsOrdinaryBootstrap() throws Exception {
        Path missing = Files.createTempDirectory("flightlog missing file ").resolve("missing.json");
        try (ConfigurableApplicationContext context = start("--spring.profiles.active=default",
                "--spring.datasource.url=jdbc:h2:mem:ordinary-" + UUID.randomUUID(),
                "--flightlog.dev.data-file=" + missing,
                "--flightlog.bootstrap-admin.username=ordinary-admin",
                "--flightlog.bootstrap-admin.password=OrdinaryAdmin2026!")) {
            assertEquals(1, context.getBean(UserAccountRepository.class).count());
            assertEquals("ordinary-admin", context.getBean(UserAccountRepository.class)
                    .findByUsername("ordinary-admin").orElseThrow().getUsername());
            assertEquals(0, context.getBean(PilotRepository.class).count());
            int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
            JsonNode login = post(port, "/api/auth/login",
                    Map.of("username", "ordinary-admin", "password", "OrdinaryAdmin2026!"), null);
            assertEquals("ADMIN", login.path("role").asText());
            assertFalse(login.path("token").asText().isBlank());
        }
    }

    @Test
    void testOwnedDevBootstrapIgnoresSyntheticInheritedCredentials() throws Exception {
        for (String inheritedUsername : List.of("synthetic-inherited-admin", "fixture-admin")) {
            SpringApplication application = newWebApplication();
            StandardEnvironment environment = isolatedEnvironment();
            environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource(
                    "synthetic-bootstrap-admin", Map.of(
                            "FLIGHTLOG_BOOTSTRAP_ADMIN_USERNAME", inheritedUsername,
                            "FLIGHTLOG_BOOTSTRAP_ADMIN_PASSWORD", "SyntheticInheritedBootstrap2026!")));
            application.setEnvironment(environment);

            try (ConfigurableApplicationContext context = application.run("--spring.profiles.active=dev")) {
                int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
                JsonNode adminLogin = post(port, "/api/auth/login",
                        Map.of("username", "fixture-admin", "password", "FixtureAdmin2026!"), null);
                JsonNode pilotLogin = post(port, "/api/auth/login",
                        Map.of("username", "fixture-pilot", "password", "FixturePilot2026!"), null);
                assertEquals("ADMIN", adminLogin.path("role").asText());
                assertEquals("PILOT", pilotLogin.path("role").asText());
                assertFalse(adminLogin.path("token").asText().isBlank());
                assertFalse(pilotLogin.path("token").asText().isBlank());

                JsonNode users = get(port, "/api/users?page=0&size=100", adminLogin.path("token").asText());
                assertEquals(2L, requiredLong(users, "totalElements"));
                assertEquals(Set.of("fixture-admin", "fixture-pilot"), usernames(users));
                assertTrue(exchange(port, "/api/auth/login", HttpMethod.POST,
                        Map.of("username", inheritedUsername, "password", "SyntheticInheritedBootstrap2026!"),
                        null).getStatus().is4xxClientError());
            }
        }
    }

    @Test
    void testOwnedStrictValidationFailuresAreSanitized() throws Exception {
        Path directory = Files.createTempDirectory("flightlog invalid dataset ");
        expectStartupFailure(directory.resolve("missing seed.json"), "Selected dev dataset file");
        expectStartupFailure(directory, "Selected dev dataset file");
        expectInvalidJson(directory, "not json", "malformed");

        JsonNode base = readTestFixture();
        JsonNode overlappingSeed = base.deepCopy();
        JsonNode overlappingFlight = overlappingSeed.path("flights").get(0).deepCopy();
        ((ObjectNode) overlappingFlight).put("key", "synthetic-overlap-flight");
        ((ArrayNode) overlappingSeed.path("flights")).add(overlappingFlight);
        Path overlapFile = directory.resolve("overlapping-seed.json");
        Files.writeString(overlapFile, MAPPER.writeValueAsString(overlappingSeed));
        expectStartupFailure(overlapFile, "same-model flight intervals");

        List<InvalidCase> cases = new ArrayList<>();
        cases.add(new InvalidCase("unknown field", node -> ((ObjectNode) node.path("pilots").get(0))
                .put("privateUnknown", "do-not-log-this"), "pilots"));
        cases.add(new InvalidCase("duplicate key", node -> ((ObjectNode) node.path("pilots").get(1))
                .put("key", "pilot-one"), "duplicate key"));
        cases.add(new InvalidCase("dangling reference", node -> ((ObjectNode) node.path("flights").get(0))
                .put("airfieldKey", "not-a-field"), "airfieldKey"));
        cases.add(new InvalidCase("invalid enum", node -> ((ObjectNode) node.path("models").get(0))
                .put("status", "FLYING"), "models"));
        cases.add(new InvalidCase("invalid numeric", node -> ((ObjectNode) node.path("batteries").get(0))
                .put("cellCount", 0), "cellCount"));
        cases.add(new InvalidCase("invalid date", node -> ((ObjectNode) node.path("batteries").get(0))
                .put("purchaseDate", "not-a-date"), "purchaseDate"));
        cases.add(new InvalidCase("invalid password", node -> ((ObjectNode) node.path("users").get(0))
                .put("password", "Secret-that-must-not-be-logged-" + "x".repeat(60)), "password"));
        cases.add(new InvalidCase("invalid manager role", node -> ((ObjectNode) node.path("users").get(1))
                .put("role", "VIEWER"), "PILOT users"));
        cases.add(new InvalidCase("pilot-model mismatch", node -> ((ObjectNode) node.path("flights").get(0))
                .put("modelKey", "model-two"), "associated with modelKey"));
        cases.add(new InvalidCase("retired battery reference", node -> ((ObjectNode) node.path("batteries").get(0))
                .put("status", "RETIRED"), "active batteries"));
        cases.add(new InvalidCase("wrong-pilot battery reference", node -> ((ObjectNode) node.path("flights").get(0))
                .putArray("batteryKeys").add("battery-two"), "belonging to pilotKey"));
        cases.add(new InvalidCase("battery with both pilot properties", node -> {
            ObjectNode battery = (ObjectNode) node.path("batteries").get(0);
            battery.putArray("pilotKeys").add("pilot-one");
        }, "exactly one of pilotKey or pilotKeys"));
        cases.add(new InvalidCase("battery with no pilot property", node -> {
            ObjectNode battery = (ObjectNode) node.path("batteries").get(0);
            battery.remove("pilotKey");
        }, "exactly one of pilotKey or pilotKeys"));
        cases.add(new InvalidCase("model wingspan zero", modelMetadata("wingspanMm", 0),
                MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model wingspan above maximum", modelMetadata("wingspanMm", 2147483648L),
                MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model wingspan fractional", modelMetadata("wingspanMm", 1500.5),
                MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model length zero", modelMetadata("lengthMm", 0),
                MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model length above maximum", modelMetadata("lengthMm", 2147483648L),
                MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model length fractional", modelMetadata("lengthMm", 1080.25),
                MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model weight zero", modelMetadata("weightGrams", 0),
                MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model weight negative", modelMetadata("weightGrams", -12.5),
                MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model weight non-numeric", modelMetadata("weightGrams", "not-a-number"),
                "Dev dataset JSON is invalid near models.record.weightGrams"));
        cases.add(new InvalidCase("model manufacturer too long",
                modelMetadata("manufacturer", "m".repeat(121)), MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model source url ipv4",
                modelMetadata("sourceUrl", "https://192.168.1.10/product"), MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model source url credentials",
                modelMetadata("sourceUrl", "https://pilot:secret@example.com/product"),
                MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model source url relative",
                modelMetadata("sourceUrl", "/product/apprentice"), MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model source url too long",
                modelMetadata("sourceUrl", "https://example.com/" + "a".repeat(2030)), MODEL_METADATA_DIAGNOSTIC));
        cases.add(new InvalidCase("model notes too long",
                modelMetadata("notes", "n".repeat(2001)), MODEL_METADATA_DIAGNOSTIC));

        for (InvalidCase invalidCase : cases) {
            JsonNode value = base.deepCopy();
            invalidCase.change().accept(value);
            Path file = directory.resolve(invalidCase.name().replace(' ', '-') + ".json");
            Files.writeString(file, MAPPER.writeValueAsString(value));
            expectStartupFailure(file, invalidCase.expectedText());
        }
        String duplicateField = MAPPER.writeValueAsString(base)
                .replace("\"username\":\"fixture-admin\"",
                        "\"username\":\"fixture-admin\",\"username\":\"duplicate-user\"");
        expectInvalidJson(directory, duplicateField, "Dev dataset JSON is");
        expectInvalidJson(directory, MAPPER.writeValueAsString(base) + " {}", "Dev dataset JSON is");
    }

    @Test
    void testOwnedStrictFailureIsAtomicAcrossAllCollections() throws Exception {
        try (ConfigurableApplicationContext context = start("--spring.profiles.active=dev")) {
            DevSeedService service = context.getBean(DevSeedService.class);
            int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
            String adminToken = login(port, "fixture-admin", "FixtureAdmin2026!");
            Map<String, JsonNode> inventoryBefore = publicInventory(port, adminToken);
            long usersBefore = context.getBean(UserAccountRepository.class).count();
            long pilotsBefore = context.getBean(PilotRepository.class).count();
            long modelsBefore = context.getBean(AircraftModelRepository.class).count();
            long batteriesBefore = context.getBean(BatteryRepository.class).count();
            long airfieldsBefore = context.getBean(AirfieldRepository.class).count();
            long flightsBefore = context.getBean(FlightRepository.class).count();
            DevSeedData invalidLaterRecord = new DevSeedData(
                    List.of(new DevSeedData.User("new-user", "new-user", "AnotherDevPass123!", UserRole.ADMIN,
                            "new-user", null)),
                    List.of(new DevSeedData.Pilot("valid-first", "Valid First", null, null, List.of())),
                    List.of(), List.of(), List.of(),
                    List.of(new DevSeedData.Flight("invalid-later",
                            new DevSeedData.FlightReferences("missing-pilot", "missing-field", "missing-model",
                                    List.of()),
                            new DevSeedData.FlightDetails(java.time.Instant.parse("2025-01-01T00:00:00Z"), 60, null,
                                    null))));
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                    () -> service.importData(invalidLaterRecord));
            JsonNode conflictingSeed = readTestFixture().deepCopy();
            JsonNode duplicateFlight = conflictingSeed.path("flights").get(0).deepCopy();
            ((ObjectNode) duplicateFlight).put("key", "synthetic-atomic-overlap");
            ((ArrayNode) conflictingSeed.path("flights")).add(duplicateFlight);
            DevSeedData conflictingData = MAPPER.treeToValue(conflictingSeed, DevSeedData.class);
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                    () -> service.importData(conflictingData));
            for (Consumer<JsonNode> invalidMetadata : List.of(
                    modelMetadata("wingspanMm", 0),
                    modelMetadata("lengthMm", 2147483648L),
                    modelMetadata("weightGrams", -1),
                    modelMetadata("manufacturer", "m".repeat(121)),
                    modelMetadata("sourceUrl", "https://192.168.1.10/product"),
                    modelMetadata("notes", "n".repeat(2001)))) {
                JsonNode invalidSeed = readTestFixture().deepCopy();
                invalidMetadata.accept(invalidSeed);
                DevSeedData invalidMetadataData = MAPPER.treeToValue(invalidSeed, DevSeedData.class);
                org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                        () -> service.importData(invalidMetadataData));
            }
            assertEquals(usersBefore, context.getBean(UserAccountRepository.class).count());
            assertEquals(pilotsBefore, context.getBean(PilotRepository.class).count());
            assertEquals(modelsBefore, context.getBean(AircraftModelRepository.class).count());
            assertEquals(batteriesBefore, context.getBean(BatteryRepository.class).count());
            assertEquals(airfieldsBefore, context.getBean(AirfieldRepository.class).count());
            assertEquals(flightsBefore, context.getBean(FlightRepository.class).count());
            assertEquals(inventoryBefore, publicInventory(port, adminToken));
        }
    }

    private ConfigurableApplicationContext start(String... arguments) {
        SpringApplication application = newWebApplication();
        return application.run(arguments);
    }

    private SpringApplication newWebApplication() {
        SpringApplication application = new SpringApplication(FlightLogApplication.class);
        application.setWebApplicationType(WebApplicationType.SERVLET);
        application.setEnvironment(isolatedEnvironment());
        application.setDefaultProperties(Map.of("server.port", "0", "spring.main.banner-mode", "off",
                "logging.level.root", "WARN"));
        return application;
    }

    private StandardEnvironment isolatedEnvironment() {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        return environment;
    }

    private void assertTestFixtureResource(ClassLoader classLoader) throws Exception {
        assertTrue(Files.isRegularFile(TEST_DATA), "Tracked test fixture must exist");
        URL effectiveResource = new ClassPathResource("dev/seed.json", classLoader).getURL();
        Path effectivePath = Path.of(effectiveResource.toURI()).toRealPath();
        Path expectedPath = Path.of("build/resources/test/dev/seed.json").toRealPath();
        assertEquals(expectedPath, effectivePath, "test classpath must resolve the test-owned fixture first");
        assertEquals(Files.readString(TEST_DATA), Files.readString(effectivePath));
        JsonNode fixture = MAPPER.readTree(TEST_DATA.toFile());
        assertEquals(2, fixture.path("users").size());
        assertEquals(2, fixture.path("pilots").size());
        assertEquals(2, fixture.path("models").size());
        assertEquals(2, fixture.path("batteries").size());
        assertEquals(2, fixture.path("airfields").size());
        assertEquals(2, fixture.path("flights").size());
    }

    private JsonNode readTestFixture() throws IOException {
        return MAPPER.readTree(TEST_DATA.toFile());
    }

    private Map<String, String> expectedCollection(JsonNode records, String valueField) {
        Map<String, String> result = new HashMap<>();
        for (JsonNode record : records) {
            result.put(record.path("key").asText(), record.path(valueField).asText());
        }
        return result;
    }

    private <T extends BaseEntity> Map<String, String> transferKeyValues(Collection<T> records,
            Function<T, String> value) {
        return records.stream().collect(Collectors.toMap(BaseEntity::getTransferKey, value));
    }

    private Map<String, JsonNode> publicInventory(int port, String token) {
        return Map.of(
                "users", get(port, "/api/users?page=0&size=100", token),
                "pilots", get(port, "/api/pilots?page=0&size=100", token),
                "models", get(port, "/api/models?page=0&size=100", token),
                "batteries", get(port, "/api/batteries?page=0&size=100", token),
                "airfields", get(port, "/api/airfields?page=0&size=100", token),
                "flights", get(port, "/api/flights?page=0&size=100", token));
    }

    private String login(int port, String username, String password) {
        return post(port, "/api/auth/login", Map.of("username", username, "password", password), null)
                .path("token").asText();
    }

    private JsonNode get(int port, String path, String token) {
        return exchangeJson(port, path, HttpMethod.GET, null, token);
    }

    private JsonNode post(int port, String path, Object body, String token) {
        return exchangeJson(port, path, HttpMethod.POST, body, token);
    }

    private JsonNode exchangeJson(int port, String path, HttpMethod method, Object body, String token) {
        EntityExchangeResult<String> response = exchange(port, path, method, body, token);
        assertFalse(response.getStatus().isError(), "Public endpoint returned an HTTP error");
        try {
            return MAPPER.readTree(response.getResponseBody());
        } catch (IOException exception) {
            throw new IllegalStateException("Public endpoint returned invalid JSON", exception);
        }
    }

    private EntityExchangeResult<String> exchange(int port, String path, HttpMethod method, Object body, String token) {
        RestTestClient.RequestBodySpec request = RestTestClient.bindToServer().build()
                .method(method)
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> {
                    if (token != null) {
                        headers.setBearerAuth(token);
                    }
                });
        return (body == null ? request : request.body(body)).exchange().returnResult(String.class);
    }

    private Set<String> names(JsonNode page) {
        List<String> values = new ArrayList<>();
        publicRecords(page).forEach(item -> values.add(requiredText(item, "name")));
        return Set.copyOf(values);
    }

    private Map<String, Long> idsByName(JsonNode page) {
        Map<String, Long> values = new HashMap<>();
        publicRecords(page).forEach(item -> values.put(requiredText(item, "name"), requiredLong(item, "id")));
        return values;
    }

    private JsonNode findByName(JsonNode page, String name) {
        for (JsonNode item : publicRecords(page)) {
            if (requiredText(item, "name").equals(name)) {
                return item;
            }
        }
        throw new AssertionError("Missing API record " + name);
    }

    private JsonNode findByUsername(JsonNode page, String username) {
        for (JsonNode item : publicRecords(page)) {
            if (requiredText(item, "username").equals(username)) {
                return item;
            }
        }
        throw new AssertionError("Missing API account.");
    }

    private JsonNode findByEvent(JsonNode page, String event) {
        for (JsonNode item : publicRecords(page)) {
            if (requiredText(item, "event").equals(event)) {
                return item;
            }
        }
        throw new AssertionError("Missing API flight " + event);
    }

    private JsonNode findByKey(JsonNode records, String key) {
        for (JsonNode item : records) {
            if (item.path("key").asText().equals(key)) {
                return item;
            }
        }
        throw new AssertionError("Missing input record key " + key);
    }

    private List<JsonNode> publicRecords(JsonNode page) {
        assertTrue(page.isObject(), "Public collection response must be an object");
        JsonNode content = page.get("content");
        assertTrue(content != null && content.isArray(), "Public collection content must be an array");
        List<JsonNode> records = new ArrayList<>();
        content.forEach(record -> {
            assertTrue(record.isObject(), "Public collection members must be objects");
            records.add(record);
        });
        return records;
    }

    private Set<Long> modelPilotIds(JsonNode model) {
        assertTrue(model.isObject(), "Public model must be an object");
        JsonNode pilots = model.get("pilots");
        assertTrue(pilots != null && pilots.isArray(), "Model pilots must be an array");
        Set<Long> ids = new java.util.HashSet<>();
        pilots.forEach(pilot -> {
            assertTrue(pilot.isObject(), "Model pilot members must be objects");
            ids.add(requiredLong(pilot, "id"));
        });
        return ids;
    }

    private Set<String> usernames(JsonNode page) {
        return publicRecords(page).stream()
                .map(record -> requiredText(record, "username"))
                .collect(Collectors.toSet());
    }

    private Set<Long> requiredLongSet(JsonNode owner, String field) {
        return Set.copyOf(requiredLongList(owner, field));
    }

    private List<Long> requiredLongList(JsonNode owner, String field) {
        assertTrue(owner.isObject(), "Public relationship owner must be an object");
        JsonNode values = owner.get(field);
        assertTrue(values != null && values.isArray(), field + " must be an array");
        List<Long> result = new ArrayList<>();
        values.forEach(value -> {
            assertTrue(value.isIntegralNumber(), field + " members must be integral IDs");
            result.add(value.longValue());
        });
        return result;
    }

    private long requiredLong(JsonNode owner, String field) {
        assertTrue(owner.isObject(), "Public JSON record must be an object");
        JsonNode value = owner.get(field);
        assertTrue(value != null && value.isIntegralNumber(), field + " must be a present integral number");
        return value.longValue();
    }

    private double requiredNumber(JsonNode owner, String field) {
        assertTrue(owner.isObject(), "Public JSON record must be an object");
        JsonNode value = owner.get(field);
        assertTrue(value != null && value.isNumber(), field + " must be a present JSON number");
        return value.doubleValue();
    }

    private void assertBatteryPublicFields(JsonNode battery, long pilotId, long cellCount,
            double capacity, double cRating, String purchaseDate) {
        assertTrue(battery.has("id") && battery.get("id").isIntegralNumber(),
                "Battery id must be present and integral");
        assertEquals(Set.of(pilotId), batteryPilotIds(battery));
        assertFalse(battery.has("pilotId"), "BatteryResponse must not contain the singular pilotId property");
        assertEquals(cellCount, requiredLong(battery, "cellCount"));
        assertEquals(capacity, requiredNumber(battery, "capacity"));
        assertEquals(cRating, requiredNumber(battery, "cRating"));
        assertEquals(0L, requiredLong(battery, "cycles"));
        assertEquals(purchaseDate, requiredText(battery, "purchaseDate"));
        assertEquals("ACTIVE", requiredText(battery, "status"));
        assertTrue(battery.has("weightGrams") && battery.get("weightGrams").isNull(),
                "Seeded battery weightGrams must be present and null");
    }

    private Set<Long> batteryPilotIds(JsonNode battery) {
        JsonNode pilots = battery.get("pilots");
        assertTrue(pilots != null && pilots.isArray(), "Battery pilots must be an array");
        Set<Long> ids = new java.util.HashSet<>();
        for (JsonNode pilot : pilots) {
            assertTrue(pilot.has("id") && pilot.get("id").isIntegralNumber(),
                    "Nested battery pilot id must be present and integral");
            assertTrue(pilot.has("name") && pilot.get("name").isTextual(),
                    "Nested battery pilot name must be present and textual");
            assertTrue(ids.add(pilot.get("id").longValue()), "Nested battery pilot ids must be unique");
        }
        return ids;
    }

    private void assertModelPublicFields(JsonNode model, long modelId, String name,
            Map<Long, String> expectedPilots) {
        assertEquals(modelId, requiredLong(model, "id"));
        assertEquals(name, requiredText(model, "name"));
        assertEquals("/api/models/" + modelId + "/image", requiredText(model, "imageUrl"));
        assertTrue(model.has("batteryCompatibility") && model.get("batteryCompatibility").isNull(),
                "Seeded model batteryCompatibility must be null");
        JsonNode pilots = model.get("pilots");
        assertTrue(pilots != null && pilots.isArray(), "Model pilots must be an array");
        assertEquals(expectedPilots.size(), pilots.size());
        for (JsonNode pilot : pilots) {
            long pilotId = requiredLong(pilot, "id");
            assertTrue(pilot.get("name").isTextual(), "Nested model pilot name must be present and textual");
            assertEquals(expectedPilots.get(pilotId), pilot.get("name").textValue());
        }
    }

    private void assertPopulatedModelMetadata(JsonNode model) {
        assertEquals(1500L, requiredLong(model, "wingspanMm"));
        assertEquals(1080L, requiredLong(model, "lengthMm"));
        assertEquals(1330.5, requiredNumber(model, "weightGrams"), 0.00001);
        assertEquals("E-flite", requiredText(model, "manufacturer"));
        assertEquals("https://www.horizonhobby.com/product/apprentice-sts-15m",
                requiredText(model, "sourceUrl"));
        assertEquals("Trainer model with SAFE technology.", requiredText(model, "notes"));
    }

    private void assertNullModelMetadata(JsonNode model) {
        for (String field : MODEL_METADATA_FIELDS) {
            assertTrue(model.has(field), "Model response must include " + field);
            assertTrue(model.get(field).isNull(), "Seeded model " + field + " must be null");
        }
    }

    private static Consumer<JsonNode> modelMetadata(String field, Object value) {
        return node -> ((ObjectNode) node.path("models").get(0)).set(field, MAPPER.valueToTree(value));
    }

    private void assertFlightPublicFields(JsonNode flight, long modelId, long pilotId, long airfieldId,
            List<Long> batteryIds) {
        assertTrue(flight.has("id") && flight.get("id").isIntegralNumber(),
                "Flight id must be present and integral");
        assertEquals(pilotId, requiredLong(flight, "pilotId"));
        assertEquals(airfieldId, requiredLong(flight, "airfieldId"));
        assertEquals(modelId, requiredLong(flight, "modelId"));
        assertEquals("/api/models/" + modelId + "/image", requiredText(flight, "modelImageUrl"));
        assertEquals(batteryIds, requiredLongList(flight, "batteryIds"));
        assertTrue(flight.has("batteryConnectionMode")
                        && flight.get("batteryConnectionMode").isNull(),
                "Seeded flight batteryConnectionMode must be null");
    }

    private String requiredText(JsonNode owner, String field) {
        assertTrue(owner.isObject(), "Public JSON record must be an object");
        JsonNode value = owner.get(field);
        assertTrue(value != null && value.isTextual(), field + " must be a present text value");
        return value.textValue();
    }

    private void reverse(ObjectNode root, String field) {
        var records = root.withArray(field);
        List<JsonNode> reversed = new ArrayList<>();
        records.forEach(reversed::add);
        java.util.Collections.reverse(reversed);
        records.removeAll();
        reversed.forEach(records::add);
    }

    private void removeByKey(ObjectNode root, String field, String key) {
        var records = root.withArray(field);
        for (int index = records.size() - 1; index >= 0; index--) {
            if (records.get(index).path("key").asText().equals(key)) {
                records.remove(index);
            }
        }
    }

    private void expectInvalidJson(Path directory, String value, String expected) throws Exception {
        Path file = directory.resolve("malformed.json");
        Files.writeString(file, value);
        expectStartupFailure(file, expected);
    }

    private void expectStartupFailure(Path file, String expectedText) {
        SpringApplication application = newWebApplication();
        application.setDefaultProperties(Map.of("server.port", "0", "spring.main.banner-mode", "off",
                "logging.level.root", "OFF"));
        Throwable failure = org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () ->
                application.run("--spring.profiles.active=dev", "--flightlog.dev.data-file=" + file));
        String diagnostic = failure.toString() + "\n" + rootCause(failure);
        assertTrue(diagnostic.contains(expectedText),
                "Startup diagnostic for " + file.getFileName() + " should identify the rejected input");
        assertFalse(diagnostic.contains("Secret-that-must-not-be-logged"), "Startup diagnostic leaked test password");
        assertFalse(diagnostic.contains("FixtureAdmin2026!"), "Startup diagnostic leaked fixture password");
        assertFalse(diagnostic.contains("FixturePilot2026!"), "Startup diagnostic leaked fixture password");
        assertFalse(diagnostic.contains("do-not-log-this"), "Startup diagnostic leaked unknown-field value");
    }

    private String rootCause(Throwable failure) {
        Throwable cause = failure;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.toString();
    }

    private record InvalidCase(String name, Consumer<JsonNode> change, String expectedText) {
    }
}
