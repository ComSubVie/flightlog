package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.flightlog.backend.datatransfer.BackupDocument;
import com.flightlog.backend.flight.BatteryConnectionMode;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.maintenance.MaintenanceRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.model.BatteryCompatibilityRequest;
import com.flightlog.backend.model.ModelImage;
import com.flightlog.backend.model.ModelImageProcessor;
import com.flightlog.backend.model.ModelImageRepository;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotImage;
import com.flightlog.backend.pilot.PilotImageRepository;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "flightlog.bootstrap-admin.username=roundtrip-source-admin",
        "flightlog.bootstrap-admin.password=RoundtripSourceAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:backup-roundtrip-source;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
class BackupMergeProducerConsumerRoundtripTest {
    private static final ObjectMapper MAPPER = JsonMapper.builder().addModule(new JavaTimeModule()).build();
    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static final List<String> COLLECTIONS = List.of("users", "pilots", "models", "batteries", "airfields",
            "flights", "charges", "maintenanceEntries", "modelImages", "pilotImages", "comments", "auditEntries",
            "historicalTargets");
    private static final String DESTINATION_ADMIN_PASSWORD = "RoundtripDestinationAdmin2026!";

    @Value("${local.server.port}")
    private int sourcePort;

    @Autowired
    private UserAccountRepository users;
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
    private AuditEntryRepository audits;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private ModelImageProcessor imageProcessor;

    @Test
    void publicExportRoundTripsEveryCollectionIntoAnIsolatedDestinationAndIsIdempotent() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String restoredPassword = "RestoredRoundtrip2026!";
        SourceKeys keys = seedSource(suffix, restoredPassword);
        String sourceBase = "http://127.0.0.1:" + sourcePort;
        String sourceAdminToken = login(sourceBase, "roundtrip-source-admin", "RoundtripSourceAdmin2026!");
        String sourceSnapshot = export(sourceBase, sourceAdminToken);
        JsonNode source = MAPPER.readTree(sourceSnapshot);
        assertEquals(1, source.path("formatVersion").intValue());
        assertEquals(Set.copyOf(COLLECTIONS), namesOfCollections(source));
        assertEquals("海岸飛行場 🛩️", findByKey(source.path("airfields"), keys.airfield()).path("name").asText());
        assertEquals("飛行士 T13 雪", findByKey(source.path("pilots"), keys.pilot()).path("name").asText());
        assertTrue(findByKey(source.path("pilots"), keys.pilot()).path("description").isNull());
        assertTrue(findByKey(source.path("batteries"), keys.battery()).path("weightGrams").isNull());
        assertEquals(Set.of(keys.pilot()),
                pilotKeyValues(findByKey(source.path("batteries"), keys.battery()).path("pilotKeys")));
        assertTrue(findByKey(source.path("batteries"), keys.battery()).path("pilotKey").isMissingNode());
        assertTrue(findByKey(source.path("flights"), keys.flight()).path("event").isNull());
        assertEquals(3, findByKey(source.path("charges"), keys.charge()).path("cellVoltages").size());
        assertEquals(3, findByKey(source.path("charges"), keys.charge()).path("cellResistances").size());
        assertEquals("removed-model-" + suffix,
                findByKey(source.path("comments"), keys.comment()).path("targetKey").asText());
        assertEquals("removed-model-" + suffix,
                findByKey(source.path("auditEntries"), keys.audit()).path("targetKey").asText());
        assertEquals("source-actor-🧑‍✈️",
                findByKey(source.path("auditEntries"), keys.audit()).path("actorUsername").asText());
        byte[] sourceImage = Base64.getDecoder()
                .decode(findByKey(source.path("modelImages"), keys.image()).path("imageBase64").asText());
        byte[] sourcePilotImage = Base64.getDecoder()
                .decode(findByKey(source.path("pilotImages"), keys.pilotImage()).path("imageBase64").asText());

