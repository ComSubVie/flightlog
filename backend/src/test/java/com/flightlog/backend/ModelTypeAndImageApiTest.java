package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-model-images;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class ModelTypeAndImageApiTest {
    private static final List<String> TYPES = List.of("PLANE", "HELICOPTER", "DRONE", "OTHER");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void generatedOpenApiDocumentsImageUploadLimitsAndBadRequestShape() throws Exception {
        String openApi = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String operationDescription = JsonPath.read(openApi, "$.paths['/api/models/{id}/image'].put.description");
        assertTrue(operationDescription.contains("JPEG or PNG"));
        assertTrue(operationDescription.contains("5 MiB"));
        assertTrue(operationDescription.contains("4096 pixels per side"));
        assertTrue(operationDescription.contains("16 megapixels total"));
        assertEquals("#/components/schemas/ApiErrorResponse",
                JsonPath.read(openApi, "$.paths['/api/models/{id}/image'].put.responses['400'].content"
                        + "['application/json'].schema['$ref']"));
    }

    @Test
    void everySupportedTypeIsAcceptedAndReturnedByCreateUpdateGetAndList() throws Exception {
        String token = registerPilot();
        long pilotId = createPilot(token);
        for (String type : TYPES) {
            String created = createModel(token, pilotId, type, 201);
            long modelId = id(created);
            assertEquals(type, JsonPath.read(created, "$.type"));
            assertEquals("/api/models/" + modelId + "/image", JsonPath.read(created, "$.imageUrl"));

            String other = TYPES.get((TYPES.indexOf(type) + 1) % TYPES.size());
            mockMvc.perform(json(put("/api/models/{id}", modelId), token).content(modelUpdateBody("Renamed", other)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.type").value(other))
                    .andExpect(jsonPath("$.imageUrl").value("/api/models/" + modelId + "/image"));
            mockMvc.perform(json(get("/api/models/{id}", modelId), token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.type").value(other))
                    .andExpect(jsonPath("$.imageUrl").value("/api/models/" + modelId + "/image"))
                    .andExpect(jsonPath("$.content").doesNotExist());
            mockMvc.perform(json(get("/api/models?size=100"), token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[?(@.id==" + modelId + ")].type").value(other))
                    .andExpect(jsonPath("$.content[?(@.id==" + modelId + ")].imageUrl")
                            .value("/api/models/" + modelId + "/image"));
        }
    }

    @Test
    void missingAndUnknownTypesAreRejectedWithTheStandardErrorShape() throws Exception {
        String token = registerPilot();
        long pilotId = createPilot(token);
        mockMvc.perform(json(post("/api/models"), token).content("""
                        {"pilotId":%d,"name":"No Type","status":"READY"}
                        """.formatted(pilotId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Request validation failed"))
                .andExpect(jsonPath("$.fieldErrors.type").exists());
        mockMvc.perform(json(post("/api/models"), token).content("""
                        {"pilotId":%d,"name":"Unknown Type","status":"READY","type":"HOVERCRAFT"}
                        """.formatted(pilotId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Request could not be parsed"))
                .andExpect(jsonPath("$.fieldErrors").isMap());

        long modelId = id(createModel(token, pilotId, "PLANE", 201));
        mockMvc.perform(json(put("/api/models/{id}", modelId), token).content("""
                        {"pilotId":%d,"name":"No Type","status":"READY"}
                        """.formatted(pilotId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.type").exists());
        mockMvc.perform(json(put("/api/models/{id}", modelId), token).content("""
                        {"pilotId":%d,"name":"Unknown","status":"READY","type":"BOAT"}
                        """.formatted(pilotId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request could not be parsed"));
    }

    @Test
    void persistedLegacyModelWithoutTypeIsReturnedAsOther() throws Exception {
        String token = registerPilot();
        long modelId = id(createModel(token, createPilot(token), "PLANE", 201));

        // Legacy rows predate the type column, so the NOT NULL constraint is lifted to persist a null type.
        jdbc.execute("ALTER TABLE models ALTER COLUMN type SET NULL");
        try {
            assertEquals(1, jdbc.update("UPDATE models SET type = NULL WHERE id = ?", modelId));

            mockMvc.perform(json(get("/api/models/{id}", modelId), token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.type").value("OTHER"));
            mockMvc.perform(json(get("/api/models?size=100"), token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[?(@.id==" + modelId + ")].type").value("OTHER"));
        } finally {
            jdbc.update("UPDATE models SET type = 'OTHER' WHERE type IS NULL");
            jdbc.execute("ALTER TABLE models ALTER COLUMN type SET NOT NULL");
        }
    }

    @Test
    void jpegAndPngUploadsAreAcceptedAndServedAsPng() throws Exception {
        String token = registerPilot();
        long modelId = id(createModel(token, createPilot(token), "PLANE", 201));

        byte[] png = image(300, 200, "png", BufferedImage.TYPE_INT_ARGB);
        mockMvc.perform(upload(modelId, token, "plane.png", "image/png", png))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("/api/models/" + modelId + "/image"))
                .andExpect(jsonPath("$.content").doesNotExist());
        byte[] storedPng = fetchImage(modelId, token, "image/png");
        assertTrue(isPng(storedPng));

        byte[] jpeg = image(300, 200, "jpeg", BufferedImage.TYPE_INT_RGB);
        mockMvc.perform(upload(modelId, token, "plane.jpg", "image/jpeg", jpeg)).andExpect(status().isOk());
        byte[] storedJpeg = fetchImage(modelId, token, "image/png");
        assertTrue(isPng(storedJpeg));
        assertEquals(300, decode(storedJpeg).getWidth());
    }

    @Test
    void unsupportedCorruptAndOversizedUploadsAreRejectedWithTheStandardErrorShape() throws Exception {
        String token = registerPilot();
        long modelId = id(createModel(token, createPilot(token), "PLANE", 201));

        assertRejected(modelId, token, "notes.txt", "text/plain", "hello".getBytes());
        assertRejected(modelId, token, "empty.png", "image/png", new byte[0]);
        assertRejected(modelId, token, "fake.png", "image/png", "not an image at all".getBytes());
        assertRejected(modelId, token, "gif.png", "image/png", image(20, 20, "gif", BufferedImage.TYPE_INT_RGB));
        byte[] truncated = image(200, 200, "png", BufferedImage.TYPE_INT_RGB);
        assertRejected(modelId, token, "truncated.png", "image/png", java.util.Arrays.copyOf(truncated, 40));
        byte[] corruptJpeg = new byte[200];
        corruptJpeg[0] = (byte) 0xFF;
        corruptJpeg[1] = (byte) 0xD8;
        corruptJpeg[2] = (byte) 0xFF;
        assertRejected(modelId, token, "corrupt.jpg", "image/jpeg", corruptJpeg);

        assertRejected(modelId, token, "wide.png", "image/png", image(4097, 10, "png", BufferedImage.TYPE_BYTE_GRAY));
        assertRejected(modelId, token, "tall.png", "image/png", image(10, 4097, "png", BufferedImage.TYPE_BYTE_GRAY));
        assertRejected(modelId, token, "megapixels.png", "image/png", image(4000, 4001, "png", BufferedImage.TYPE_BYTE_GRAY));

        mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                        .file(new MockMultipartFile("other", "x.png", "image/png", new byte[] {1}))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request could not be parsed"));

        mockMvc.perform(get("/api/models/{id}/image", modelId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(content().contentType("image/svg+xml"));

        int imageLimit = 5 * 1024 * 1024;
        byte[] exactLimit = java.util.Arrays.copyOf(
                image(32, 32, "png", BufferedImage.TYPE_INT_RGB), imageLimit);
        mockMvc.perform(upload(modelId, token, "exact-limit.png", "image/png", exactLimit))
                .andExpect(status().isOk());

        byte[] tooLarge = java.util.Arrays.copyOf(exactLimit, imageLimit + 1);
        mockMvc.perform(upload(modelId, token, "over-limit.png", "image/png", tooLarge))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").isString())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Image must not exceed 5 MiB"))
                .andExpect(jsonPath("$.fieldErrors").isMap());
    }

    @Test
    void imagesAreNormalizedToPngWithinBoundsPreservingAspectRatioWithoutUpscaling() throws Exception {
        String token = registerPilot();
        long modelId = id(createModel(token, createPilot(token), "PLANE", 201));

        BufferedImage wide = uploadAndRead(modelId, token, 2000, 1000, "png");
        assertEquals(512, wide.getWidth());
        assertEquals(256, wide.getHeight());

        BufferedImage tall = uploadAndRead(modelId, token, 1000, 3000, "jpeg");
        assertEquals(171, tall.getWidth());
        assertEquals(512, tall.getHeight());

        BufferedImage square = uploadAndRead(modelId, token, 4096, 3900, "png");
        assertTrue(square.getWidth() <= 512 && square.getHeight() <= 512);
        assertEquals(4096.0 / 3900.0, (double) square.getWidth() / square.getHeight(), 0.01);

        BufferedImage small = uploadAndRead(modelId, token, 100, 50, "png");
        assertEquals(100, small.getWidth());
        assertEquals(50, small.getHeight());

        BufferedImage exact = uploadAndRead(modelId, token, 512, 512, "jpeg");
        assertEquals(512, exact.getWidth());
        assertEquals(512, exact.getHeight());

        BufferedImage maxSource = uploadAndRead(modelId, token, 4000, 4000, "png");
        assertEquals(512, maxSource.getWidth());
        assertEquals(512, maxSource.getHeight());
    }

    @Test
    void eachTypeHasADistinctDefaultThatFollowsTypeChangesUntilCustomImageIsRemoved() throws Exception {
        String token = registerPilot();
        long pilotId = createPilot(token);
        Set<String> distinct = new HashSet<>();
        for (String type : TYPES) {
            long modelId = id(createModel(token, pilotId, type, 201));
            distinct.add(java.util.Base64.getEncoder().encodeToString(fetchImage(modelId, token, "image/svg+xml")));
        }
        assertEquals(TYPES.size(), distinct.size());

        long modelId = id(createModel(token, pilotId, "PLANE", 201));
        byte[] planeDefault = fetchImage(modelId, token, "image/svg+xml");
        updateModel(token, modelId, "Retyped", "HELICOPTER");
        byte[] helicopterDefault = fetchImage(modelId, token, "image/svg+xml");
        assertFalse(java.util.Arrays.equals(planeDefault, helicopterDefault));

        mockMvc.perform(upload(modelId, token, "custom.png", "image/png", image(64, 64, "png", BufferedImage.TYPE_INT_RGB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transferKey").doesNotExist());
        Long imageId = jdbc.queryForObject("select id from model_images where model_id = ?", Long.class, modelId);
        String transferKey = jdbc.queryForObject(
                "select transfer_key from model_images where id = ?", String.class, imageId);
        assertNotNull(transferKey);
        assertFalse(transferKey.isBlank());
        assertTrue(transferKey.length() <= 80);
        byte[] custom = fetchImage(modelId, token, "image/png");

        updateModel(token, modelId, "Renamed again", "HELICOPTER");
        assertArrayEquals(custom, fetchImage(modelId, token, "image/png"));
        updateModel(token, modelId, "Renamed again", "DRONE");
        assertArrayEquals(custom, fetchImage(modelId, token, "image/png"));
        mockMvc.perform(json(post("/api/models/{id}/comments", modelId), token).content("{\"text\":\"Still custom\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(json(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/models/{id}/status",
                        modelId), token).content("{\"status\":\"CRASHED\"}")).andExpect(status().isOk());
        assertArrayEquals(custom, fetchImage(modelId, token, "image/png"));

        mockMvc.perform(delete("/api/models/{id}/image", modelId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("DRONE"))
                .andExpect(jsonPath("$.imageUrl").value("/api/models/" + modelId + "/image"));
        byte[] droneDefault = fetchImage(modelId, token, "image/svg+xml");
        assertFalse(java.util.Arrays.equals(custom, droneDefault));
        assertFalse(java.util.Arrays.equals(helicopterDefault, droneDefault));

        updateModel(token, modelId, "Renamed again", "PLANE");
        assertArrayEquals(planeDefault, fetchImage(modelId, token, "image/svg+xml"));
        mockMvc.perform(delete("/api/models/{id}/image", modelId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void uploadAndDeleteFollowModelUpdateAuthorizationAndRetrievalFollowsModelRetrieval() throws Exception {
        String ownerToken = registerPilot();
        String otherToken = registerPilot();
        String adminToken = loginAdmin();
        long modelId = id(createModel(ownerToken, createPilot(ownerToken), "PLANE", 201));
        byte[] png = image(40, 40, "png", BufferedImage.TYPE_INT_RGB);

        mockMvc.perform(put("/api/models/{id}", modelId).header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON).content(modelBody(1L, "Hijack", "PLANE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(upload(modelId, otherToken, "a.png", "image/png", png)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/models/{id}/image", modelId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                        .file(new MockMultipartFile("file", "a.png", "image/png", png)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/models/{id}/image", modelId)).andExpect(status().isUnauthorized());

        mockMvc.perform(upload(modelId, ownerToken, "a.png", "image/png", png)).andExpect(status().isOk());
        mockMvc.perform(get("/api/models/{id}/image", modelId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mockMvc.perform(get("/api/models/{id}/image", modelId)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/models/{id}", modelId)).andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/models/{id}/image", modelId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(upload(modelId, adminToken, "b.png", "image/png", png)).andExpect(status().isOk());
        mockMvc.perform(delete("/api/models/{id}/image", modelId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(upload(modelId, ownerToken, "c.png", "image/png", png)).andExpect(status().isOk());
        mockMvc.perform(delete("/api/models/{id}/image", modelId).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        mockMvc.perform(upload(999_999L, ownerToken, "a.png", "image/png", png)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/models/{id}/image", 999_999L).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/models/{id}/image", 999_999L).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());
    }

    private void assertRejected(long modelId, String token, String filename, String contentType, byte[] bytes)
            throws Exception {
        mockMvc.perform(upload(modelId, token, filename, contentType, bytes))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.fieldErrors").isMap());
    }

    private BufferedImage uploadAndRead(long modelId, String token, int width, int height, String format)
            throws Exception {
        int type = width * height > 4_000_000 ? BufferedImage.TYPE_BYTE_GRAY : BufferedImage.TYPE_INT_RGB;
        mockMvc.perform(upload(modelId, token, "source." + format, "image/" + format, image(width, height, format, type)))
                .andExpect(status().isOk());
        byte[] stored = fetchImage(modelId, token, "image/png");
        assertTrue(isPng(stored));
        return decode(stored);
    }

    private ResultActions updateModel(String token, long modelId, String name, String type)
            throws Exception {
        return mockMvc.perform(json(put("/api/models/{id}", modelId), token).content(modelUpdateBody(name, type)))
                .andExpect(status().isOk());
    }

    private byte[] fetchImage(long modelId, String token, String expectedType) throws Exception {
        return mockMvc.perform(get("/api/models/{id}/image", modelId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(expectedType))
                .andReturn().getResponse().getContentAsByteArray();
    }

    private RequestBuilder upload(long modelId, String token, String filename, String contentType,
            byte[] bytes) {
        return multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                .file(new MockMultipartFile("file", filename, contentType, bytes))
                .header("Authorization", "Bearer " + token);
    }

    private static byte[] image(int width, int height, String format, int imageType) throws IOException {
        BufferedImage image = new BufferedImage(width, height, imageType);
        for (int x = 0; x < width; x += 7) {
            for (int y = 0; y < height; y += 7) {
                image.setRGB(x, y, 0x336699 + x * 31 + y);
            }
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        BufferedImage writable = image;
        if ("jpeg".equals(format) && image.getColorModel().hasAlpha()) {
            writable = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            writable.getGraphics().drawImage(image, 0, 0, null);
        }
        assertTrue(ImageIO.write(writable, format, output));
        return output.toByteArray();
    }

    private static BufferedImage decode(byte[] bytes) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        assertNotNull(image);
        return image;
    }

    private static boolean isPng(byte[] bytes) {
        return bytes.length > 8 && bytes[0] == (byte) 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
    }

    private String createModel(String token, long pilotId, String type, int expectedStatus) throws Exception {
        return mockMvc.perform(json(post("/api/models"), token).content(modelBody(pilotId, "Model " + type, type)))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
    }

    private static String modelBody(long pilotId, String name, String type) {
        return """
                {"pilotId":%d,"name":"%s","buildDate":"2024-01-01","status":"READY","type":"%s"}
                """.formatted(pilotId, name, type);
    }

    private static String modelUpdateBody(String name, String type) {
        return """
                {"name":"%s","buildDate":"2024-01-01","status":"READY","type":"%s"}
                """.formatted(name, type);
    }

    private long createPilot(String token) throws Exception {
        String pilotJson = mockMvc.perform(json(post("/api/pilots"), token).content("""
                        {"name":"Image Pilot","description":"","registration":null}
                        """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return id(pilotJson);
    }

    private String registerPilot() throws Exception {
        String username = "pilot" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + username + "\",\"username\":\"" + username
                                + "\",\"email\":\"synthetic-" + username + "@example.org\",\"password\":\"PilotPassword123!\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private String loginAdmin() throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"test-admin","password":"StrongTestPassword123!"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private long id(String json) {
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }
}
