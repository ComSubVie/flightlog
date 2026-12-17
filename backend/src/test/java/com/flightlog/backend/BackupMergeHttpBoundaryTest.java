package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "flightlog.bootstrap-admin.username=boundary-admin",
        "flightlog.bootstrap-admin.password=BoundaryAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:backup-merge-http-boundary;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
class BackupMergeHttpBoundaryTest {
    private static final long FILE_LIMIT = 64L * 1024 * 1024;
    private static final long IMAGE_LIMIT = 5L * 1024 * 1024;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static final String EMPTY_SNAPSHOT = "{\"formatVersion\":1,\"users\":[],\"pilots\":[],\"models\":[],"
            + "\"batteries\":[],\"airfields\":[],\"flights\":[],\"charges\":[],\"maintenanceEntries\":[],"
            + "\"modelImages\":[],\"pilotImages\":[],\"comments\":[],\"auditEntries\":[],"
            + "\"historicalTargets\":[]}";

    @Value("${local.server.port}")
    private int port;

    @Test
    void versionedFileAndImageLimitsAreEnforcedByTheEmbeddedHttpMultipartBoundary() throws Exception {
        String token = login();
        byte[] prefix = EMPTY_SNAPSHOT.getBytes(StandardCharsets.UTF_8);
        byte[] exactlyAtFileLimit = new byte[(int) FILE_LIMIT];
        System.arraycopy(prefix, 0, exactlyAtFileLimit, 0, prefix.length);
        Arrays.fill(exactlyAtFileLimit, prefix.length, exactlyAtFileLimit.length, (byte) ' ');
        HttpResponse<String> accepted = preview(exactlyAtFileLimit, token);
        assertEquals(200, accepted.statusCode(), accepted.body());
        exactlyAtFileLimit = null;

        byte[] oneByteOverFileLimit = new byte[(int) FILE_LIMIT + 1];
        System.arraycopy(prefix, 0, oneByteOverFileLimit, 0, prefix.length);
        Arrays.fill(oneByteOverFileLimit, prefix.length, oneByteOverFileLimit.length, (byte) ' ');
        HttpResponse<String> rejected = preview(oneByteOverFileLimit, token);
        assertEquals(400, rejected.statusCode(), rejected.body());
        assertTrue(rejected.body().contains("64 MiB"));

        byte[] tinyPng = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/fXcAAAAASUVORK5CYII=");
        byte[] exactlyAtImageLimit = Arrays.copyOf(tinyPng, (int) IMAGE_LIMIT);
        HttpResponse<String> exactImageResponse = preview(imageSnapshot(exactlyAtImageLimit), token);
        assertEquals(400, exactImageResponse.statusCode());
        assertTrue(exactImageResponse.body().contains("normalized PNG"),
                "the exactly-5-MiB image passes the inclusive size check and fails canonical-byte validation");

        byte[] overImageLimit = Arrays.copyOf(tinyPng, (int) IMAGE_LIMIT + 1);
        HttpResponse<String> overImageResponse = preview(imageSnapshot(overImageLimit), token);
        assertEquals(400, overImageResponse.statusCode());
        assertTrue(overImageResponse.body().contains("5 MiB"));

        HttpResponse<String> exactPilotImageResponse = preview(pilotImageSnapshot(exactlyAtImageLimit), token);
        assertEquals(400, exactPilotImageResponse.statusCode());
        assertTrue(exactPilotImageResponse.body().contains("normalized PNG"));

        HttpResponse<String> overPilotImageResponse = preview(pilotImageSnapshot(overImageLimit), token);
        assertEquals(400, overPilotImageResponse.statusCode());
        assertTrue(overPilotImageResponse.body().contains("5 MiB"));

        String validBattery = "{\"" + "key\":\"battery-boundary\",\"pilotKeys\":[\"pilot-boundary\"],"
                + "\"name\":\"Boundary battery\",\"cellCount\":1,\"capacity\":1000,\"cRating\":20,"
                + "\"cycles\":0,\"purchaseDate\":\"2025-01-01\",\"status\":\"ACTIVE\"}";
        String bothBattery = validBattery.replace("\"pilotKeys\":[\"pilot-boundary\"],",
                "\"pilotKey\":\"pilot-boundary\",\"pilotKeys\":[\"pilot-boundary\"],");
        String neitherBattery = validBattery.replace("\"pilotKeys\":[\"pilot-boundary\"],", "");
        for (String battery : java.util.List.of(bothBattery, neitherBattery)) {
            String body = EMPTY_SNAPSHOT.replace("\"batteries\":[]", "\"batteries\":[" + battery + "]")
                    .replace("\"pilots\":[]", "\"pilots\":[{\"key\":\"pilot-boundary\",\"name\":\"Pilot\","
                            + "\"description\":null,\"registration\":null,\"managerKeys\":[]}]");
            HttpResponse<String> response = preview(body.getBytes(StandardCharsets.UTF_8), token);
            assertEquals(400, response.statusCode(), response.body());
        }
    }

