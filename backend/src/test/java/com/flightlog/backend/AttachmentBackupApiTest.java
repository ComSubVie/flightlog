package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=backup-attachment-admin",
        "flightlog.bootstrap-admin.password=StrongAttachmentBackup123!",
        "spring.datasource.url=jdbc:h2:mem:attachment-backup;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class AttachmentBackupApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<String> FLIGHT_EXPORT_HEADERS = List.of("key", "pilotKey", "airfieldKey", "modelKey",
            "batteryKeys", "takeoffAt", "durationSeconds", "takeoffLandingCount", "event", "eventIsNull",
            "batteryConnectionMode", "pilotName", "airfieldName", "modelName", "batteryNames");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void mergePreservesReplaceRemovesAndExportsTransfersExcludeAttachments() throws Exception {
        String admin = login("backup-attachment-admin", "StrongAttachmentBackup123!");
        long pilotId = create(admin, "/api/pilots", Map.of("name", "Backup attachment pilot " + UUID.randomUUID()));
        long modelId = create(admin, "/api/models", Map.of("pilotId", pilotId, "name", "Backup attachment model",
                "status", "READY", "type", "PLANE"));
        long airfieldId = create(admin, "/api/airfields", Map.of("name", "Backup attachment field",
                "latitude", 0, "longitude", 0));
        long flightId = create(admin, "/api/flights", Map.of("pilotId", pilotId, "airfieldId", airfieldId,
                "modelId", modelId, "batteryIds", List.of(), "takeoffAt", "2040-06-01T10:00:00Z",
                "durationSeconds", 300, "event", "Backup attachment flight"));
        long maintenanceId = create(admin, "/api/models/" + modelId + "/maintenance",
                Map.of("date", "2026-04-01", "testEntry", false));

        String marker = "ATTACHMENT-BINARY-MARKER-" + UUID.randomUUID();
        String filename = "backup-secret-" + UUID.randomUUID() + ".txt";
        byte[] content = (marker + "\n").getBytes(StandardCharsets.UTF_8);
        upload(admin, "flights", flightId, filename, content);
        upload(admin, "maintenance", maintenanceId, "maintenance-" + filename, content);
        assertEquals(2L, count("select count(*) from attachments"));
        List<Long> attachmentIds = jdbcTemplate.queryForList("select id from attachments order by id", Long.class);

        byte[] backupBytes = mockMvc.perform(authenticated(get("/api/data-transfers/backup"), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        JsonNode backup = MAPPER.readTree(backupBytes);
        assertFalse(backup.has("attachments"), "backup excludes the attachments collection");
        String backupText = new String(backupBytes, StandardCharsets.UTF_8);
        assertFalse(backupText.contains(marker), "backup excludes raw attachment bytes");
        assertFalse(backupText.contains(Base64.getEncoder().encodeToString(content)),
                "backup excludes encoded attachment bytes");
        assertFalse(backupText.contains("contentUrl"), "backup excludes attachment metadata");
        assertFalse(backupText.contains("sizeBytes"), "backup excludes attachment metadata");

        byte[] csv = mockMvc.perform(authenticated(get("/api/flight-transfers/export").param("format", "csv")
                        .param("pilotId", Long.toString(pilotId)), admin)
                        .header("Accept", "text/csv; charset=UTF-8"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        String csvText = new String(csv, StandardCharsets.UTF_8);
        String csvHeader = csvText.substring(0, csvText.indexOf("\r\n"));
        assertEquals(FLIGHT_EXPORT_HEADERS.stream().map(value -> "\"" + value + "\"")
                .collect(java.util.stream.Collectors.joining(",")), csvHeader);
        assertFalse(csvText.contains(filename), "flight-history CSV excludes attachment metadata");

        byte[] xlsx = mockMvc.perform(authenticated(get("/api/flight-transfers/export").param("format", "xlsx")
                        .param("pilotId", Long.toString(pilotId)), admin)
                        .header("Accept",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        Map<String, byte[]> parts = unzip(xlsx);
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document worksheet = factory.newDocumentBuilder()
                .parse(new ByteArrayInputStream(parts.get("xl/worksheets/sheet1.xml")));
        NodeList rows = worksheet.getElementsByTagNameNS("*", "row");
        assertTrue(rows.getLength() >= 1, "flight-history XLSX has a header row");
        for (int rowIndex = 0; rowIndex < rows.getLength(); rowIndex++) {
            NodeList cells = ((Element) rows.item(rowIndex)).getElementsByTagNameNS("*", "c");
            assertEquals(FLIGHT_EXPORT_HEADERS.size(), cells.getLength(),
                    "flight-history XLSX keeps the unchanged 15-column schema");
        }
        NodeList headerCells = ((Element) rows.item(0)).getElementsByTagNameNS("*", "c");
        for (int column = 0; column < FLIGHT_EXPORT_HEADERS.size(); column++) {
            NodeList text = ((Element) headerCells.item(column)).getElementsByTagNameNS("*", "t");
            assertEquals(FLIGHT_EXPORT_HEADERS.get(column), text.item(0).getTextContent(),
                    "flight-history XLSX header " + column);
        }

        String mergePreview = previewImport(admin, backupBytes, "merge").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String mergeToken = JsonPath.read(mergePreview, "$.previewToken");
        importBackup(admin, backupBytes, "merge", mergeToken, false).andExpect(status().isOk());
        assertEquals(2L, count("select count(*) from attachments"), "Merge preserves existing attachments");
        assertEquals(attachmentIds, jdbcTemplate.queryForList("select id from attachments order by id", Long.class));

        String replacePreview = previewImport(admin, backupBytes, "replace").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String replaceToken = JsonPath.read(replacePreview, "$.previewToken");
        importBackup(admin, backupBytes, "replace", replaceToken, true).andExpect(status().isOk());
        assertEquals(0L, count("select count(*) from attachments"),
                "Replace removes every attachment because backups exclude attachments");
    }

    private void upload(String token, String entityType, long entityId, String filename, byte[] content)
            throws Exception {
        mockMvc.perform(multipart("/api/{entityType}/{entityId}/attachments", entityType, entityId)
                        .param("kind", "TELEMETRY")
                        .file(new MockMultipartFile("file", filename, "text/plain", content))
                        .header("Authorization", bearer(token)))
                .andExpect(status().isCreated());
    }

    private org.springframework.test.web.servlet.ResultActions previewImport(String token, byte[] backup, String mode)
            throws Exception {
        return mockMvc.perform(multipart("/api/data-transfers/backup/preview")
                .file(new MockMultipartFile("file", "backup.json", MediaType.APPLICATION_JSON_VALUE, backup))
                .param("mode", mode)
                .header("Authorization", bearer(token)));
    }

    private org.springframework.test.web.servlet.ResultActions importBackup(String token, byte[] backup, String mode,
            String previewToken, boolean confirmReplace) throws Exception {
        var request = multipart("/api/data-transfers/backup/import")
                .file(new MockMultipartFile("file", "backup.json", MediaType.APPLICATION_JSON_VALUE, backup))
                .param("mode", mode).param("previewToken", previewToken)
                .header("Authorization", bearer(token));
        if (confirmReplace) {
            request.param("confirmReplace", "true");
        }
        return mockMvc.perform(request);
    }

    private Map<String, byte[]> unzip(byte[] archive) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries.put(entry.getName(), zip.readAllBytes());
            }
        }
        return entries;
    }

    private long create(String token, String path, Map<String, ?> body) throws Exception {
        String response = mockMvc.perform(authenticatedJson(post(path), token).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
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

    private MockHttpServletRequestBuilder authenticatedJson(MockHttpServletRequestBuilder request, String token) {
        return authenticated(request, token).contentType(MediaType.APPLICATION_JSON);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String json(Map<String, ?> body) {
        return com.jayway.jsonpath.Configuration.defaultConfiguration().jsonProvider().toJson(body);
    }

    private long count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Long.class, args);
    }
}
