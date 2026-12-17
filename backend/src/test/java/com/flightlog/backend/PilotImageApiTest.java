package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.flightlog.backend.audit.AuditEntry;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.model.ModelImageProcessor;
import com.jayway.jsonpath.JsonPath;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-pilot-images;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class PilotImageApiTest {
    private static final byte[] PLACEHOLDER = placeholderBytes();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuditEntryRepository audits;

    @Autowired
    private ModelImageProcessor imageProcessor;

    @Test
    void everyPilotResponseExposesImageUrlAndUnmodifiedPilotsShareThePlaceholder() throws Exception {
        String admin = loginAdmin();
        TestUser owner = registerUser("owner");
        TestUser manager = registerUser("manager");
        TestUser viewerRegistration = registerUser("viewer");
        String viewer = setRoleAndLogin(admin, viewerRegistration, "VIEWER");

        String created = mockMvc.perform(json(post("/api/pilots"), owner.token())
                        .content("""
                                {"name":"Pilot image owner","description":"Synthetic owner","registration":null}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long pilotId = id(created);
        assertImageUrl(created, pilotId);
        long secondPilotId = id(createPilot(admin, "Second placeholder pilot"));
        assertEquals(0L, jdbc.queryForObject(
                "select count(*) from pilot_images where pilot_id in (?, ?)", Long.class, pilotId, secondPilotId));

        String listed = mockMvc.perform(json(get("/api/pilots?size=100"), viewer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> rows = JsonPath.read(listed, "$.content[?(@.id in [" + pilotId + "," + secondPilotId + "])]");
        assertEquals(2, rows.size());
        for (Map<String, Object> row : rows) {
            Object imageUrl = row.get("imageUrl");
            assertTrue(imageUrl instanceof String, "Listed pilot imageUrl must be a JSON string");
            assertEquals("/api/pilots/" + row.get("id") + "/image", imageUrl);
        }
        assertImageUrl(mockMvc.perform(json(get("/api/pilots/{id}", pilotId), viewer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), pilotId);
        assertImageUrl(mockMvc.perform(json(put("/api/pilots/{id}", pilotId), owner.token())
                        .content("""
                                {"name":"Pilot image owner updated","description":"Synthetic owner","registration":null}
                                """))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), pilotId);
        assertImageUrl(mockMvc.perform(json(post("/api/pilots/{id}/managers", pilotId), admin)
                        .content("{\"userId\":" + manager.userId() + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), pilotId);
        assertImageUrl(mockMvc.perform(json(delete("/api/pilots/{id}/managers/{userId}", pilotId, manager.userId()),
                        admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), pilotId);

        byte[] png = image(60, 40, "png", BufferedImage.TYPE_INT_RGB);
        assertImageUrl(mockMvc.perform(upload(pilotId, owner.token(), "owner.png", "image/png", png))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), pilotId);
        assertImageUrl(mockMvc.perform(delete("/api/pilots/{id}/image", pilotId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), pilotId);

        byte[] first = fetchImage(pilotId, viewer, "image/svg+xml");
        byte[] second = fetchImage(secondPilotId, admin, "image/svg+xml");
        assertArrayEquals(PLACEHOLDER, first);
        assertArrayEquals(PLACEHOLDER, second);
        assertEquals(0L, jdbc.queryForObject(
                "select count(*) from pilot_images where pilot_id in (?, ?)", Long.class, pilotId, secondPilotId));
    }

    @Test
    void uploadNormalizesAcceptedImagesPreservesThemAcrossUpdatesAndDeleteRestoresPlaceholder() throws Exception {
        String admin = loginAdmin();
        long pilotId = id(createPilot(admin, "Normalized pilot image"));
        long otherPilotId = id(createPilot(admin, "Other pilot image"));

        byte[] sourcePng = image(300, 200, "png", BufferedImage.TYPE_INT_ARGB);
        mockMvc.perform(upload(pilotId, admin, "pilot.png", "image/png", sourcePng))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("/api/pilots/" + pilotId + "/image"))
                .andExpect(jsonPath("$.content").doesNotExist());
        byte[] expectedPng = imageProcessor.normalize(sourcePng);
        byte[] storedPng = fetchImage(pilotId, admin, "image/png");
        assertArrayEquals(expectedPng, storedPng);
        assertTrue(isPng(storedPng));
        Long rowId = jdbc.queryForObject("select id from pilot_images where pilot_id = ?", Long.class, pilotId);
        assertNotNull(rowId);
        String transferKey = jdbc.queryForObject(
                "select transfer_key from pilot_images where id = ?", String.class, rowId);
        assertNotNull(transferKey);
        assertFalse(transferKey.isBlank());
        assertTrue(transferKey.length() <= 80);

        byte[] sourceJpeg = image(300, 200, "jpeg", BufferedImage.TYPE_INT_RGB);
        mockMvc.perform(upload(pilotId, admin, "pilot.jpg", "image/jpeg", sourceJpeg))
                .andExpect(status().isOk());
        byte[] storedJpeg = fetchImage(pilotId, admin, "image/png");
        assertArrayEquals(imageProcessor.normalize(sourceJpeg), storedJpeg);
        assertTrue(isPng(storedJpeg));

        BufferedImage wide = uploadAndRead(pilotId, admin, 2000, 1000, "png");
        assertEquals(512, wide.getWidth());
        assertEquals(256, wide.getHeight());
        BufferedImage tall = uploadAndRead(pilotId, admin, 1000, 3000, "jpeg");
        assertEquals(171, tall.getWidth());
        assertEquals(512, tall.getHeight());
        BufferedImage small = uploadAndRead(pilotId, admin, 100, 50, "png");
        assertEquals(100, small.getWidth());
        assertEquals(50, small.getHeight());
        BufferedImage exact = uploadAndRead(pilotId, admin, 512, 512, "jpeg");
        assertEquals(512, exact.getWidth());
        assertEquals(512, exact.getHeight());

        byte[] custom = fetchImage(pilotId, admin, "image/png");
        mockMvc.perform(json(put("/api/pilots/{id}", pilotId), admin)
                        .content("""
                                {"name":"Renamed image pilot","description":"Preserve image","registration":null}
                                """))
                .andExpect(status().isOk());
        assertArrayEquals(custom, fetchImage(pilotId, admin, "image/png"));

        byte[] otherImage = imageProcessor.normalize(image(80, 60, "png", BufferedImage.TYPE_INT_RGB));
        mockMvc.perform(upload(otherPilotId, admin, "other.png", "image/png",
                        image(80, 60, "png", BufferedImage.TYPE_INT_RGB)))
                .andExpect(status().isOk());
        assertArrayEquals(otherImage, fetchImage(otherPilotId, admin, "image/png"));

        mockMvc.perform(delete("/api/pilots/{id}/image", pilotId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("/api/pilots/" + pilotId + "/image"));
        assertArrayEquals(PLACEHOLDER, fetchImage(pilotId, admin, "image/svg+xml"));
        assertEquals(0L, jdbc.queryForObject(
                "select count(*) from pilot_images where pilot_id = ?", Long.class, pilotId));
        assertArrayEquals(otherImage, fetchImage(otherPilotId, admin, "image/png"));

        mockMvc.perform(delete("/api/pilots/{id}/image", pilotId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("/api/pilots/" + pilotId + "/image"));
        assertArrayEquals(PLACEHOLDER, fetchImage(pilotId, admin, "image/svg+xml"));

        List<AuditEntry> entries = audits.findAllByEntityTypeAndEntityIdAndHistoricalTargetKeyIsNull(
                EntityType.PILOT, pilotId);
        assertTrue(entries.stream().anyMatch(entry -> "PILOT_IMAGE_UPLOADED".equals(entry.getAction())
                && "test-admin".equals(entry.getActorUsername())));
        assertEquals(2, entries.stream().filter(entry -> "PILOT_IMAGE_REMOVED".equals(entry.getAction())
                && "test-admin".equals(entry.getActorUsername())).count());
    }

    @Test
    void corruptUnsupportedAndOversizedUploadsAreRejectedWithoutChangingThePilot() throws Exception {
        String admin = loginAdmin();
        long pilotId = id(createPilot(admin, "Rejected image pilot"));

        assertRejected(pilotId, admin, "notes.txt", "text/plain", "hello".getBytes());
        assertRejected(pilotId, admin, "empty.png", "image/png", new byte[0]);
        assertRejected(pilotId, admin, "fake.png", "image/png", "not an image at all".getBytes());
        assertRejected(pilotId, admin, "gif.png", "image/png", image(20, 20, "gif", BufferedImage.TYPE_INT_RGB));
        byte[] truncated = image(200, 200, "png", BufferedImage.TYPE_INT_RGB);
        assertRejected(pilotId, admin, "truncated.png", "image/png", java.util.Arrays.copyOf(truncated, 40));
        byte[] corruptJpeg = new byte[200];
        corruptJpeg[0] = (byte) 0xFF;
        corruptJpeg[1] = (byte) 0xD8;
        corruptJpeg[2] = (byte) 0xFF;
        assertRejected(pilotId, admin, "corrupt.jpg", "image/jpeg", corruptJpeg);
        assertRejected(pilotId, admin, "wide.png", "image/png",
                image(4097, 10, "png", BufferedImage.TYPE_BYTE_GRAY));
        assertRejected(pilotId, admin, "tall.png", "image/png",
                image(10, 4097, "png", BufferedImage.TYPE_BYTE_GRAY));
        assertRejected(pilotId, admin, "megapixels.png", "image/png",
                image(4000, 4001, "png", BufferedImage.TYPE_BYTE_GRAY));

        byte[] exactLimit = java.util.Arrays.copyOf(
                image(32, 32, "png", BufferedImage.TYPE_INT_RGB), 5 * 1024 * 1024);
        byte[] tooLarge = java.util.Arrays.copyOf(exactLimit, exactLimit.length + 1);
        mockMvc.perform(upload(pilotId, admin, "over-limit.png", "image/png", tooLarge))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").isString())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Image must not exceed 5 MiB"))
                .andExpect(jsonPath("$.fieldErrors").isMap());
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/pilots/{id}/image", pilotId)
                        .file(new MockMultipartFile("other", "x.png", "image/png", new byte[] {1}))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request could not be parsed"));

        assertEquals(0L, jdbc.queryForObject(
                "select count(*) from pilot_images where pilot_id = ?", Long.class, pilotId));
        assertArrayEquals(PLACEHOLDER, fetchImage(pilotId, admin, "image/svg+xml"));

        byte[] valid = image(40, 40, "png", BufferedImage.TYPE_INT_RGB);
        mockMvc.perform(upload(pilotId, admin, "valid.png", "image/png", valid)).andExpect(status().isOk());
        byte[] stored = fetchImage(pilotId, admin, "image/png");
        mockMvc.perform(upload(pilotId, admin, "still-invalid.png", "image/png", corruptJpeg))
                .andExpect(status().isBadRequest());
        assertArrayEquals(stored, fetchImage(pilotId, admin, "image/png"));
        assertEquals(1L, jdbc.queryForObject(
                "select count(*) from pilot_images where pilot_id = ?", Long.class, pilotId));
    }

    @Test
    void uploadAndDeleteFollowPilotUpdateAuthorizationAndRetrievalFollowsPilotRetrieval() throws Exception {
        String admin = loginAdmin();
        TestUser owner = registerUser("manager");
        TestUser unrelated = registerUser("unrelated");
        TestUser viewerRegistration = registerUser("viewer-auth");
        String viewer = setRoleAndLogin(admin, viewerRegistration, "VIEWER");
        long pilotId = id(createPilot(owner.token(), "Authorized image pilot"));
        byte[] png = image(40, 40, "png", BufferedImage.TYPE_INT_RGB);

        mockMvc.perform(multipart(HttpMethod.PUT, "/api/pilots/{id}/image", pilotId)
                        .file(new MockMultipartFile("file", "a.png", "image/png", png)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/pilots/{id}/image", pilotId)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/pilots/{id}/image", pilotId)).andExpect(status().isUnauthorized());

        mockMvc.perform(upload(pilotId, unrelated.token(), "a.png", "image/png", png))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/pilots/{id}/image", pilotId)
                        .header("Authorization", "Bearer " + unrelated.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(upload(pilotId, viewer, "a.png", "image/png", png)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/pilots/{id}/image", pilotId).header("Authorization", "Bearer " + viewer))
                .andExpect(status().isForbidden());
        assertArrayEquals(PLACEHOLDER, fetchImage(pilotId, viewer, "image/svg+xml"));

        mockMvc.perform(upload(pilotId, owner.token(), "owner.png", "image/png", png)).andExpect(status().isOk());
        byte[] ownerImage = fetchImage(pilotId, viewer, "image/png");
        assertArrayEquals(imageProcessor.normalize(png), ownerImage);
        assertArrayEquals(ownerImage, fetchImage(pilotId, unrelated.token(), "image/png"));
        mockMvc.perform(delete("/api/pilots/{id}/image", pilotId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk());
        assertArrayEquals(PLACEHOLDER, fetchImage(pilotId, owner.token(), "image/svg+xml"));

        mockMvc.perform(upload(pilotId, admin, "admin.png", "image/png", png)).andExpect(status().isOk());
        mockMvc.perform(delete("/api/pilots/{id}/image", pilotId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());

        mockMvc.perform(upload(999_999L, admin, "a.png", "image/png", png)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/pilots/{id}/image", 999_999L).header("Authorization", "Bearer " + admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/pilots/{id}/image", 999_999L)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(upload(999_999L, owner.token(), "a.png", "image/png", png))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/pilots/{id}/image", 999_999L).header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isNotFound());

        List<AuditEntry> entries = audits.findAllByEntityTypeAndEntityIdAndHistoricalTargetKeyIsNull(
                EntityType.PILOT, pilotId);
        assertTrue(entries.stream().anyMatch(entry -> "PILOT_IMAGE_UPLOADED".equals(entry.getAction())
                && owner.username().equals(entry.getActorUsername())));
        assertTrue(entries.stream().anyMatch(entry -> "PILOT_IMAGE_REMOVED".equals(entry.getAction())
                && owner.username().equals(entry.getActorUsername())));
        assertTrue(entries.stream().anyMatch(entry -> "PILOT_IMAGE_UPLOADED".equals(entry.getAction())
                && "test-admin".equals(entry.getActorUsername())));
        assertTrue(entries.stream().anyMatch(entry -> "PILOT_IMAGE_REMOVED".equals(entry.getAction())
                && "test-admin".equals(entry.getActorUsername())));
    }

    private void assertRejected(long pilotId, String token, String filename, String contentType, byte[] bytes)
            throws Exception {
        mockMvc.perform(upload(pilotId, token, filename, contentType, bytes))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.fieldErrors").isMap());
    }

    private BufferedImage uploadAndRead(long pilotId, String token, int width, int height, String format)
            throws Exception {
        int type = width * height > 4_000_000 ? BufferedImage.TYPE_BYTE_GRAY : BufferedImage.TYPE_INT_RGB;
        byte[] source = image(width, height, format, type);
        mockMvc.perform(upload(pilotId, token, "source." + format, "image/" + format, source))
                .andExpect(status().isOk());
        byte[] stored = fetchImage(pilotId, token, "image/png");
        assertArrayEquals(imageProcessor.normalize(source), stored);
        assertTrue(isPng(stored));
        return decode(stored);
    }

    private byte[] fetchImage(long pilotId, String token, String expectedContentType) throws Exception {
        return mockMvc.perform(get("/api/pilots/{id}/image", pilotId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(expectedContentType))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, Matchers.containsString("no-cache")))
                .andReturn().getResponse().getContentAsByteArray();
    }

    private RequestBuilder upload(long pilotId, String token, String filename, String contentType, byte[] bytes) {
        return multipart(HttpMethod.PUT, "/api/pilots/{id}/image", pilotId)
                .file(new MockMultipartFile("file", filename, contentType, bytes))
                .header("Authorization", "Bearer " + token);
    }

    private void assertImageUrl(String json, long pilotId) throws Exception {
        Object value = JsonPath.read(json, "$.imageUrl");
        assertTrue(value instanceof String, "Pilot imageUrl must be a JSON string");
        assertEquals("/api/pilots/" + pilotId + "/image", value);
        assertFalse(((String) value).isBlank());
    }

    private String createPilot(String token, String name) throws Exception {
        return mockMvc.perform(json(post("/api/pilots"), token).content("""
                        {"name":"%s","description":"","registration":null}
                        """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private TestUser registerUser(String prefix) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + username + "\",\"username\":\"" + username
                                + "\",\"email\":\"synthetic-" + username + "@example.org\","
                                + "\"password\":\"PilotPassword123!\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new TestUser(username, JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue());
    }

    private String setRoleAndLogin(String adminToken, TestUser user, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", user.userId()), adminToken)
                        .content("{\"role\":\"" + role + "\"}"))
                .andExpect(status().isOk());
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + user.username() + "\","
                                + "\"password\":\"PilotPassword123!\"}"))
                .andExpect(status().isOk())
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

    private static byte[] placeholderBytes() {
        try (InputStream input = new ClassPathResource("pilot-images/default.svg").getInputStream()) {
            return input.readAllBytes();
        } catch (IOException exception) {
            throw new IllegalStateException("Pilot placeholder image is missing", exception);
        }
    }

    private static byte[] image(int width, int height, String format, int imageType) throws IOException {
        BufferedImage image = new BufferedImage(width, height, imageType);
        if (width <= 500 && height <= 500) {
            for (int x = 0; x < width; x += 7) {
                for (int y = 0; y < height; y += 7) {
                    image.setRGB(x, y, 0x336699 + x * 31 + y);
                }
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

    private record TestUser(String username, String token, long userId) {
    }
}