    private String login() throws Exception {
        byte[] body = "{\"username\":\"boundary-admin\",\"password\":\"BoundaryAdmin2026!\"}"
                .getBytes(StandardCharsets.UTF_8);
        HttpResponse<String> response = CLIENT.send(HttpRequest.newBuilder(uri("/api/auth/login"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(body)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(200, response.statusCode(), response.body());
        JsonNode json = MAPPER.readTree(response.body());
        return json.path("token").asText();
    }

    private HttpResponse<String> preview(byte[] content, String token) throws Exception {
        String boundary = "FeatureT13" + UUID.randomUUID().toString().replace("-", "");
        byte[] header = ("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"snapshot.json\"\r\n"
                + "Content-Type: application/json\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] footer = ("\r\n--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"mode\"\r\n\r\nmerge\r\n"
                + "--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        HttpRequest.BodyPublisher multipart = HttpRequest.BodyPublishers.concat(
                HttpRequest.BodyPublishers.ofByteArray(header),
                HttpRequest.BodyPublishers.ofByteArray(content),
                HttpRequest.BodyPublishers.ofByteArray(footer));
        return CLIENT.send(HttpRequest.newBuilder(uri("/api/data-transfers/backup/preview"))
                        .header("Authorization", "Bearer " + token)
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .POST(multipart).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private byte[] imageSnapshot(byte[] image) {
        String key = UUID.randomUUID().toString();
        String pilotKey = "pilot-" + key;
        String modelKey = "model-" + key;
        String imageJson = "{\"formatVersion\":1,\"users\":[],"
                + "\"pilots\":[{\"key\":\"" + pilotKey + "\",\"name\":\"Boundary pilot\","
                + "\"description\":null,\"registration\":null,\"managerKeys\":[]}],"
                + "\"models\":[{\"key\":\"" + modelKey + "\",\"name\":\"Boundary model\","
                + "\"buildDate\":null,\"type\":\"PLANE\",\"status\":\"READY\","
                + "\"pilotKeys\":[\"" + pilotKey + "\"],\"batteryCompatibility\":null}],"
                + "\"batteries\":[],\"airfields\":[],\"flights\":[],\"charges\":[],"
                + "\"maintenanceEntries\":[],\"modelImages\":[{\"key\":\"image-" + key
                + "\",\"modelKey\":\"" + modelKey + "\",\"imageBase64\":\""
                + Base64.getEncoder().encodeToString(image) + "\"}],\"pilotImages\":[],"
                + "\"comments\":[],\"auditEntries\":[],\"historicalTargets\":[]}";
        return imageJson.getBytes(StandardCharsets.UTF_8);
    }

    private byte[] pilotImageSnapshot(byte[] image) {
        String key = UUID.randomUUID().toString();
        String pilotKey = "pilot-" + key;
        String imageJson = "{\"formatVersion\":1,\"users\":[],"
                + "\"pilots\":[{\"key\":\"" + pilotKey + "\",\"name\":\"Boundary pilot\","
                + "\"description\":null,\"registration\":null,\"managerKeys\":[]}],"
                + "\"models\":[],\"batteries\":[],\"airfields\":[],\"flights\":[],\"charges\":[],"
                + "\"maintenanceEntries\":[],\"modelImages\":[],"
                + "\"pilotImages\":[{\"key\":\"pilot-image-" + key
                + "\",\"pilotKey\":\"" + pilotKey + "\",\"imageBase64\":\""
                + Base64.getEncoder().encodeToString(image) + "\"}],"
                + "\"comments\":[],\"auditEntries\":[],\"historicalTargets\":[]}";
        return imageJson.getBytes(StandardCharsets.UTF_8);
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }
}
