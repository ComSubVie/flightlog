package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jayway.jsonpath.JsonPath;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;

class ModelPilotAssociationMigrationApiTest {
    private static final String ADMIN_USERNAME = "migration-admin";
    private static final String ADMIN_PASSWORD = "StrongTestPassword123!";
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/fXcAAAAASUVORK5CYII=");
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Test
    void oldBatterySchemaRetainsKnownValuesAndAllowsUnknownAfterUpgrade() throws Exception {
        String database = "jdbc:h2:mem:battery-upgrade-" + UUID.randomUUID().toString().replace("-", "")
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        long pilotId;
        long zeroId;
        long positiveId;
        long flightId;
        List<?> originalCharges;
        try (ConfigurableApplicationContext oldSchema = startApplication(database, "create")) {
            String base = baseUrl(oldSchema);
            String admin = login(base);
            pilotId = createPilot(base, admin);
            JdbcTemplate jdbc = oldSchema.getBean(JdbcTemplate.class);
            zeroId = insertLegacyBattery(jdbc, pilotId, "Legacy zero", 3);
            positiveId = insertLegacyBattery(jdbc, pilotId, "Legacy positive", 3);
            sendJson(base, admin, "POST", "/api/batteries/" + positiveId + "/charges",
                    "{\"chargedAt\":\"2025-01-01T10:00:00Z\",\"capacityCharged\":100,"
                            + "\"cellVoltages\":[3.7,3.8,3.9]}", 201);
            originalCharges = allPageContents(base, admin, "/api/batteries/" + positiveId + "/charges");
            long modelId = createModel(base, admin, pilotId);
            long airfieldId = createAirfield(base, admin);
            flightId = id(sendJson(base, admin, "POST", "/api/flights",
                    flightBody(pilotId, airfieldId, modelId, positiveId), 201));
            jdbc.update("UPDATE batteries SET cycles = 17 WHERE id = ?", positiveId);
            for (String column : List.of("c_rating", "cycles", "purchase_date")) {
                jdbc.execute("ALTER TABLE batteries ALTER COLUMN " + column + " SET NOT NULL");
            }
            for (String column : List.of("manufacturer", "battery_type", "charge_c_rating",
                    "max_discharge_c_rating")) {
                jdbc.execute("ALTER TABLE batteries DROP COLUMN " + column);
            }
        }
        try (ConfigurableApplicationContext upgraded = startApplication(database, "update")) {
            JdbcTemplate jdbc = upgraded.getBean(JdbcTemplate.class);
            String base = baseUrl(upgraded);
            String admin = login(base);
            assertEquals(originalCharges, allPageContents(base, admin,
                    "/api/batteries/" + positiveId + "/charges"));
            assertEquals(List.of(positiveId), ((List<?>) JsonPath.read(
                    get(base, admin, "/api/flights/" + flightId, 200), "$.batteryIds")).stream()
                    .map(value -> ((Number) value).longValue()).toList());
            assertEquals(0, jdbc.queryForObject("SELECT cycles FROM batteries WHERE id = ?", Integer.class, zeroId));
            assertEquals(17, jdbc.queryForObject("SELECT cycles FROM batteries WHERE id = ?", Integer.class, positiveId));
            assertEquals("2024-01-01", jdbc.queryForObject("SELECT purchase_date FROM batteries WHERE id = ?",
                    java.sql.Date.class, positiveId).toString());
            assertEquals(0, jdbc.queryForObject("SELECT c_rating FROM batteries WHERE id = ?",
                    java.math.BigDecimal.class, positiveId).compareTo(new java.math.BigDecimal("20")));
            assertEquals(pilotId, jdbc.queryForObject("SELECT pilot_id FROM batteries WHERE id = ?",
                    Long.class, positiveId));
            jdbc.update("UPDATE batteries SET cycles = NULL, c_rating = NULL, purchase_date = NULL WHERE id = ?",
                    zeroId);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM batteries WHERE id = ? AND cycles IS NULL"
                    + " AND c_rating IS NULL AND purchase_date IS NULL", Integer.class, zeroId));
        }
    }

    @Test
    void legacyModelPilotLinkIsBackfilledAndHistoryRemainsReadable() throws Exception {
        String database = "jdbc:h2:mem:flightlog-legacy-" + UUID.randomUUID().toString().replace("-", "")
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        long pilotId;
        long modelId;
        long flightId;
        long maintenanceId;
        long commentId;
        long auditId;
        List<?> originalFlightEntries;
        List<?> originalMaintenanceEntries;
        List<?> originalCommentEntries;
        List<?> originalAuditEntries;
        byte[] originalImage;
        try (ConfigurableApplicationContext legacyApplication = startApplication(database, "create")) {
            String base = baseUrl(legacyApplication);
            String admin = login(base);
            pilotId = createPilot(base, admin);
            modelId = createModel(base, admin, pilotId);
            long airfieldId = createAirfield(base, admin);
            long batteryId = createBattery(base, admin, pilotId);
            flightId = id(sendJson(base, admin, "POST", "/api/flights",
                    flightBody(pilotId, airfieldId, modelId, batteryId), 201));
            maintenanceId = id(sendJson(base, admin, "POST", "/api/models/" + modelId + "/maintenance",
                    "{\"date\":\"2025-01-02\",\"testEntry\":false}", 201));
            uploadImage(base, admin, modelId);
            originalImage = getImage(base, admin, modelId);
            commentId = id(sendJson(base, admin, "POST", "/api/models/" + modelId + "/comments",
                    "{\"text\":\"legacy comment\"}", 201));
            originalFlightEntries = allPageContents(base, admin, "/api/flights?modelId=" + modelId);
            originalMaintenanceEntries = allPageContents(base, admin, "/api/models/" + modelId + "/maintenance");
            originalCommentEntries = allPageContents(base, admin, "/api/models/" + modelId + "/comments");
            originalAuditEntries = allPageContents(base, admin, "/api/models/" + modelId + "/audit");
            String originalAudit = get(base, admin, "/api/models/" + modelId + "/audit?size=100", 200);
            auditId = ((Number) JsonPath.read(originalAudit, "$.content[0].id")).longValue();
            assertNotNull(auditId);
            assertTrue(originalAuditEntries.size() >= 2);

            JdbcTemplate jdbc = legacyApplication.getBean(JdbcTemplate.class);
            jdbc.execute("DROP TABLE model_pilot_backfill");
            jdbc.execute("DROP TABLE model_pilots");
            assertEquals(0, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'MODEL_PILOTS'
                    """, Integer.class));
            assertEquals(pilotId, jdbc.queryForObject("SELECT pilot_id FROM models WHERE id = ?",
                    Long.class, modelId));
        }

        try (ConfigurableApplicationContext upgradedApplication = startApplication(database, "update")) {
            String base = baseUrl(upgradedApplication);
            String admin = login(base);
            String model = get(base, admin, "/api/models/" + modelId, 200);
            assertEquals(modelId, ((Number) JsonPath.read(model, "$.id")).longValue());
            assertEquals(1, ((Number) JsonPath.read(model, "$.pilots.length()")).intValue());
            assertEquals(pilotId, ((Number) JsonPath.read(model, "$.pilots[0].id")).longValue());

            String modelPage = get(base, admin, "/api/models?pilotId=" + pilotId + "&size=100", 200);
            assertEquals(1, ((Number) JsonPath.read(modelPage, "$.content.length()")).intValue());
            assertEquals(modelId, ((Number) JsonPath.read(modelPage, "$.content[0].id")).longValue());

            String flights = get(base, admin, "/api/flights?modelId=" + modelId, 200);
            assertEquals(1, ((Number) JsonPath.read(flights, "$.content.length()")).intValue());
            assertEquals(flightId, ((Number) JsonPath.read(flights, "$.content[0].id")).longValue());
            assertEquals(originalFlightEntries, allPageContents(base, admin, "/api/flights?modelId=" + modelId));
            String maintenance = get(base, admin, "/api/models/" + modelId + "/maintenance", 200);
            assertEquals(1, ((Number) JsonPath.read(maintenance, "$.content.length()")).intValue());
            assertEquals(maintenanceId, ((Number) JsonPath.read(maintenance, "$.content[0].id")).longValue());
            assertEquals(originalMaintenanceEntries,
                    allPageContents(base, admin, "/api/models/" + modelId + "/maintenance"));

            HttpResponse<byte[]> imageResponse = HTTP.send(HttpRequest.newBuilder(
                            URI.create(base + "/api/models/" + modelId + "/image"))
                    .header("Authorization", "Bearer " + admin)
                    .GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, imageResponse.statusCode());
            byte[] imageBytes = imageResponse.body();
            assertArrayEquals(originalImage, imageBytes);
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(imageBytes));
            assertNotNull(image);
            assertEquals(1, image.getWidth());
            assertEquals(1, image.getHeight());

            String comments = get(base, admin, "/api/models/" + modelId + "/comments", 200);
            assertEquals(1, ((Number) JsonPath.read(comments, "$.content.length()")).intValue());
            assertEquals(commentId, ((Number) JsonPath.read(comments, "$.content[0].id")).longValue());
            assertEquals(originalCommentEntries, allPageContents(base, admin, "/api/models/" + modelId + "/comments"));
            List<?> auditEntriesAfterUpgrade = allPageContents(base, admin,
                    "/api/models/" + modelId + "/audit");
            assertEquals(originalAuditEntries, auditEntriesAfterUpgrade);
            assertTrue(auditEntriesAfterUpgrade.stream().map(entry -> (java.util.Map<?, ?>) entry)
                    .anyMatch(entry -> ((Number) entry.get("id")).longValue() == auditId));
        }
    }

    @Test
    void preFeatureStoredModelBatteryAndMultiBatteryFlightReadWithRequiredNullableFields() throws Exception {
        String database = "jdbc:h2:mem:flightlog-pre-feature-" + UUID.randomUUID().toString().replace("-", "")
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        long pilotId;
        long airfieldId;
        long modelId;
        long firstBatteryId;
        long secondBatteryId;
        long flightId;
        try (ConfigurableApplicationContext oldSchema = startApplication(database, "create")) {
            String base = baseUrl(oldSchema);
            String admin = login(base);
            pilotId = createPilot(base, admin);
            airfieldId = createAirfield(base, admin);
            JdbcTemplate jdbc = oldSchema.getBean(JdbcTemplate.class);

            for (String column : List.of("min_battery_cells", "max_battery_cells", "min_battery_capacity",
                    "max_battery_capacity", "min_battery_weight_grams", "max_battery_weight_grams")) {
                jdbc.execute("ALTER TABLE models DROP COLUMN " + column);
            }
            jdbc.execute("ALTER TABLE batteries DROP COLUMN weight_grams");
            jdbc.execute("ALTER TABLE flights DROP COLUMN battery_connection_mode");
            assertEquals(0, columnCount(jdbc, "models", "min_battery_cells"));
            assertEquals(0, columnCount(jdbc, "batteries", "weight_grams"));
            assertEquals(0, columnCount(jdbc, "flights", "battery_connection_mode"));

            modelId = insertLegacyModel(jdbc, pilotId);
            firstBatteryId = insertLegacyBattery(jdbc, pilotId, "Pre-feature pack one", 3);
            secondBatteryId = insertLegacyBattery(jdbc, pilotId, "Pre-feature pack two", 3);
            flightId = insertLegacyMultiBatteryFlight(jdbc, pilotId, airfieldId, modelId,
                    firstBatteryId, secondBatteryId);
        }

        try (ConfigurableApplicationContext upgraded = startApplication(database, "update")) {
            String base = baseUrl(upgraded);
            String admin = login(base);

            String model = get(base, admin, "/api/models/" + modelId, 200);
            assertEquals("Pre-feature stored model", JsonPath.read(model, "$.name"));
            assertRequiredNull(model, "batteryCompatibility");
            String modelPage = get(base, admin, "/api/models?pilotId=" + pilotId + "&size=100", 200);
            Map<?, ?> modelRecord = pageRecord(modelPage, modelId);
            assertEquals("Pre-feature stored model", modelRecord.get("name"));
            assertRequiredNull(modelRecord, "batteryCompatibility");

            String battery = get(base, admin, "/api/batteries/" + firstBatteryId, 200);
            assertEquals("Pre-feature pack one", JsonPath.read(battery, "$.name"));
            assertRequiredNull(battery, "weightGrams");
            String batteryPage = get(base, admin, "/api/batteries?size=100", 200);
            Map<?, ?> batteryRecord = pageRecord(batteryPage, firstBatteryId);
            assertEquals("Pre-feature pack one", batteryRecord.get("name"));
            assertRequiredNull(batteryRecord, "weightGrams");

            String flight = get(base, admin, "/api/flights/" + flightId, 200);
            assertEquals(List.of(firstBatteryId, secondBatteryId),
                    ((List<?>) JsonPath.read(flight, "$.batteryIds")).stream()
                            .map(value -> ((Number) value).longValue()).toList());
            assertRequiredNull(flight, "batteryConnectionMode");
            String flightPage = get(base, admin, "/api/flights?modelId=" + modelId + "&size=100", 200);
            Map<?, ?> flightRecord = pageRecord(flightPage, flightId);
            assertEquals(List.of(firstBatteryId, secondBatteryId),
                    ((List<?>) flightRecord.get("batteryIds")).stream()
                            .map(value -> ((Number) value).longValue()).toList());
            assertRequiredNull(flightRecord, "batteryConnectionMode");

            JdbcTemplate jdbc = upgraded.getBean(JdbcTemplate.class);
            assertEquals(1, columnCount(jdbc, "models", "min_battery_cells"));
            assertEquals(1, columnCount(jdbc, "batteries", "weight_grams"));
            assertEquals(1, columnCount(jdbc, "flights", "battery_connection_mode"));
        }
    }

    @Test
    void widensExistingCompatibilityDecimalsWithoutChangingStoredValues() throws Exception {
        String database = "jdbc:h2:mem:flightlog-decimal-migration-" + UUID.randomUUID().toString().replace("-", "")
                + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        long pilotId;
        long modelId;
        long batteryId;
        try (ConfigurableApplicationContext priorSchema = startApplication(database, "create")) {
            String base = baseUrl(priorSchema);
            String admin = login(base);
            pilotId = createPilot(base, admin);
            modelId = createModel(base, admin, pilotId);
            String guide = """
                    {"name":"Legacy model","status":"READY","type":"PLANE",
                     "batteryCompatibility":{"minCapacity":0.25,"maxCapacity":0.75,
                     "minWeightGrams":1.234567,"maxWeightGrams":2.345678}}
                    """;
            sendJson(base, admin, "PUT", "/api/models/" + modelId, guide, 200);
            String battery = sendJson(base, admin, "POST", "/api/batteries",
                    "{\"pilotId\":" + pilotId
                            + ",\"name\":\"Legacy decimal battery\",\"cellCount\":1,\"capacity\":1500,"
                            + "\"cRating\":20,\"purchaseDate\":\"2024-01-01\",\"weightGrams\":3.456789}",
                    201);
            batteryId = id(battery);

            JdbcTemplate jdbc = priorSchema.getBean(JdbcTemplate.class);
            jdbc.execute("ALTER TABLE models ALTER COLUMN min_battery_capacity SET DATA TYPE NUMERIC(10,2)");
            jdbc.execute("ALTER TABLE models ALTER COLUMN max_battery_capacity SET DATA TYPE NUMERIC(10,2)");
            jdbc.execute("ALTER TABLE models ALTER COLUMN min_battery_weight_grams SET DATA TYPE NUMERIC(14,6)");
            jdbc.execute("ALTER TABLE models ALTER COLUMN max_battery_weight_grams SET DATA TYPE NUMERIC(14,6)");
            jdbc.execute("ALTER TABLE batteries ALTER COLUMN weight_grams SET DATA TYPE NUMERIC(14,6)");
        }

        try (ConfigurableApplicationContext upgraded = startApplication(database, "update")) {
            String base = baseUrl(upgraded);
            String admin = login(base);
            String model = get(base, admin, "/api/models/" + modelId, 200);
            assertJsonDecimal(model, "$.batteryCompatibility.minCapacity", "0.25");
            assertJsonDecimal(model, "$.batteryCompatibility.maxCapacity", "0.75");
            assertJsonDecimal(model, "$.batteryCompatibility.minWeightGrams", "1.234567");
            assertJsonDecimal(model, "$.batteryCompatibility.maxWeightGrams", "2.345678");
            String battery = get(base, admin, "/api/batteries/" + batteryId, 200);
            assertJsonDecimal(battery, "$.weightGrams", "3.456789");

            sendJson(base, admin, "PUT", "/api/models/" + modelId,
                    "{\"name\":\"Legacy model\",\"status\":\"READY\",\"type\":\"PLANE\","
                            + "\"batteryCompatibility\":{\"minCapacity\":0.015,\"maxCapacity\":0.025,"
                            + "\"minWeightGrams\":0.0000001,\"maxWeightGrams\":0.0000002}}",
                    200);
            sendJson(base, admin, "PUT", "/api/batteries/" + batteryId,
                    "{\"pilotId\":" + pilotId
                            + ",\"name\":\"Legacy decimal battery\",\"cellCount\":1,\"capacity\":1500,"
                            + "\"cRating\":20,\"purchaseDate\":\"2024-01-01\",\"weightGrams\":0.0000001}",
                    200);
            String reloadedModel = get(base, admin, "/api/models/" + modelId, 200);
            assertJsonDecimal(reloadedModel, "$.batteryCompatibility.minCapacity", "0.015");
            assertJsonDecimal(reloadedModel, "$.batteryCompatibility.minWeightGrams", "0.0000001");
            assertJsonDecimal(get(base, admin, "/api/batteries/" + batteryId, 200),
                    "$.weightGrams", "0.0000001");
        }
    }

    private List<?> allPageContents(String base, String token, String path) throws Exception {
        List<Object> contents = new ArrayList<>();
        int page = 0;
        int totalPages;
        do {
            String separator = path.contains("?") ? "&" : "?";
            String response = get(base, token, path + separator + "page=" + page + "&size=100", 200);
            contents.addAll(JsonPath.read(response, "$.content"));
            totalPages = ((Number) JsonPath.read(response, "$.totalPages")).intValue();
            page++;
        } while (page < totalPages);
        return contents;
    }

    private long insertLegacyModel(JdbcTemplate jdbc, long pilotId) {
        jdbc.update("INSERT INTO models (pilot_id, name, status, type, version) VALUES (?, ?, 'READY', 'PLANE', 0)",
                pilotId, "Pre-feature stored model");
        long modelId = jdbc.queryForObject("SELECT id FROM models WHERE name = ?",
                Long.class, "Pre-feature stored model");
        jdbc.update("INSERT INTO model_pilots (model_id, pilot_id) VALUES (?, ?)", modelId, pilotId);
        return modelId;
    }

    private long insertLegacyBattery(JdbcTemplate jdbc, long pilotId, String name, int cells) {
        jdbc.update("""
                INSERT INTO batteries
                    (pilot_id, name, cell_count, capacity, c_rating, cycles, purchase_date, status, version)
                VALUES (?, ?, ?, 1500, 20, 0, DATE '2024-01-01', 'ACTIVE', 0)
                """, pilotId, name, cells);
        long batteryId = jdbc.queryForObject("SELECT id FROM batteries WHERE name = ?", Long.class, name);
        jdbc.update("INSERT INTO battery_pilots (battery_id, pilot_id) VALUES (?, ?)", batteryId, pilotId);
        return batteryId;
    }

    private long insertLegacyMultiBatteryFlight(JdbcTemplate jdbc, long pilotId, long airfieldId, long modelId,
            long firstBatteryId, long secondBatteryId) {
        jdbc.update("""
                INSERT INTO flights
                    (pilot_id, airfield_id, model_id, takeoff_at, duration_seconds, takeoff_landing_count, event, version)
                VALUES (?, ?, ?, TIMESTAMP WITH TIME ZONE '2025-01-01 10:00:00+00:00', 120, 1, 'Pre-feature flight', 0)
                """, pilotId, airfieldId, modelId);
        long flightId = jdbc.queryForObject("SELECT id FROM flights WHERE event = ?",
                Long.class, "Pre-feature flight");
        jdbc.update("INSERT INTO flight_batteries (flight_id, battery_id) VALUES (?, ?)",
                flightId, firstBatteryId);
        jdbc.update("INSERT INTO flight_batteries (flight_id, battery_id) VALUES (?, ?)",
                flightId, secondBatteryId);
        return flightId;
    }

    private int columnCount(JdbcTemplate jdbc, String table, String column) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = ? AND COLUMN_NAME = ?
                """, Integer.class, table.toUpperCase(java.util.Locale.ROOT),
                column.toUpperCase(java.util.Locale.ROOT));
    }

    private Map<?, ?> pageRecord(String response, long recordId) {
        List<Map<String, Object>> records = JsonPath.read(response, "$.content[?(@.id==" + recordId + ")]");
        assertEquals(1, records.size(), "Expected record " + recordId + " in public list response");
        return records.getFirst();
    }

    private void assertRequiredNull(String response, String field) {
        Map<?, ?> record = JsonPath.read(response, "$");
        assertRequiredNull(record, field);
    }

    private void assertRequiredNull(Map<?, ?> record, String field) {
        assertTrue(record.containsKey(field), field + " must be present in the legacy response");
        assertEquals(null, record.get(field), field + " must remain null for a pre-feature record");
    }

    private void assertJsonDecimal(String response, String path, String expected) {
        Object value = JsonPath.read(response, path);
        assertTrue(value instanceof Number, path + " must be a JSON number");
        assertEquals(0, new java.math.BigDecimal(value.toString())
                .compareTo(new java.math.BigDecimal(expected)), path);
    }

    private ConfigurableApplicationContext startApplication(String database, String ddlMode) {
        return new SpringApplicationBuilder(FlightLogApplication.class)
                .web(WebApplicationType.SERVLET)
                .run("--server.port=0", "--spring.datasource.url=" + database, "--spring.datasource.username=sa",
                        "--spring.datasource.password=", "--spring.jpa.hibernate.ddl-auto=" + ddlMode,
                        "--spring.flyway.enabled=false",
                        "--flightlog.bootstrap-admin.username=" + ADMIN_USERNAME,
                        "--flightlog.bootstrap-admin.password=" + ADMIN_PASSWORD,
                        "--spring.main.banner-mode=off");
    }

    private String baseUrl(ConfigurableApplicationContext application) {
        int port = ((ServletWebServerApplicationContext) application).getWebServer().getPort();
        return "http://127.0.0.1:" + port;
    }

    private String login(String base) throws Exception {
        String response = sendJson(base, null, "POST", "/api/auth/login",
                "{\"username\":\"" + ADMIN_USERNAME + "\",\"password\":\"" + ADMIN_PASSWORD + "\"}", 200);
        return JsonPath.read(response, "$.token");
    }

    private long createPilot(String base, String admin) throws Exception {
        return id(sendJson(base, admin, "POST", "/api/pilots",
                "{\"name\":\"Legacy pilot\",\"description\":\"\",\"registration\":null}", 201));
    }

    private long createModel(String base, String admin, long pilotId) throws Exception {
        return id(sendJson(base, admin, "POST", "/api/models",
                "{\"pilotId\":" + pilotId
                        + ",\"name\":\"Legacy model\",\"status\":\"READY\",\"type\":\"PLANE\"}", 201));
    }

    private long createAirfield(String base, String admin) throws Exception {
        return id(sendJson(base, admin, "POST", "/api/airfields",
                "{\"name\":\"Legacy airfield\",\"latitude\":0,\"longitude\":0}", 201));
    }

    private long createBattery(String base, String admin, long pilotId) throws Exception {
        return id(sendJson(base, admin, "POST", "/api/batteries",
                "{\"pilotId\":" + pilotId
                        + ",\"name\":\"Legacy battery\",\"cellCount\":2,\"capacity\":1000,"
                        + "\"cRating\":20,\"purchaseDate\":\"2024-01-01\"}", 201));
    }

    private String flightBody(long pilotId, long airfieldId, long modelId, long batteryId) {
        return "{\"pilotId\":" + pilotId + ",\"airfieldId\":" + airfieldId + ",\"modelId\":" + modelId
                + ",\"batteryIds\":[" + batteryId + "],\"takeoffAt\":\"2025-01-01T10:00:00Z\","
                + "\"durationSeconds\":60}";
    }

    private void uploadImage(String base, String admin, long modelId) throws Exception {
        String boundary = "LegacyImage" + UUID.randomUUID().toString().replace("-", "");
        byte[] prefix = ("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"legacy.png\"\r\n"
                + "Content-Type: image/png\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] suffix = ("\r\n--" + boundary + "--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] multipart = new byte[prefix.length + PNG.length + suffix.length];
        System.arraycopy(prefix, 0, multipart, 0, prefix.length);
        System.arraycopy(PNG, 0, multipart, prefix.length, PNG.length);
        System.arraycopy(suffix, 0, multipart, prefix.length + PNG.length, suffix.length);
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/models/" + modelId + "/image"))
                .header("Authorization", "Bearer " + admin)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(multipart)).build();
        HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, response.statusCode(), new String(response.body(), java.nio.charset.StandardCharsets.UTF_8));
    }

    private byte[] getImage(String base, String admin, long modelId) throws Exception {
        HttpResponse<byte[]> response = HTTP.send(HttpRequest.newBuilder(
                        URI.create(base + "/api/models/" + modelId + "/image"))
                .header("Authorization", "Bearer " + admin)
                .GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, response.statusCode());
        return response.body();
    }

    private String get(String base, String token, String path, int expectedStatus) throws Exception {
        return send(base, token, "GET", path, null, "application/json", expectedStatus);
    }

    private String sendJson(String base, String token, String method, String path, String body, int expectedStatus)
            throws Exception {
        return send(base, token, method, path, body, "application/json", expectedStatus);
    }

    private String send(String base, String token, String method, String path, String body, String contentType,
            int expectedStatus) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                .header("Accept", "application/json");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", contentType)
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        HttpResponse<String> response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(expectedStatus, response.statusCode(), response.body());
        return response.body();
    }

    private long id(String response) {
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }
}
