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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=attachment-admin",
        "flightlog.bootstrap-admin.password=StrongAttachmentPassword123!",
        "spring.datasource.url=jdbc:h2:mem:attachment-api;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class AttachmentApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10,
            'J', 'F', 'I', 'F', 0x00, 0x01};
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01};
    private static final byte[] MP4 = {0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
    private static final byte[] WEBM = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 0x01, 0x02, 0x03};
    private static final byte[] TELEMETRY = "timestamp,altitude\n2026-01-01T10:00:00Z,120\n"
            .getBytes(StandardCharsets.UTF_8);
    private static final Set<String> RESPONSE_PROPERTIES = Set.of("id", "kind", "filename", "contentType",
            "sizeBytes", "contentUrl");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void uploadListDownloadDeleteAllKindsWithMetadataHeadersAndAudit() throws Exception {
        String admin = login("attachment-admin", "StrongAttachmentPassword123!");
        Registered manager = registerUser("manager");
        long pilotId = createPilot(manager.token(), "Attachment pilot " + UUID.randomUUID());
        long modelId = createModel(admin, pilotId, "Attachment model");
        long airfieldId = createAirfield(admin, "Attachment field", null, null);
        long flightId = createFlight(admin, pilotId, modelId, airfieldId, "2040-01-01T10:00:00Z",
                "Attachment flight");
        long maintenanceId = createMaintenance(admin, modelId, "2026-01-15");

        JsonNode photo = upload(admin, "flights", flightId, "PHOTO", "  sunset.JPG  ", "Image/JPEG; charset=binary",
                JPEG, 201);
        assertEquals(RESPONSE_PROPERTIES, propertyNames(photo));
        assertEquals("PHOTO", photo.path("kind").asText());
        assertEquals("sunset.JPG", photo.path("filename").asText());
        assertEquals("image/jpeg", photo.path("contentType").asText());
        assertEquals(JPEG.length, photo.path("sizeBytes").asLong());
        assertEquals("/api/flights/" + flightId + "/attachments/" + photo.path("id").asLong(),
                photo.path("contentUrl").asText());
        assertAudit("FLIGHT", flightId, "ATTACHMENT_UPLOADED", "Attachment uploaded: sunset.JPG",
                "attachment-admin");

        JsonNode video = upload(admin, "flights", flightId, "VIDEO", "clip.mp4", "video/mp4", MP4, 201);
        JsonNode webm = upload(admin, "maintenance", maintenanceId, "VIDEO", "clip.webm", "video/webm", WEBM, 201);
        JsonNode telemetry = upload(admin, "flights", flightId, "TELEMETRY", "telemetry.csv",
                "text/csv; charset=UTF-8", TELEMETRY, 201);
        JsonNode nonAscii = upload(admin, "flights", flightId, "PHOTO", "fotó-ü.png", "image/png", PNG, 201);
        JsonNode maintenanceTelemetry = upload(admin, "maintenance", maintenanceId, "TELEMETRY",
                "maintenance.log", "text/plain", TELEMETRY, 201);
        assertEquals("/api/maintenance/" + maintenanceId + "/attachments/" + maintenanceTelemetry.path("id").asLong(),
                maintenanceTelemetry.path("contentUrl").asText());

        JsonNode listed = list(admin, "flights", flightId, 0, 20);
        assertEquals(4, listed.path("totalElements").asInt());
        assertEquals(1, listed.path("totalPages").asInt());
        List<Long> listedIds = new ArrayList<>();
        for (JsonNode row : listed.path("content")) {
            assertEquals(RESPONSE_PROPERTIES, propertyNames(row));
            assertFalse(row.has("content"));
            listedIds.add(row.path("id").asLong());
        }
        assertEquals(listedIds.stream().sorted().toList(), listedIds, "attachments are ordered by id ascending");
        assertEquals(List.of(photo.path("id").asLong(), video.path("id").asLong(),
                telemetry.path("id").asLong(), nonAscii.path("id").asLong()), listedIds);

        assertDownload(admin, "flights", flightId, photo.path("id").asLong(), "image/jpeg", JPEG,
                "inline", "sunset.JPG");
        assertDownload(admin, "flights", flightId, video.path("id").asLong(), "video/mp4", MP4,
                "inline", "clip.mp4");
        assertDownload(admin, "flights", flightId, telemetry.path("id").asLong(), "text/csv", TELEMETRY,
                "attachment", "telemetry.csv");
        MvcResult nonAsciiDownload = mockMvc.perform(authenticated(get(
                        "/api/{entityType}/{entityId}/attachments/{id}", "flights", flightId,
                        nonAscii.path("id").asLong()), admin))
                .andExpect(status().isOk()).andReturn();
        assertArrayEquals(PNG, nonAsciiDownload.getResponse().getContentAsByteArray());
        String nonAsciiDisposition = nonAsciiDownload.getResponse().getHeader("Content-Disposition");
        assertTrue(nonAsciiDisposition.startsWith("inline; filename=\"fot_-_.png\""), nonAsciiDisposition);
        assertTrue(nonAsciiDisposition.contains("filename*=UTF-8''fot%C3%B3-%C3%BC.png"), nonAsciiDisposition);
        assertDownload(admin, "maintenance", maintenanceId, webm.path("id").asLong(), "video/webm", WEBM,
                "inline", "clip.webm");
        assertDownload(admin, "maintenance", maintenanceId, maintenanceTelemetry.path("id").asLong(), "text/plain",
                TELEMETRY, "attachment", "maintenance.log");

        JsonNode pilotUpload = upload(manager.token(), "flights", flightId, "TELEMETRY", "pilot-note.txt",
                "text/plain", TELEMETRY, 201);
        assertAudit("FLIGHT", flightId, "ATTACHMENT_UPLOADED", "Attachment uploaded: pilot-note.txt",
                manager.username());
        long uploadsBefore = auditCount("FLIGHT", flightId, "ATTACHMENT_UPLOADED");
        long removalsBefore = auditCount("FLIGHT", flightId, "ATTACHMENT_REMOVED");
        long rowsBefore = attachmentCount();
        mockMvc.perform(authenticated(delete("/api/{entityType}/{entityId}/attachments/{id}", "flights",
                        flightId, pilotUpload.path("id").asLong()), manager.token()))
                .andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from attachments where id = ?", pilotUpload.path("id").asLong()));
        assertEquals(uploadsBefore, auditCount("FLIGHT", flightId, "ATTACHMENT_UPLOADED"));
        assertEquals(removalsBefore + 1, auditCount("FLIGHT", flightId, "ATTACHMENT_REMOVED"));
        assertAudit("FLIGHT", flightId, "ATTACHMENT_REMOVED", "Attachment removed: pilot-note.txt",
                manager.username());
        assertEquals(rowsBefore - 1, attachmentCount());
        assertEquals(1, count("select count(*) from attachments where id = ?", telemetry.path("id").asLong()));

        JsonNode maintenancePilotUpload = upload(manager.token(), "maintenance", maintenanceId, "TELEMETRY",
                "pilot-maintenance.txt", "text/plain", TELEMETRY, 201);
        assertNotNull(maintenancePilotUpload.path("contentUrl").asText());
        mockMvc.perform(authenticated(delete("/api/{entityType}/{entityId}/attachments/{id}", "maintenance",
                        maintenanceId, maintenancePilotUpload.path("id").asLong()), manager.token()))
                .andExpect(status().isNoContent());
        assertAudit("MAINTENANCE", maintenanceId, "ATTACHMENT_REMOVED",
                "Attachment removed: pilot-maintenance.txt", manager.username());
    }

    @Test
    void listPaginationCoversAllPagesAndOrdering() throws Exception {
        String admin = login("attachment-admin", "StrongAttachmentPassword123!");
        long pilotId = createPilot(admin, "Paging pilot " + UUID.randomUUID());
        long modelId = createModel(admin, pilotId, "Paging model");
        long airfieldId = createAirfield(admin, "Paging field", null, null);
        long flightId = createFlight(admin, pilotId, modelId, airfieldId, "2040-02-01T10:00:00Z", "Paging flight");
        List<Long> createdIds = new ArrayList<>();
        for (int index = 0; index < 25; index++) {
            JsonNode created = upload(admin, "flights", flightId, "TELEMETRY", "page-" + index + ".txt",
                    "text/plain", ("item " + index).getBytes(StandardCharsets.UTF_8), 201);
            createdIds.add(created.path("id").asLong());
        }
        List<Long> listedIds = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            JsonNode listed = list(admin, "flights", flightId, page, 10);
            assertEquals(25, listed.path("totalElements").asInt());
            assertEquals(3, listed.path("totalPages").asInt());
            assertEquals(page, listed.path("page").asInt());
            assertEquals(10, listed.path("size").asInt());
            int expectedSize = page < 2 ? 10 : 5;
            assertEquals(expectedSize, listed.path("content").size());
            for (JsonNode row : listed.path("content")) {
                listedIds.add(row.path("id").asLong());
            }
        }
        assertEquals(createdIds, listedIds, "all pages preserve id-ascending order and cover every attachment");
    }

    @Test
    void allRolesCanListAndDownloadReadableFlightAndMaintenanceTargetsIncludingHiddenAirfield()
            throws Exception {
        String admin = login("attachment-admin", "StrongAttachmentPassword123!");
        Registered manager = registerUser("read-manager");
        Registered viewerRegistration = registerUser("read-viewer");
        mockMvc.perform(authenticatedJson(patch("/api/users/{id}/role", viewerRegistration.userId()), admin)
                        .content(json(Map.of("role", "VIEWER"))))
                .andExpect(status().isOk());
        String viewer = login(viewerRegistration.username(), "PilotPassword123!");
        long pilotId = createPilot(manager.token(), "Readable pilot " + UUID.randomUUID());
        long modelId = createModel(admin, pilotId, "Readable model");
        long hiddenAirfieldId = createAirfield(admin, "Hidden attachment field", pilotId, "PRIVATE");
        long hiddenFlightId = createFlight(manager.token(), pilotId, modelId, hiddenAirfieldId,
                "2040-03-01T10:00:00Z", "Hidden airfield attachment flight");
        long modelMaintenanceId = createMaintenance(manager.token(), modelId, "2026-02-01");
        JsonNode flightAttachment = upload(admin, "flights", hiddenFlightId, "TELEMETRY", "hidden.txt",
                "text/plain", TELEMETRY, 201);
        JsonNode maintenanceAttachment = upload(admin, "maintenance", modelMaintenanceId, "TELEMETRY",
                "maintenance.txt", "text/plain", TELEMETRY, 201);

        for (String token : List.of(admin, manager.token(), viewer)) {
            assertEquals(1, list(token, "flights", hiddenFlightId, 0, 20).path("totalElements").asInt());
            assertEquals(1, list(token, "maintenance", modelMaintenanceId, 0, 20).path("totalElements").asInt());
            assertDownload(token, "flights", hiddenFlightId, flightAttachment.path("id").asLong(),
                    "text/plain", TELEMETRY, "attachment", "hidden.txt");
            assertDownload(token, "maintenance", modelMaintenanceId, maintenanceAttachment.path("id").asLong(),
                    "text/plain", TELEMETRY, "attachment", "maintenance.txt");
        }
    }

    @Test
    void authorizationNotFoundAndUnauthenticatedResponses() throws Exception {
        String admin = login("attachment-admin", "StrongAttachmentPassword123!");
        Registered manager = registerUser("auth-manager");
        Registered unmanaged = registerUser("auth-unmanaged");
        Registered viewerRegistration = registerUser("auth-viewer");
        mockMvc.perform(authenticatedJson(patch("/api/users/{id}/role", viewerRegistration.userId()), admin)
                        .content(json(Map.of("role", "VIEWER"))))
                .andExpect(status().isOk());
        String viewer = login(viewerRegistration.username(), "PilotPassword123!");
        long pilotId = createPilot(manager.token(), "Auth pilot " + UUID.randomUUID());
        long modelId = createModel(admin, pilotId, "Auth model");
        long airfieldId = createAirfield(admin, "Auth field", null, null);
        long flightId = createFlight(manager.token(), pilotId, modelId, airfieldId, "2040-04-01T10:00:00Z",
                "Auth flight");
        long otherFlightId = createFlight(manager.token(), pilotId, modelId, airfieldId, "2040-04-02T10:00:00Z",
                "Other auth flight");
        long maintenanceId = createMaintenance(manager.token(), modelId, "2026-03-01");
        JsonNode attachment = upload(admin, "flights", flightId, "TELEMETRY", "auth.txt", "text/plain",
                TELEMETRY, 201);
        long attachmentId = attachment.path("id").asLong();

        for (String token : List.of(viewer, unmanaged.token())) {
            assertStandardError(mockMvc.perform(authenticated(multipartUpload("flights", flightId, "TELEMETRY",
                    "denied.txt", "text/plain", TELEMETRY), token)), 403);
            assertStandardError(mockMvc.perform(authenticated(delete(
                    "/api/{entityType}/{entityId}/attachments/{id}", "flights", flightId, attachmentId), token)), 403);
            assertStandardError(mockMvc.perform(authenticated(multipartUpload("maintenance", maintenanceId,
                    "TELEMETRY", "denied.txt", "text/plain", TELEMETRY), token)), 403);
            assertStandardError(mockMvc.perform(authenticated(delete(
                    "/api/{entityType}/{entityId}/attachments/{id}", "maintenance", maintenanceId, attachmentId),
                    token)), 403);
        }
        assertEquals(1, count("select count(*) from attachments where target_type = 'FLIGHT' and target_id = ?",
                flightId));

        assertStandardError(mockMvc.perform(authenticated(get("/api/flights/{id}/attachments", Long.MAX_VALUE),
                admin)), 404);
        assertStandardError(mockMvc.perform(authenticated(multipartUpload("flights", Long.MAX_VALUE, "TELEMETRY",
                "missing.txt", "text/plain", TELEMETRY), admin)), 404);
        assertStandardError(mockMvc.perform(authenticated(get(
                "/api/{entityType}/{entityId}/attachments/{id}", "flights", Long.MAX_VALUE, attachmentId), admin)), 404);
        assertStandardError(mockMvc.perform(authenticated(delete(
                "/api/{entityType}/{entityId}/attachments/{id}", "maintenance", maintenanceId, attachmentId), admin)), 404);
        assertStandardError(mockMvc.perform(authenticated(get(
                "/api/{entityType}/{entityId}/attachments/{id}", "flights", otherFlightId, attachmentId), admin)), 404);
        assertStandardError(mockMvc.perform(authenticated(delete(
                "/api/{entityType}/{entityId}/attachments/{id}", "flights", otherFlightId, attachmentId), admin)), 404);
        assertStandardError(mockMvc.perform(authenticated(delete(
                "/api/{entityType}/{entityId}/attachments/{id}", "flights", Long.MAX_VALUE, attachmentId), admin)), 404);
        assertStandardError(mockMvc.perform(authenticated(get(
                "/api/{entityType}/{entityId}/attachments/{id}", "flights", flightId, Long.MAX_VALUE), admin)), 404);
        assertStandardError(mockMvc.perform(authenticated(delete(
                "/api/{entityType}/{entityId}/attachments/{id}", "flights", flightId, Long.MAX_VALUE), admin)), 404);

        for (String invalidType : List.of("pilots", "models", "airfields", "batteries", "invalid")) {
            assertStandardError(mockMvc.perform(authenticated(get(
                    "/api/{entityType}/{entityId}/attachments", invalidType, flightId), admin)), 400);
            assertStandardError(mockMvc.perform(authenticated(multipartUpload(invalidType, flightId, "TELEMETRY",
                    "invalid.txt", "text/plain", TELEMETRY), admin)), 400);
            assertStandardError(mockMvc.perform(authenticated(get(
                    "/api/{entityType}/{entityId}/attachments/{id}", invalidType, flightId, attachmentId), admin)), 400);
            assertStandardError(mockMvc.perform(authenticated(delete(
                    "/api/{entityType}/{entityId}/attachments/{id}", invalidType, flightId, attachmentId), admin)), 400);
        }

        mockMvc.perform(get("/api/flights/{id}/attachments", flightId)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/{entityType}/{entityId}/attachments/{id}", "flights", flightId, attachmentId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(multipartUpload("flights", flightId, "TELEMETRY", "anon.txt", "text/plain", TELEMETRY))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/{entityType}/{entityId}/attachments/{id}", "flights", flightId, attachmentId))
                .andExpect(status().isUnauthorized());

        assertEquals(1, list(admin, "FLIGHTS", flightId, 0, 20).path("totalElements").asInt());
        assertEquals(0, list(admin, "Maintenance", maintenanceId, 0, 20).path("totalElements").asInt());
    }

    @Test
    void validationRejectionsLeaveRowsAndAuditEntriesUnchanged() throws Exception {
        String admin = login("attachment-admin", "StrongAttachmentPassword123!");
        long pilotId = createPilot(admin, "Validation pilot " + UUID.randomUUID());
        long modelId = createModel(admin, pilotId, "Validation model");
        long airfieldId = createAirfield(admin, "Validation field", null, null);
        long flightId = createFlight(admin, pilotId, modelId, airfieldId, "2040-05-01T10:00:00Z",
                "Validation flight");
        long rowsBefore = attachmentCount();
        long auditsBefore = totalAuditCount();

        assertStandardError(mockMvc.perform(authenticated(multipart("/api/{entityType}/{entityId}/attachments",
                        "flights", flightId).param("kind", "TELEMETRY"), admin)), 400);
        assertStandardError(mockMvc.perform(authenticated(multipartUpload("flights", flightId, null,
                "missing-kind.txt", "text/plain", TELEMETRY), admin)), 400);
        assertStandardError(mockMvc.perform(authenticated(multipartUpload("flights", flightId, "DOCUMENT",
                "invalid-kind.txt", "text/plain", TELEMETRY), admin)), 400);
        assertStandardError(mockMvc.perform(authenticated(multipartUpload("flights", flightId, "TELEMETRY",
                "empty.txt", "text/plain", new byte[0]), admin)), 400);
        assertStandardError(mockMvc.perform(authenticated(multipartUpload("flights", flightId, "TELEMETRY",
                "bad/name.txt", "text/plain", TELEMETRY), admin)), 400);
        assertStandardError(mockMvc.perform(authenticated(multipartUpload("flights", flightId, "TELEMETRY",
                "bad\u0000name.txt", "text/plain", TELEMETRY), admin)), 400);
        assertStandardError(mockMvc.perform(authenticated(multipartUpload("flights", flightId, "PHOTO",
                "photo.gif", "image/gif", PNG), admin)), 400);
        assertStandardError(mockMvc.perform(authenticated(multipartUpload("flights", flightId, "PHOTO",
                "photo.png", "image/png", JPEG), admin)), 400);
        assertStandardError(mockMvc.perform(authenticated(multipartUpload("flights", flightId, "VIDEO",
                "video.mp4", "video/mp4", WEBM), admin)), 400);
        assertStandardError(mockMvc.perform(authenticated(multipartUpload("flights", flightId, "TELEMETRY",
                "telemetry.png", "image/png", TELEMETRY), admin)), 400);
        byte[] oversize = new byte[(int) (64L * 1024L * 1024L) + 1];
        assertStandardError(mockMvc.perform(authenticated(multipartUpload("flights", flightId, "TELEMETRY",
                "oversize.txt", "text/plain", oversize), admin)), 400);

        assertEquals(rowsBefore, attachmentCount(), "rejected uploads add no attachment row");
        assertEquals(auditsBefore, totalAuditCount(), "rejected uploads add no audit entry");
    }

    private JsonNode upload(String token, String entityType, long entityId, String kind, String filename,
            String contentType, byte[] content, int expectedStatus) throws Exception {
        MvcResult result = mockMvc.perform(authenticated(
                        multipartUpload(entityType, entityId, kind, filename, contentType, content), token))
                .andExpect(status().is(expectedStatus)).andReturn();
        return MAPPER.readTree(result.getResponse().getContentAsByteArray());
    }

    private MockMultipartHttpServletRequestBuilder multipartUpload(String entityType, long entityId, String kind,
            String filename, String contentType, byte[] content) {
        MockMultipartHttpServletRequestBuilder builder = multipart("/api/{entityType}/{entityId}/attachments",
                entityType, entityId);
        if (kind != null) {
            builder.param("kind", kind);
        }
        builder.file(new MockMultipartFile("file", filename, contentType, content));
        return builder;
    }

    private JsonNode list(String token, String entityType, long entityId, int page, int size) throws Exception {
        String response = mockMvc.perform(authenticated(get("/api/{entityType}/{entityId}/attachments",
                        entityType, entityId).param("page", "" + page).param("size", "" + size), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response);
    }

    private void assertDownload(String token, String entityType, long entityId, long attachmentId,
            String expectedType, byte[] expectedBytes, String expectedDisposition, String expectedFilename)
            throws Exception {
        MvcResult result = mockMvc.perform(authenticated(get("/api/{entityType}/{entityId}/attachments/{id}",
                        entityType, entityId, attachmentId), token))
                .andExpect(status().isOk()).andReturn();
        assertEquals(expectedType, result.getResponse().getContentType());
        assertEquals(String.valueOf(expectedBytes.length), result.getResponse().getHeader("Content-Length"));
        assertEquals("no-store", result.getResponse().getHeader("Cache-Control"));
        assertEquals("nosniff", result.getResponse().getHeader("X-Content-Type-Options"));
        String disposition = result.getResponse().getHeader("Content-Disposition");
        assertNotNull(disposition);
        assertTrue(disposition.startsWith(expectedDisposition + "; filename=\"" + expectedFilename + "\""),
                disposition);
        assertArrayEquals(expectedBytes, result.getResponse().getContentAsByteArray());
    }

    private Set<String> propertyNames(JsonNode node) {
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private void assertAudit(String entityType, long entityId, String action, String summary, String actor) {
        assertEquals(1, count("select count(*) from audit_entries where entity_type = ? and entity_id = ? "
                + "and action = ? and summary = ? and actor_username = ?", entityType, entityId, action, summary,
                actor));
    }

    private void assertStandardError(org.springframework.test.web.servlet.ResultActions result, int status)
            throws Exception {
        MvcResult response = result.andExpect(status().is(status)).andReturn();
        JsonNode body = MAPPER.readTree(response.getResponse().getContentAsByteArray());
        assertEquals(status, body.path("status").asInt());
        assertTrue(body.path("timestamp").isTextual());
        assertTrue(body.path("error").isTextual());
        assertTrue(body.path("message").isTextual() && !body.path("message").asText().isBlank());
        assertTrue(body.path("fieldErrors").isObject());
    }

    private long createPilot(String token, String name) throws Exception {
        String response = mockMvc.perform(authenticatedJson(post("/api/pilots"), token)
                        .content(json(Map.of("name", name))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createModel(String token, long pilotId, String name) throws Exception {
        String response = mockMvc.perform(authenticatedJson(post("/api/models"), token)
                        .content(json(Map.of("pilotId", pilotId, "name", name, "status", "READY", "type", "PLANE"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createAirfield(String token, String name, Long ownerPilotId, String visibility) throws Exception {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("name", name);
        body.put("latitude", 0);
        body.put("longitude", 0);
        if (ownerPilotId != null) {
            body.put("ownerPilotId", ownerPilotId);
        }
        if (visibility != null) {
            body.put("visibility", visibility);
        }
        String response = mockMvc.perform(authenticatedJson(post("/api/airfields"), token).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createFlight(String token, long pilotId, long modelId, long airfieldId, String takeoffAt,
            String event) throws Exception {
        String response = mockMvc.perform(authenticatedJson(post("/api/flights"), token)
                        .content(json(Map.of("pilotId", pilotId, "airfieldId", airfieldId, "modelId", modelId,
                                "batteryIds", List.of(), "takeoffAt", takeoffAt, "durationSeconds", 300,
                                "event", event))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createMaintenance(String token, long modelId, String date) throws Exception {
        String response = mockMvc.perform(authenticatedJson(post("/api/models/{id}/maintenance", modelId), token)
                        .content(json(Map.of("date", date, "testEntry", false))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private Registered registerUser(String label) throws Exception {
        String username = label + "-" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", username, "username", username, "email",
                                username + "@example.org", "password", "PilotPassword123!"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long userId = ((Number) JsonPath.read(response, "$.userId")).longValue();
        String token = login(username, "PilotPassword123!");
        return new Registered(username, userId, token);
    }

    private String login(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", bearer(token));
    }

    private MockMultipartHttpServletRequestBuilder authenticated(MockMultipartHttpServletRequestBuilder request,
            String token) {
        return request.header("Authorization", bearer(token));
    }

    private MockHttpServletRequestBuilder authenticatedJson(MockHttpServletRequestBuilder request, String token) {
        return authenticated(request, token).contentType(MediaType.APPLICATION_JSON);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String json(Map<String, Object> body) {
        return com.jayway.jsonpath.Configuration.defaultConfiguration().jsonProvider().toJson(body);
    }

    private long attachmentCount() {
        return count("select count(*) from attachments");
    }

    private long totalAuditCount() {
        return count("select count(*) from audit_entries");
    }

    private long auditCount(String entityType, long entityId, String action) {
        return count("select count(*) from audit_entries where entity_type = ? and entity_id = ? and action = ?",
                entityType, entityId, action);
    }

    private long count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Long.class, args);
    }

    private record Registered(String username, long userId, String token) {
    }
}
