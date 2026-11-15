package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.dev.DevSeedData;
import com.flightlog.backend.dev.DevSeedService;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

class DevSeedProfileTest {
    private static final Path DEFAULT_DATA = Path.of("src/main/resources/dev/seed.json");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void fixtureRelationshipsAndManagerPermissionsAreVisibleThroughPublicApi() throws Exception {
        try (ConfigurableApplicationContext context = start("--spring.profiles.active=dev")) {
            int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
            JsonNode adminLogin = post(port, "/api/auth/login",
                    Map.of("username", "dev-admin", "password", "DevAdmin2026!"), null);
            JsonNode pilotLogin = post(port, "/api/auth/login",
                    Map.of("username", "dev-pilot", "password", "DevPilot2026!"), null);
            String adminToken = adminLogin.path("token").asText();
            String pilotToken = pilotLogin.path("token").asText();
            assertFalse(adminToken.isBlank());
            assertFalse(pilotToken.isBlank());
            assertEquals("ADMIN", adminLogin.path("role").asText());
            assertEquals("PILOT", pilotLogin.path("role").asText());

            JsonNode pilotPage = get(port, "/api/pilots?page=0&size=100", adminToken);
            JsonNode modelPage = get(port, "/api/models?page=0&size=100", adminToken);
            JsonNode batteryPage = get(port, "/api/batteries?page=0&size=100", adminToken);
            JsonNode airfieldPage = get(port, "/api/airfields?page=0&size=100", adminToken);
            JsonNode flightPage = get(port, "/api/flights?page=0&size=100", adminToken);

            assertEquals(Set.of("Avery Example", "Blake Example"), names(pilotPage));
            assertEquals(Set.of("Sparrow Demo", "Glider Demo"), names(modelPage));
            assertEquals(Set.of("Sparrow Pack", "Glider Pack"), names(batteryPage));
            assertEquals(Set.of("North Meadow Demo", "South Ridge Demo"), names(airfieldPage));
            assertEquals(2, flightPage.path("content").size());
            assertEquals(2, pilotPage.path("totalElements").asInt());
            assertEquals(2, modelPage.path("totalElements").asInt());
            assertEquals(2, batteryPage.path("totalElements").asInt());
            assertEquals(2, airfieldPage.path("totalElements").asInt());
            assertEquals(2, flightPage.path("totalElements").asInt());

            Map<String, Long> pilotIds = idsByName(pilotPage);
            Map<String, Long> modelIds = idsByName(modelPage);
            Map<String, Long> batteryIds = idsByName(batteryPage);
            Map<String, Long> airfieldIds = idsByName(airfieldPage);
            JsonNode managedPilot = findByName(pilotPage, "Avery Example");
            assertEquals(Set.of(pilotLogin.path("userId").asLong()), asLongSet(managedPilot.path("managerIds")));
            assertEquals(Set.of(), asLongSet(findByName(pilotPage, "Blake Example").path("managerIds")));

            JsonNode sparrow = findByName(modelPage, "Sparrow Demo");
            JsonNode glider = findByName(modelPage, "Glider Demo");
            assertEquals(1, sparrow.path("pilots").size());
            assertEquals(Set.of(pilotIds.get("Avery Example")), modelPilotIds(sparrow));
            assertEquals("PLANE", sparrow.path("type").asText());
            assertEquals("READY", sparrow.path("status").asText());
            assertEquals("2024-04-12", sparrow.path("buildDate").asText());
            assertEquals(Set.of(pilotIds.get("Blake Example")), modelPilotIds(glider));
            assertEquals("OTHER", glider.path("type").asText());
            assertEquals("BUILDING", glider.path("status").asText());
            assertEquals(Set.of("Sparrow Pack", "Glider Pack"), names(batteryPage));
            assertEquals("ACTIVE", findByName(batteryPage, "Sparrow Pack").path("status").asText());
            assertEquals(4, findByName(batteryPage, "Sparrow Pack").path("cycles").asInt());
            assertEquals(1, findByName(batteryPage, "Glider Pack").path("cycles").asInt());
            assertEquals(pilotIds.get("Avery Example"), findByName(batteryPage, "Sparrow Pack")
                    .path("pilotId").asLong());
            assertEquals(pilotIds.get("Blake Example"), findByName(batteryPage, "Glider Pack")
                    .path("pilotId").asLong());
            assertEquals("2025-03-16", findByName(batteryPage, "Sparrow Pack").path("purchaseDate").asText());
            assertEquals(41.25, findByName(airfieldPage, "North Meadow Demo").path("latitude").asDouble(), 0.00001);
            assertEquals(-72.5, findByName(airfieldPage, "North Meadow Demo").path("longitude").asDouble(), 0.00001);
            assertEquals(40.75, findByName(airfieldPage, "South Ridge Demo").path("latitude").asDouble(), 0.00001);
            assertEquals(-71.9, findByName(airfieldPage, "South Ridge Demo").path("longitude").asDouble(), 0.00001);

            JsonNode sparrowFlight = findByEvent(flightPage, "Synthetic first flight");
            assertEquals(pilotIds.get("Avery Example"), sparrowFlight.path("pilotId").asLong());
            assertEquals(airfieldIds.get("North Meadow Demo"), sparrowFlight.path("airfieldId").asLong());
            assertEquals(modelIds.get("Sparrow Demo"), sparrowFlight.path("modelId").asLong());
            assertEquals(List.of(batteryIds.get("Sparrow Pack")), readLongList(sparrowFlight.path("batteryIds")));
            assertEquals(720, sparrowFlight.path("durationSeconds").asInt());
            assertEquals("2025-06-01T14:30:00Z", sparrowFlight.path("takeoffAt").asText());
            JsonNode gliderFlight = findByEvent(flightPage, "Synthetic second flight");
            assertEquals(pilotIds.get("Blake Example"), gliderFlight.path("pilotId").asLong());
            assertEquals(airfieldIds.get("South Ridge Demo"), gliderFlight.path("airfieldId").asLong());
            assertEquals(modelIds.get("Glider Demo"), gliderFlight.path("modelId").asLong());
            assertEquals(List.of(batteryIds.get("Glider Pack")), readLongList(gliderFlight.path("batteryIds")));
            assertEquals(540, gliderFlight.path("durationSeconds").asInt());
            assertEquals("2025-06-02T15:15:00Z", gliderFlight.path("takeoffAt").asText());

            UserAccountRepository users = context.getBean(UserAccountRepository.class);
            PasswordEncoder encoder = context.getBean(PasswordEncoder.class);
            var storedAdmin = users.findByUsername("dev-admin").orElseThrow();
            assertNotEquals("DevAdmin2026!", storedAdmin.getPasswordHash());
            assertTrue(encoder.matches("DevAdmin2026!", storedAdmin.getPasswordHash()));

            ResponseEntity<String> update = exchange(port, "/api/pilots/" + pilotIds.get("Avery Example"),
                    HttpMethod.PUT, Map.of("name", "Avery Example", "description", "Synthetic development pilot",
                            "registration", "DEV-001"), pilotToken);
            assertEquals(200, update.getStatusCode().value());
        }
    }

