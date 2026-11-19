package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flightlog.backend.flight.FlightImportFixtures;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "flightlog.bootstrap-admin.username=flight-http-admin",
        "flightlog.bootstrap-admin.password=FlightHttpAdmin2026!",
        "spring.datasource.url=jdbc:h2:mem:flight-import-http;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
class FlightImportHttpBoundaryTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Test
    void flightMergeRealMultipartInclusive64MiBAndUnchangedModelImageBoundary() throws Exception {
        JsonNode login = json("POST", "/api/auth/login", null,
                Map.of("username", "flight-http-admin", "password", "FlightHttpAdmin2026!"), 200);
        assertTrue(login.get("token").isTextual());
        String token = login.get("token").textValue();
        byte[] exact = FlightImportFixtures.workbookAtFileLimit();
        assertEquals(64 * 1024 * 1024, exact.length);
        var accepted = multipart("POST", "/api/flight-transfers/preview?format=xlsx", token, exact, "file");
        assertEquals(200, accepted.statusCode(), accepted.body());
        JsonNode counts = MAPPER.readTree(accepted.body()).get("flights");
        for (String name : java.util.List.of("create", "update", "noOp")) {
            assertTrue(counts.get(name).isIntegralNumber());
            assertEquals(0, counts.get(name).intValue());
        }
        byte[] over = Arrays.copyOf(exact, exact.length + 1);
        exact = null;
        var rejected = multipart("POST", "/api/flight-transfers/preview?format=xlsx", token, over, "file");
        assertApiError(rejected, "64 MiB");
        over = null;
        var malformed = multipart("POST", "/api/flight-transfers/preview?format=csv", token,
                "key,invalid".getBytes(StandardCharsets.UTF_8), "wrongPart");
        assertApiError(malformed, "parsed");
        var pilot = json("POST", "/api/pilots", token, Map.of("name", "Image boundary pilot"), 201);
        long pilotId = pilot.get("id").longValue();
        var model = json("POST", "/api/models", token, Map.of("name", "Image boundary model",
                "pilotId", pilotId, "buildDate", "2025-01-01", "status", "READY", "type", "PLANE"), 201);
        long modelId = model.get("id").longValue();
        byte[] png = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/fXcAAAAASUVORK5CYII=");
        byte[] imageExact = Arrays.copyOf(png, 5 * 1024 * 1024);
        var imageAccepted = multipart("PUT", "/api/models/" + modelId + "/image", token, imageExact, "file");
        assertEquals(200, imageAccepted.statusCode(), imageAccepted.body());
        var imageRejected = multipart("PUT", "/api/models/" + modelId + "/image", token,
                Arrays.copyOf(imageExact, imageExact.length + 1), "file");
        assertApiError(imageRejected, "5 MiB");
    }

    private void assertApiError(HttpResponse<String> response, String message) throws Exception {
        assertEquals(400, response.statusCode(), response.body());
        JsonNode error = MAPPER.readTree(response.body());
        assertTrue(error.get("status").isIntegralNumber());
        assertEquals(400, error.get("status").intValue());
        assertTrue(error.get("message").isTextual());
        assertTrue(error.get("message").textValue().contains(message), response.body());
        assertTrue(error.get("fieldErrors").isObject());
    }

    private JsonNode json(String method, String path, String token, Object body, int expected) throws Exception {
        var request = HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json");
        if (token != null) request.header("Authorization", "Bearer " + token);
        var response = CLIENT.send(request.method(method,
                        HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(body))).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(expected, response.statusCode(), response.body());
        return MAPPER.readTree(response.body());
    }

    private HttpResponse<String> multipart(String method, String path, String token, byte[] bytes, String part)
            throws Exception {
        String boundary = "FlightImport" + UUID.randomUUID();
        String prefix = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + part
                + "\"; filename=\"synthetic.data\"\r\nContent-Type: application/octet-stream\r\n\r\n";
        var content = HttpRequest.BodyPublishers.concat(
                HttpRequest.BodyPublishers.ofString(prefix),
                HttpRequest.BodyPublishers.ofByteArray(bytes),
                HttpRequest.BodyPublishers.ofString("\r\n--" + boundary + "--\r\n"));
        return CLIENT.send(HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + token)
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .method(method, content).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }
}