        String database = "jdbc:h2:mem:backup-roundtrip-destination-" + suffix
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        try (ConfigurableApplicationContext destination = new SpringApplicationBuilder(FlightLogApplication.class)
                .web(WebApplicationType.SERVLET)
                .run("--server.port=0", "--spring.datasource.url=" + database, "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--flightlog.bootstrap-admin.username=roundtrip-destination-admin",
                        "--flightlog.bootstrap-admin.password=" + DESTINATION_ADMIN_PASSWORD,
                        "--spring.main.banner-mode=off")) {
            long[] matchedIds = seedDestinationMatches(destination, keys);
            seedDestinationOnlyAirfield(destination, "destination-only-" + suffix);
            seedDestinationOnlyPilotImage(destination, suffix);
            String destinationBase = baseUrl(destination);
            String destinationToken = login(destinationBase, "roundtrip-destination-admin",
                    DESTINATION_ADMIN_PASSWORD);
            JsonNode destinationBefore = MAPPER.readTree(export(destinationBase, destinationToken));
            long auditsBefore = destination.getBean(AuditEntryRepository.class).count();

            String previewToken = preview(destinationBase, destinationToken, sourceSnapshot);
            HttpResponse<String> importResponse = importSnapshot(destinationBase, destinationToken, sourceSnapshot,
                    previewToken);
            assertEquals(200, importResponse.statusCode(), importResponse.body());
            JsonNode afterFirstImport = MAPPER.readTree(export(destinationBase, destinationToken));
            BackupDocument sourceDocument = MAPPER.treeToValue(source, BackupDocument.class);
            BackupDocument destinationDocument = MAPPER.treeToValue(afterFirstImport, BackupDocument.class);
            BackupDocument.BatteryRecord sourceBattery = sourceDocument.batteries().stream()
                    .filter(record -> record.key().equals(keys.battery())).findFirst().orElseThrow();
            BackupDocument.BatteryRecord destinationBattery = destinationDocument.batteries().stream()
                    .filter(record -> record.key().equals(keys.battery())).findFirst().orElseThrow();
            assertEquals(sourceBattery, destinationBattery, "typed battery document fields match");
            assertEquals(Set.of(keys.pilot()), pilotKeyValues(
                    findByKey(afterFirstImport.path("batteries"), keys.battery()).path("pilotKeys")));
            Set<String> storedBatteryPilots = destination.getBean(TransactionTemplate.class).execute(status -> {
                Battery stored = destination.getBean(BatteryRepository.class).findAll().stream()
                        .filter(row -> row.getTransferKey().equals(keys.battery())).findFirst().orElseThrow();
                return stored.getPilots().stream().map(Pilot::getTransferKey)
                        .collect(java.util.stream.Collectors.toSet());
            });
            assertEquals(Set.of(keys.pilot()), storedBatteryPilots);

            for (String collection : COLLECTIONS) {
                boolean historical = collection.equals("historicalTargets");
                Set<String> expected = typedKeys(destinationBefore.path(collection), historical);
                expected.addAll(typedKeys(source.path(collection), historical));
                Set<String> actual = typedKeys(afterFirstImport.path(collection), historical);
                if (collection.equals("auditEntries")) {
                    Set<String> generatedAuditKeys = new HashSet<>();
                    afterFirstImport.path(collection).forEach(record -> {
                        if ("BACKUP_MERGE_APPLIED".equals(record.path("action").asText())
                                && !typedKeys(source.path(collection), false)
                                        .contains(record.path("key").asText())) {
                            generatedAuditKeys.add(record.path("key").asText());
                        }
                    });
                    assertEquals(1, generatedAuditKeys.size(), "one separate local merge audit is retained");
                    expected.addAll(generatedAuditKeys);
                }
                assertEquals(expected, actual, "complete typed-key inventory for " + collection);
            }
            for (String collection : COLLECTIONS) {
                boolean historical = collection.equals("historicalTargets");
                source.path(collection).forEach(record -> {
                    String recordKey = historical ? record.path("type").asText() + ":" + record.path("key").asText()
                            : record.path("key").asText();
                    JsonNode restored = findTypedKey(afterFirstImport.path(collection), recordKey, historical);
                    assertEquals(record, restored, "source fields and relationships survive in " + collection);
                });
            }
            for (String collection : COLLECTIONS) {
                boolean historical = collection.equals("historicalTargets");
                Set<String> sourceKeys = typedKeys(source.path(collection), historical);
                destinationBefore.path(collection).forEach(record -> {
                    String recordKey = historical ? record.path("type").asText() + ":" + record.path("key").asText()
                            : record.path("key").asText();
                    if (!sourceKeys.contains(recordKey)) {
                        JsonNode preserved = findTypedKey(afterFirstImport.path(collection), recordKey, historical);
                        assertEquals(record, preserved,
                                "destination-only fields and relationships survive in " + collection);
                    }
                });
            }
            assertEquals(matchedIds[0], entityId(destination.getBean(PilotRepository.class).findAll(),
                    keys.pilot()));
            assertEquals(matchedIds[1], entityId(destination.getBean(AircraftModelRepository.class).findAll(),
                    keys.model()));
            assertEquals(matchedIds[2], entityId(destination.getBean(BatteryRepository.class).findAll(),
                    keys.battery()));
            assertEquals(matchedIds[3], entityId(destination.getBean(AirfieldRepository.class).findAll(),
                    keys.airfield()));
            assertTrue(destination.getBean(AirfieldRepository.class).findAll().stream()
                    .anyMatch(field -> field.getTransferKey().equals("destination-only-" + suffix)
                            && field.getName().equals("Destination-only")));
            assertArrayEquals(sourceImage, Base64.getDecoder().decode(
                    findByKey(afterFirstImport.path("modelImages"), keys.image()).path("imageBase64").asText()));
            assertArrayEquals(sourcePilotImage, Base64.getDecoder().decode(
                    findByKey(afterFirstImport.path("pilotImages"), keys.pilotImage())
                            .path("imageBase64").asText()));
            assertTrue(destination.getBean(PilotImageRepository.class).findAll().stream()
                    .anyMatch(row -> row.getTransferKey().equals("destination-only-pilot-image-" + suffix)),
                    "destination-only pilot image survives the first merge");
            assertEquals(17, destination.getBean(BatteryRepository.class).findAll().stream()
                    .filter(row -> row.getTransferKey().equals(keys.battery())).findFirst().orElseThrow().getCycles());
            String importedHash = findByKey(afterFirstImport.path("users"), keys.user())
                    .path("passwordHash").asText();
            assertEquals(findByKey(source.path("users"), keys.user()).path("passwordHash").asText(), importedHash);
            assertFalse(login(destinationBase, "restored-" + suffix, restoredPassword).isBlank());
            assertEquals(auditsBefore + source.path("auditEntries").size() + 1,
                    destination.getBean(AuditEntryRepository.class).count());

            HttpResponse<String> repeatPreviewResponse = multipart(destinationBase, destinationToken, "/preview",
                    sourceSnapshot, null);
            assertEquals(200, repeatPreviewResponse.statusCode(), repeatPreviewResponse.body());
            JsonNode repeatPreviewJson = MAPPER.readTree(repeatPreviewResponse.body());
            for (String collection : COLLECTIONS) {
                JsonNode counts = repeatPreviewJson.path("collections").path(collection);
                assertEquals(0, counts.path("create").intValue() + counts.path("update").intValue(),
                        "repeat preview is a no-op in " + collection + ": " + counts);
            }
            String repeatPreview = repeatPreviewJson.path("previewToken").asText();
            HttpResponse<String> repeatImport = importSnapshot(destinationBase, destinationToken, sourceSnapshot,
                    repeatPreview);
            assertEquals(200, repeatImport.statusCode(), repeatImport.body());
            assertEquals(afterFirstImport, MAPPER.readTree(export(destinationBase, destinationToken)),
                    "reimport is a complete exported-state no-op");
            assertEquals(auditsBefore + source.path("auditEntries").size() + 1,
                    destination.getBean(AuditEntryRepository.class).count());
            assertEquals(matchedIds[0], entityId(destination.getBean(PilotRepository.class).findAll(), keys.pilot()));
            assertEquals(matchedIds[1], entityId(destination.getBean(AircraftModelRepository.class).findAll(),
                    keys.model()));
            assertEquals(matchedIds[2], entityId(destination.getBean(BatteryRepository.class).findAll(),
                    keys.battery()));
            assertEquals(matchedIds[3], entityId(destination.getBean(AirfieldRepository.class).findAll(),
                    keys.airfield()));
        }
    }

    @Test
    void publicExportRestoresEveryCollectionThroughReplaceIntoAnIsolatedDestination() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String restoredPassword = "RestoredReplace2026!";
        SourceKeys keys = seedSource(suffix, restoredPassword);
        String sourceBase = "http://127.0.0.1:" + sourcePort;
        String sourceAdminToken = login(sourceBase, "roundtrip-source-admin", "RoundtripSourceAdmin2026!");
        String sourceSnapshot = export(sourceBase, sourceAdminToken);
        JsonNode source = MAPPER.readTree(sourceSnapshot);
        assertEquals(1, source.path("formatVersion").intValue());
        assertEquals(Set.copyOf(COLLECTIONS), namesOfCollections(source));
        for (String collection : COLLECTIONS) {
            assertTrue(source.path(collection).size() > 0, "source fixture populates " + collection);
        }
        assertTrue(source.path("historicalTargets").size() > 0,
                "producer fixture includes typed retained historical targets");
        assertTrue(source.path("charges").size() > 0);
        assertTrue(source.path("comments").size() > 0);
        assertTrue(source.path("auditEntries").size() > 0);
        assertTrue(source.path("modelImages").size() > 0);
        assertTrue(source.path("pilotImages").size() > 0);

        String database = "jdbc:h2:mem:backup-replace-destination-" + suffix
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        try (ConfigurableApplicationContext destination = new SpringApplicationBuilder(FlightLogApplication.class)
                .web(WebApplicationType.SERVLET)
                .run("--server.port=0", "--spring.datasource.url=" + database, "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--flightlog.bootstrap-admin.username=replace-destination-admin",
                        "--flightlog.bootstrap-admin.password=" + DESTINATION_ADMIN_PASSWORD,
                        "--spring.main.banner-mode=off")) {
            seedDestinationOnlyAirfield(destination, "replace-destination-only-" + suffix);
            seedDestinationOnlyPilotImage(destination, "replace-" + suffix);
            String destinationBase = baseUrl(destination);
            String destinationToken = login(destinationBase, "replace-destination-admin",
                    DESTINATION_ADMIN_PASSWORD);
            JsonNode destinationBefore = MAPPER.readTree(export(destinationBase, destinationToken));

            HttpResponse<String> previewResponse = multipart(destinationBase, destinationToken, "/preview",
                    sourceSnapshot, "replace", null, null);
            assertEquals(200, previewResponse.statusCode(), previewResponse.body());
            JsonNode preview = MAPPER.readTree(previewResponse.body());
            assertEquals(Set.copyOf(COLLECTIONS), replacementCountCollections(preview.path("replacement")));
            assertTrue(preview.path("collections").isObject());
            assertTrue(preview.path("collections").isEmpty());
            assertReplacementCountsMatchInventories(preview.path("replacement"), destinationBefore, source);

            HttpResponse<String> importResponse = multipart(destinationBase, destinationToken, "/import",
                    sourceSnapshot, "replace", preview.path("previewToken").asText(), true);
            assertEquals(200, importResponse.statusCode(), importResponse.body());
            HttpResponse<String> oldSession = CLIENT.send(HttpRequest.newBuilder(
                            URI.create(destinationBase + "/api/data-transfers/backup"))
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + destinationToken).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(401, oldSession.statusCode(), oldSession.body());

            String restoredAdminToken = login(destinationBase, "roundtrip-source-admin",
                    "RoundtripSourceAdmin2026!");
            JsonNode restored = MAPPER.readTree(export(destinationBase, restoredAdminToken));
            assertEquals(source, restored,
                    "complete destination export after restored ADMIN login equals the exact source payload");
            assertFalse(destination.getBean(AirfieldRepository.class).findAll().stream()
                    .anyMatch(field -> field.getTransferKey().equals("replace-destination-only-" + suffix)),
                    "distinguishing destination-only record was removed");
            assertFalse(destination.getBean(PilotImageRepository.class).findAll().stream()
                    .anyMatch(row -> row.getTransferKey().equals("destination-only-pilot-image-replace-" + suffix)),
                    "destination-only pilot image was removed by Replace");
            assertEquals(17, destination.getBean(BatteryRepository.class).findAll().stream()
                    .filter(row -> row.getTransferKey().equals(keys.battery())).findFirst().orElseThrow().getCycles());
            assertFalse(login(destinationBase, "restored-" + suffix, restoredPassword).isBlank());
        }
    }

    private SourceKeys seedSource(String suffix, String restoredPassword) throws Exception {
        String userKey = "roundtrip-user-" + suffix;
        String pilotKey = "roundtrip-pilot-" + suffix;
        String modelKey = "roundtrip-model-" + suffix;
        String batteryKey = "roundtrip-battery-" + suffix;
        String airfieldKey = "roundtrip-airfield-" + suffix;
        String flightKey = "roundtrip-flight-" + suffix;
        String chargeKey = "roundtrip-charge-" + suffix;
        String maintenanceKey = "roundtrip-maintenance-" + suffix;
        String imageKey = "roundtrip-image-" + suffix;
        String pilotImageKey = "roundtrip-pilot-image-" + suffix;
        String commentKey = "roundtrip-comment-" + suffix;
        String auditKey = "roundtrip-audit-" + suffix;
        String removedKey = "removed-model-" + suffix;

        UserAccount restored = new UserAccount("restored-" + suffix, passwordEncoder.encode(restoredPassword),
                UserRole.PILOT);
        restored.setTransferKey(userKey);
        users.saveAndFlush(restored);
        Pilot pilot = new Pilot("飛行士 T13 雪", null, null);
        pilot.setTransferKey(pilotKey);
        pilot.getManagers().add(restored);
        pilots.saveAndFlush(pilot);

        AircraftModel model = new AircraftModel(pilot, "Roundtrip model 🛩️", null,
                ModelStatus.READY, ModelType.PLANE);
        model.setTransferKey(modelKey);
        model.setBatteryCompatibility(new BatteryCompatibilityRequest(
                new java.math.BigDecimal("2"), new java.math.BigDecimal("6"),
                new java.math.BigDecimal("1000"), new java.math.BigDecimal("5000"),
                null, new java.math.BigDecimal("250")));
        models.saveAndFlush(model);

        Battery battery = new Battery(pilot, "Retired voyage battery", 3, new java.math.BigDecimal("3200"),
                new java.math.BigDecimal("45"));
        battery.setTransferKey(batteryKey);
        battery.initializeDevelopmentState(17, BatteryStatus.RETIRED);
        battery.setPurchaseDate(LocalDate.of(2020, 3, 4));
        battery.setWeightGrams(null);
        batteries.saveAndFlush(battery);

        Airfield field = new Airfield("海岸飛行場 🛩️", 42.25, -73.5);
        field.setTransferKey(airfieldKey);
        airfields.saveAndFlush(field);
        Flight flight = new Flight(pilot, field, model, Set.of(battery));
        flight.setTransferKey(flightKey);
        flight.setFlightDetails(Instant.parse("2024-06-07T08:09:10Z"), 240, null,
                BatteryConnectionMode.SERIES);
        flights.saveAndFlush(flight);
        Charge charge = new Charge(battery.getId(), Instant.parse("2024-06-07T08:10:00Z"),
                new java.math.BigDecimal("750"),
                List.of(new java.math.BigDecimal("3.710"), new java.math.BigDecimal("3.720"),
                        new java.math.BigDecimal("3.730")),
                List.of(new java.math.BigDecimal("0.001000001"), new java.math.BigDecimal("0.002000002"),
                        new java.math.BigDecimal("0.003000003")));
        charge.setTransferKey(chargeKey);
        charges.saveAndFlush(charge);
        MaintenanceEntry entry = new MaintenanceEntry(model, LocalDate.of(2024, 5, 6), true);
        entry.setTransferKey(maintenanceKey);
        maintenance.saveAndFlush(entry);

        BufferedImage marker = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        marker.setRGB(0, 0, 0xff336699);
        marker.setRGB(1, 0, 0xff993366);
        marker.setRGB(0, 1, 0xff669933);
        marker.setRGB(1, 1, 0xff336699);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(marker, "png", output));
        ModelImage image = new ModelImage(model, imageProcessor.normalize(output.toByteArray()));
        image.setTransferKey(imageKey);
        images.saveAndFlush(image);
        BufferedImage pilotMarker = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        pilotMarker.setRGB(0, 0, 0x114477);
        pilotMarker.setRGB(1, 0, 0x225588);
        pilotMarker.setRGB(0, 1, 0x336699);
        pilotMarker.setRGB(1, 1, 0x4477aa);
        ByteArrayOutputStream pilotOutput = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(pilotMarker, "png", pilotOutput));
        PilotImage pilotImage = new PilotImage(pilot, imageProcessor.normalize(pilotOutput.toByteArray()));
        pilotImage.setTransferKey(pilotImageKey);
        this.pilotImages.saveAndFlush(pilotImage);

        Comment comment = new Comment(EntityType.MODEL, model.getId(), "source-author", "T13 history 海",
                Instant.parse("2024-06-08T09:10:11Z"));
        comment.setTransferKey(commentKey);
        comment.restoreBackupFields(new Comment.BackupValues(EntityType.MODEL, model.getId(), removedKey,
                "source-author", "T13 history 海", Instant.parse("2024-06-08T09:10:11Z")));
        comments.saveAndFlush(comment);
        AuditEntry audit = new AuditEntry(EntityType.MODEL, model.getId(), "source-actor-🧑‍✈️",
                "SOURCE_ACTION", "source summary 雪");
        audit.setTransferKey(auditKey);
        audit.restoreBackupFields(new AuditEntry.BackupValues(EntityType.MODEL, model.getId(), removedKey,
                "source-actor-🧑‍✈️", "SOURCE_ACTION", "source summary 雪",
                Instant.parse("2024-06-08T09:11:12Z")));
        audits.saveAndFlush(audit);
        return new SourceKeys(userKey, pilotKey, modelKey, batteryKey, airfieldKey, flightKey, chargeKey,
                maintenanceKey, imageKey, pilotImageKey, commentKey, auditKey);
    }

    private long[] seedDestinationMatches(ConfigurableApplicationContext context, SourceKeys keys) {
        PilotRepository destinationPilots = context.getBean(PilotRepository.class);
        AircraftModelRepository destinationModels = context.getBean(AircraftModelRepository.class);
        BatteryRepository destinationBatteries = context.getBean(BatteryRepository.class);
        AirfieldRepository destinationAirfields = context.getBean(AirfieldRepository.class);

        Pilot pilot = new Pilot("Destination pilot before merge", "old description", "DEST-" + keys.pilot().substring(0, 8));
        pilot.setTransferKey(keys.pilot());
        destinationPilots.saveAndFlush(pilot);
        AircraftModel model = new AircraftModel(pilot, "Destination model before merge", LocalDate.of(2010, 1, 1),
                ModelStatus.BUILDING, ModelType.OTHER);
        model.setTransferKey(keys.model());
        destinationModels.saveAndFlush(model);
        Battery battery = new Battery(pilot, "Destination battery before merge", 2,
                new java.math.BigDecimal("1000"), new java.math.BigDecimal("20"));
        battery.setTransferKey(keys.battery());
        battery.setPurchaseDate(LocalDate.of(2011, 1, 1));
        destinationBatteries.saveAndFlush(battery);
        Airfield field = new Airfield("Destination field before merge", 0.0, 0.0);
        field.setTransferKey(keys.airfield());
        destinationAirfields.saveAndFlush(field);
        return new long[] {pilot.getId(), model.getId(), battery.getId(), field.getId()};
    }

    private void seedDestinationOnlyAirfield(ConfigurableApplicationContext context, String key) {
        Airfield field = new Airfield("Destination-only", 3.0, 4.0);
        field.setTransferKey(key);
        context.getBean(AirfieldRepository.class).saveAndFlush(field);
    }

    private void seedDestinationOnlyPilotImage(ConfigurableApplicationContext context, String suffix) {
        Pilot pilot = new Pilot("Destination-only image pilot " + suffix, null, null);
        pilot.setTransferKey("destination-only-pilot-" + suffix);
        Pilot saved = context.getBean(PilotRepository.class).saveAndFlush(pilot);
        PilotImage image = new PilotImage(saved, new byte[] {7, 8, 9});
        image.setTransferKey("destination-only-pilot-image-" + suffix);
        context.getBean(PilotImageRepository.class).saveAndFlush(image);
    }

    private String login(String base, String username, String password) throws Exception {
        byte[] body = MAPPER.writeValueAsBytes(Map.of("username", username, "password", password));
        HttpResponse<String> response = CLIENT.send(HttpRequest.newBuilder(URI.create(base + "/api/auth/login"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(body)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(200, response.statusCode(), response.body());
        return MAPPER.readTree(response.body()).path("token").asText();
    }

    private String export(String base, String token) throws Exception {
        HttpResponse<String> response = CLIENT.send(HttpRequest.newBuilder(URI.create(base + "/api/data-transfers/backup"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(200, response.statusCode(), response.body());
        return response.body();
    }

    private String preview(String base, String token, String snapshot) throws Exception {
        HttpResponse<String> response = multipart(base, token, "/preview", snapshot, null);
        assertEquals(200, response.statusCode(), response.body());
        return MAPPER.readTree(response.body()).path("previewToken").asText();
    }

    private HttpResponse<String> importSnapshot(String base, String token, String snapshot, String previewToken)
            throws Exception {
        return multipart(base, token, "/import", snapshot, previewToken);
    }

    private HttpResponse<String> multipart(String base, String token, String route, String snapshot,
            String previewToken) throws Exception {
        return multipart(base, token, route, snapshot, "merge", previewToken, null);
    }

    private HttpResponse<String> multipart(String base, String token, String route, String snapshot, String mode,
            String previewToken, Boolean confirmation) throws Exception {
        String boundary = "FeatureT13" + UUID.randomUUID().toString().replace("-", "");
        List<byte[]> parts = new ArrayList<>();
        parts.add(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"snapshot.json\"\r\n"
                + "Content-Type: application/json\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        parts.add(snapshot.getBytes(StandardCharsets.UTF_8));
        parts.add(("\r\n--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"mode\"\r\n\r\n" + mode)
                .getBytes(StandardCharsets.UTF_8));
        if (previewToken != null) {
            parts.add(("\r\n--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"previewToken\"\r\n\r\n" + previewToken)
                    .getBytes(StandardCharsets.UTF_8));
        }
        if (confirmation != null) {
            parts.add(("\r\n--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"confirmReplace\"\r\n\r\n" + confirmation)
                    .getBytes(StandardCharsets.UTF_8));
        }
        parts.add(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest.BodyPublisher body = HttpRequest.BodyPublishers.ofByteArray(join(parts));
        return CLIENT.send(HttpRequest.newBuilder(URI.create(base + "/api/data-transfers/backup" + route))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .POST(body).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private Set<String> replacementCountCollections(JsonNode counts) {
        Set<String> actual = new HashSet<>();
        assertTrue(counts.isObject());
        counts.fieldNames().forEachRemaining(actual::add);
        return actual;
    }

    private void assertReplacementCountsMatchInventories(JsonNode replacement, JsonNode destinationBefore,
            JsonNode source) {
        for (String collection : COLLECTIONS) {
            JsonNode existingRecords = destinationBefore.path(collection);
            JsonNode incomingRecords = source.path(collection);
            assertTrue(existingRecords.isArray(), "pre-replacement inventory is an array: " + collection);
            assertTrue(incomingRecords.isArray(), "source inventory is an array: " + collection);
            JsonNode counts = replacement.path(collection);
            assertTrue(counts.isObject(), "replacement counts are an object: " + collection);
            JsonNode existing = counts.path("existing");
            JsonNode incoming = counts.path("incoming");
            assertTrue(existing.isIntegralNumber() && existing.canConvertToInt(),
                    "existing count is a representable integer: " + collection);
            assertTrue(incoming.isIntegralNumber() && incoming.canConvertToInt(),
                    "incoming count is a representable integer: " + collection);
            assertEquals(existingRecords.size(), existing.intValue(), "existing inventory count: " + collection);
            assertEquals(incomingRecords.size(), incoming.intValue(), "source inventory count: " + collection);
        }
    }

    private byte[] join(List<byte[]> parts) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            output.write(part);
        }
        return output.toByteArray();
    }

    private String baseUrl(ConfigurableApplicationContext application) {
        int port = ((ServletWebServerApplicationContext) application).getWebServer().getPort();
        return "http://127.0.0.1:" + port;
    }

    private Set<String> pilotKeyValues(JsonNode array) {
        Set<String> values = new HashSet<>();
        array.forEach(value -> values.add(value.asText()));
        return values;
    }

    private Set<String> namesOfCollections(JsonNode document) {
        Set<String> names = new HashSet<>();
        COLLECTIONS.forEach(collection -> {
            assertTrue(document.path(collection).isArray(), collection + " collection exists");
            names.add(collection);
        });
        return names;
    }

    private Set<String> typedKeys(JsonNode records, boolean historical) {
        Set<String> keys = new HashSet<>();
        records.forEach(record -> keys.add(historical
                ? record.path("type").asText() + ":" + record.path("key").asText()
                : record.path("key").asText()));
        return keys;
    }

    private JsonNode findByKey(JsonNode records, String key) {
        return java.util.stream.StreamSupport.stream(records.spliterator(), false)
                .filter(row -> row.path("key").asText().equals(key)).findFirst().orElseThrow();
    }

    private JsonNode findTypedKey(JsonNode records, String key, boolean historical) {
        return java.util.stream.StreamSupport.stream(records.spliterator(), false)
                .filter(row -> (historical
                        ? row.path("type").asText() + ":" + row.path("key").asText()
                        : row.path("key").asText()).equals(key)).findFirst().orElseThrow();
    }

    private long entityId(List<? extends com.flightlog.backend.common.persistence.BaseEntity> rows, String key) {
        return rows.stream().filter(row -> row.getTransferKey().equals(key)).findFirst().orElseThrow().getId();
    }

    private record SourceKeys(String user, String pilot, String model, String battery, String airfield, String flight,
            String charge, String maintenance, String image, String pilotImage, String comment, String audit) {
    }
}