    @Test
    void externalFileReplacesAndExtendsUsingLocalKeysRegardlessOfArrayOrder() throws Exception {
        Path directory = Files.createTempDirectory("flightlog dev t4 ");
        Path external = directory.resolve("replaceable seed.json");
        JsonNode original = MAPPER.readTree(DEFAULT_DATA.toFile());
        ObjectNode extended = (ObjectNode) original.deepCopy();
        ((ObjectNode) findByKey(extended.path("pilots"), "pilot-amber")).put("name", "External Avery");
        extended.withArray("pilots").add(MAPPER.readTree("""
                {"key":"pilot-extra","name":"Casey External","description":"Synthetic extension",
                 "registration":"DEV-003","managerKeys":["pilot-manager"]}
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
                 "takeoffAt":"2025-06-03T11:00:00Z","durationSeconds":360,"event":"External flight"}
                """));
        removeByKey(extended, "models", "model-sparrow");
        removeByKey(extended, "batteries", "battery-sparrow");
        removeByKey(extended, "airfields", "field-north");
        removeByKey(extended, "flights", "flight-sparrow");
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
            String token = login(port, "dev-admin", "DevAdmin2026!");
            JsonNode pilots = get(port, "/api/pilots?page=0&size=100", token);
            assertEquals(Set.of("External Avery", "Blake Example", "Casey External"), names(pilots));
            JsonNode models = get(port, "/api/models?page=0&size=100", token);
            assertEquals(Set.of("Glider Demo", "Extra Demo"), names(models));
            JsonNode batteries = get(port, "/api/batteries?page=0&size=100", token);
            assertEquals(Set.of("Glider Pack", "Extra Pack"), names(batteries));
            assertEquals(Set.of("South Ridge Demo", "Extra Field"),
                    names(get(port, "/api/airfields?page=0&size=100", token)));
            JsonNode flights = get(port, "/api/flights?page=0&size=100", token);
            assertEquals(2, flights.path("totalElements").asInt());
            assertEquals(Set.of("Synthetic second flight", "External flight"),
                    Set.copyOf(flights.path("content").findValuesAsText("event")));
            long pilotId = findByName(pilots, "Casey External").path("id").asLong();
            long modelId = findByName(models, "Extra Demo").path("id").asLong();
            long batteryId = findByName(batteries, "Extra Pack").path("id").asLong();
            JsonNode extraModel = findByName(models, "Extra Demo");
            assertEquals("DRONE", extraModel.path("type").asText());
            assertEquals("READY", extraModel.path("status").asText());
            assertEquals(Set.of(pilotId), modelPilotIds(extraModel));
            JsonNode extraBattery = findByName(batteries, "Extra Pack");
            assertEquals(pilotId, extraBattery.path("pilotId").asLong());
            assertEquals("ACTIVE", extraBattery.path("status").asText());
            assertEquals(0, extraBattery.path("cycles").asInt());
            JsonNode extraAirfield = findByName(
                    get(port, "/api/airfields?page=0&size=100", token), "Extra Field");
            assertEquals(0.5, extraAirfield.path("latitude").asDouble(), 0.00001);
            assertEquals(1.5, extraAirfield.path("longitude").asDouble(), 0.00001);
            JsonNode extraFlight = findByEvent(flights, "External flight");
            assertEquals(pilotId, extraFlight.path("pilotId").asLong());
            assertEquals(extraAirfield.path("id").asLong(), extraFlight.path("airfieldId").asLong());
            assertEquals(modelId, extraFlight.path("modelId").asLong());
            assertEquals(List.of(batteryId), readLongList(extraFlight.path("batteryIds")));
            assertEquals(360, extraFlight.path("durationSeconds").asInt());
            assertEquals("2025-06-03T11:00:00Z", extraFlight.path("takeoffAt").asText());
            assertFalse(names(models).contains("Sparrow Demo"));
        }

