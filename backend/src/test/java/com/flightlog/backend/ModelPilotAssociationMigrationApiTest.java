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

    private ConfigurableApplicationContext startApplication(String database, String ddlMode) {
        return new SpringApplicationBuilder(FlightLogApplication.class)
                .web(WebApplicationType.SERVLET)
                .run("--server.port=0", "--spring.datasource.url=" + database, "--spring.datasource.username=sa",
                        "--spring.datasource.password=", "--spring.jpa.hibernate.ddl-auto=" + ddlMode,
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