        ((ObjectNode) findByKey(extended.path("pilots"), "pilot-extra")).put("name", "Reloaded External Pilot");
        Files.writeString(external, MAPPER.writeValueAsString(extended));
        SpringApplication environmentApplication = newWebApplication();
        StandardEnvironment selectedFileEnvironment = new StandardEnvironment();
        selectedFileEnvironment.getPropertySources().addFirst(new SystemEnvironmentPropertySource(
                "synthetic-selected-file", Map.of("FLIGHTLOG_DEV_DATA_FILE", external.toString())));
        environmentApplication.setEnvironment(selectedFileEnvironment);
        try (ConfigurableApplicationContext context = environmentApplication.run("--spring.profiles.active=dev")) {
            assertEquals(external.toString(), context.getEnvironment().getProperty("flightlog.dev.data-file"));
            int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
            String token = login(port, "dev-admin", "DevAdmin2026!");
            assertTrue(names(get(port, "/api/pilots?page=0&size=100", token)).contains("Reloaded External Pilot"));
        }
    }

    @Test
    void restartingDevCreatesFreshDatabaseAndDiscardsApiMutation() throws Exception {
        try (ConfigurableApplicationContext first = start("--spring.profiles.active=dev")) {
            int port = first.getEnvironment().getProperty("local.server.port", Integer.class);
            String token = login(port, "dev-admin", "DevAdmin2026!");
            assertEquals(201, exchange(port, "/api/airfields", HttpMethod.POST,
                    Map.of("name", "Ephemeral Field", "latitude", 1.0, "longitude", 2.0), token)
                    .getStatusCode().value());
            assertEquals(3, get(port, "/api/airfields?page=0&size=100", token).path("totalElements").asInt());
        }
        try (ConfigurableApplicationContext second = start("--spring.profiles.active=dev")) {
            int port = second.getEnvironment().getProperty("local.server.port", Integer.class);
            String token = login(port, "dev-admin", "DevAdmin2026!");
            JsonNode fields = get(port, "/api/airfields?page=0&size=100", token);
            assertEquals(2, fields.path("totalElements").asInt());
            assertEquals(Set.of("North Meadow Demo", "South Ridge Demo"), names(fields));
        }
    }

    @Test
    void devDatasourceIgnoresEnvironmentAndCommandLinePersistentOverrides() throws Exception {
        Path directory = Files.createTempDirectory("flightlog unsafe datasource ");
        Path environmentDatabase = directory.resolve("environment-db");
        Path commandLineDatabase = directory.resolve("command-line-db");
        SpringApplication application = newWebApplication();
        StandardEnvironment environment = new StandardEnvironment();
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
    void inactiveProfileIgnoresMissingSelectedFileAndRetainsBootstrapAdmin() throws Exception {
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
        }
    }

    @Test
    void devProfileIgnoresSyntheticInheritedBootstrapAdminEnvironment() throws Exception {
        for (String inheritedUsername : List.of("synthetic-inherited-admin", "dev-admin")) {
            SpringApplication application = newWebApplication();
            StandardEnvironment environment = new StandardEnvironment();
            environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource(
                    "synthetic-bootstrap-admin", Map.of(
                            "FLIGHTLOG_BOOTSTRAP_ADMIN_USERNAME", inheritedUsername,
                            "FLIGHTLOG_BOOTSTRAP_ADMIN_PASSWORD", "SyntheticInheritedBootstrap2026!")));
            application.setEnvironment(environment);

            try (ConfigurableApplicationContext context = application.run("--spring.profiles.active=dev")) {
                int port = context.getEnvironment().getProperty("local.server.port", Integer.class);
                JsonNode adminLogin = post(port, "/api/auth/login",
                        Map.of("username", "dev-admin", "password", "DevAdmin2026!"), null);
                JsonNode pilotLogin = post(port, "/api/auth/login",
                        Map.of("username", "dev-pilot", "password", "DevPilot2026!"), null);
                assertEquals("ADMIN", adminLogin.path("role").asText());
                assertEquals("PILOT", pilotLogin.path("role").asText());
                assertFalse(adminLogin.path("token").asText().isBlank());
                assertFalse(pilotLogin.path("token").asText().isBlank());

                JsonNode users = get(port, "/api/users?page=0&size=100", adminLogin.path("token").asText());
                assertEquals(2, users.path("totalElements").asInt());
                assertEquals(Set.of("dev-admin", "dev-pilot"), usernames(users));
                assertThrows(HttpClientErrorException.class, () -> post(port, "/api/auth/login",
                        Map.of("username", inheritedUsername, "password", "SyntheticInheritedBootstrap2026!"),
                        null));
            }
        }
    }

    @Test
    void invalidDatasetsFailStartupWithSanitizedDiagnostics() throws Exception {
        Path directory = Files.createTempDirectory("flightlog invalid dataset ");
        expectStartupFailure(directory.resolve("missing seed.json"), "Selected dev dataset file");
        expectStartupFailure(directory, "Selected dev dataset file");
        expectInvalidJson(directory, "not json", "malformed");

        JsonNode base = MAPPER.readTree(DEFAULT_DATA.toFile());
        List<InvalidCase> cases = new ArrayList<>();
        cases.add(new InvalidCase("unknown field", node -> ((ObjectNode) node.path("pilots").get(0))
                .put("privateUnknown", "do-not-log-this"), "pilots"));
        cases.add(new InvalidCase("duplicate key", node -> ((ObjectNode) node.path("pilots").get(1))
                .put("key", "pilot-amber"), "duplicate key"));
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
                .put("modelKey", "model-glider"), "associated with modelKey"));
        cases.add(new InvalidCase("retired battery reference", node -> ((ObjectNode) node.path("batteries").get(0))
                .put("status", "RETIRED"), "active batteries"));
        cases.add(new InvalidCase("wrong-pilot battery reference", node -> ((ObjectNode) node.path("flights").get(0))
                .putArray("batteryKeys").add("battery-glider"), "belonging to pilotKey"));

        for (InvalidCase invalidCase : cases) {
            JsonNode value = base.deepCopy();
            invalidCase.change().accept(value);
            Path file = directory.resolve(invalidCase.name().replace(' ', '-') + ".json");
            Files.writeString(file, MAPPER.writeValueAsString(value));
            expectStartupFailure(file, invalidCase.expectedText());
        }
    }

    @Test
    void anInvalidLaterRecordDoesNotPartiallyImportEarlierRecords() throws Exception {
        try (ConfigurableApplicationContext context = start("--spring.profiles.active=dev")) {
            DevSeedService service = context.getBean(DevSeedService.class);
            long usersBefore = context.getBean(UserAccountRepository.class).count();
            long pilotsBefore = context.getBean(PilotRepository.class).count();
            long modelsBefore = context.getBean(AircraftModelRepository.class).count();
            long batteriesBefore = context.getBean(BatteryRepository.class).count();
            long airfieldsBefore = context.getBean(AirfieldRepository.class).count();
            long flightsBefore = context.getBean(FlightRepository.class).count();
            DevSeedData invalidLaterRecord = new DevSeedData(
                    List.of(new DevSeedData.User("new-user", "new-user", "AnotherDevPass123!", UserRole.ADMIN)),
                    List.of(new DevSeedData.Pilot("valid-first", "Valid First", null, null, List.of())),
                    List.of(), List.of(), List.of(),
                    List.of(new DevSeedData.Flight("invalid-later", "missing-pilot", "missing-field",
                            "missing-model", List.of(), java.time.Instant.parse("2025-01-01T00:00:00Z"), 60, null)));
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                    () -> service.importData(invalidLaterRecord));
            assertEquals(usersBefore, context.getBean(UserAccountRepository.class).count());
            assertEquals(pilotsBefore, context.getBean(PilotRepository.class).count());
            assertEquals(modelsBefore, context.getBean(AircraftModelRepository.class).count());
            assertEquals(batteriesBefore, context.getBean(BatteryRepository.class).count());
            assertEquals(airfieldsBefore, context.getBean(AirfieldRepository.class).count());
            assertEquals(flightsBefore, context.getBean(FlightRepository.class).count());
        }
    }

    private ConfigurableApplicationContext start(String... arguments) {
        SpringApplication application = newWebApplication();
        return application.run(arguments);
    }

    private SpringApplication newWebApplication() {
        SpringApplication application = new SpringApplication(FlightLogApplication.class);
        application.setWebApplicationType(WebApplicationType.SERVLET);
        application.setDefaultProperties(Map.of("server.port", "0", "spring.main.banner-mode", "off",
                "logging.level.root", "WARN"));
        return application;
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
        try {
            return MAPPER.readTree(exchange(port, path, method, body, token).getBody());
        } catch (IOException exception) {
            throw new IllegalStateException("Public endpoint returned invalid JSON", exception);
        }
    }

    private ResponseEntity<String> exchange(int port, String path, HttpMethod method, Object body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return new RestTemplate().exchange(URI.create("http://127.0.0.1:" + port + path), method,
                new HttpEntity<>(body, headers), String.class);
    }

    private Set<String> names(JsonNode page) {
        List<String> values = new ArrayList<>();
        page.path("content").forEach(item -> values.add(item.path("name").asText()));
        return Set.copyOf(values);
    }

    private Map<String, Long> idsByName(JsonNode page) {
        Map<String, Long> values = new HashMap<>();
        page.path("content").forEach(item -> values.put(item.path("name").asText(), item.path("id").asLong()));
        return values;
    }

    private JsonNode findByName(JsonNode page, String name) {
        for (JsonNode item : page.path("content")) {
            if (item.path("name").asText().equals(name)) {
                return item;
            }
        }
        throw new AssertionError("Missing API record " + name);
    }

    private JsonNode findByEvent(JsonNode page, String event) {
        for (JsonNode item : page.path("content")) {
            if (item.path("event").asText().equals(event)) {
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

    private Set<Long> asLongSet(JsonNode values) {
        return readLongList(values).stream().collect(Collectors.toSet());
    }

    private Set<Long> modelPilotIds(JsonNode model) {
        return model.path("pilots").findValuesAsText("id").stream()
                .map(Long::valueOf).collect(Collectors.toSet());
    }

    private Set<String> usernames(JsonNode page) {
        return page.path("content").findValuesAsText("username").stream().collect(Collectors.toSet());
    }

    private List<Long> readLongList(JsonNode values) {
        List<Long> result = new ArrayList<>();
        values.forEach(value -> result.add(value.asLong()));
        return result;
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
        SpringApplication application = new SpringApplication(FlightLogApplication.class);
        application.setWebApplicationType(WebApplicationType.SERVLET);
        application.setDefaultProperties(Map.of("server.port", "0", "spring.main.banner-mode", "off",
                "logging.level.root", "OFF"));
        Throwable failure = org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () ->
                application.run("--spring.profiles.active=dev", "--flightlog.dev.data-file=" + file));
        String diagnostic = failure.toString() + "\n" + rootCause(failure);
        assertTrue(diagnostic.contains(expectedText), diagnostic);
        if (diagnostic.contains("Secret-that-must-not-be-logged")) {
            throw new AssertionError("Startup diagnostics exposed a fixture password");
        }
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
