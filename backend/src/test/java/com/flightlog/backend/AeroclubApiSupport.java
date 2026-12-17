package com.flightlog.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Public-API helpers shared by the Aeroclub Merge tests. All data is synthetic. */
final class AeroclubApiSupport {
    static final ObjectMapper MAPPER = JsonMapper.builder().build();
    static final List<String> COLLECTIONS = List.of("users", "pilots", "models", "batteries", "airfields",
            "flights", "charges", "maintenanceEntries", "modelImages", "comments", "auditEntries",
            "historicalTargets");

    private final MockMvc mockMvc;
    private final String password;

    AeroclubApiSupport(MockMvc mockMvc, String password) {
        this.mockMvc = mockMvc;
        this.password = password;
    }

    String login(String username) throws Exception {
        String request = MAPPER.writeValueAsString(Map.of("username", username, "password", password));
        return MAPPER.readTree(mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(request)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("token").asText();
    }

    static String bearer(String token) {
        return "Bearer " + token;
    }

    String exportRaw(String token) throws Exception {
        return mockMvc.perform(get("/api/data-transfers/backup")
                .header(HttpHeaders.AUTHORIZATION, bearer(token)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    JsonNode exportJson(String token) throws Exception {
        return MAPPER.readTree(exportRaw(token));
    }

    JsonNode json(ResultActions actions) throws Exception {
        return MAPPER.readTree(actions.andReturn().getResponse().getContentAsString());
    }

    ResultActions preview(String content, String token, String mode) throws Exception {
        return mockMvc.perform(multipart("/api/data-transfers/backup/preview").file(file(content))
                .param("mode", mode).header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    ResultActions importFile(String content, String token, String previewToken, String mode) throws Exception {
        return importFile(content, token, previewToken, mode, false);
    }

    ResultActions importFile(String content, String token, String previewToken, String mode, boolean confirm)
            throws Exception {
        return mockMvc.perform(multipart("/api/data-transfers/backup/import").file(file(content))
                .param("mode", mode).param("previewToken", previewToken)
                .param("confirmReplace", Boolean.toString(confirm))
                .header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private static MockMultipartFile file(String content) {
        return new MockMultipartFile("file", "airfields.json", MediaType.APPLICATION_JSON_VALUE,
                content.getBytes(StandardCharsets.UTF_8));
    }

    static ObjectNode airfieldRecord(String key, String name, double latitude, double longitude) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("key", key);
        node.put("name", name);
        node.put("latitude", latitude);
        node.put("longitude", longitude);
        return node;
    }

    static ObjectNode aeroclub(String clubId, String name, double latitude, double longitude, String website) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("clubId", clubId);
        node.putNull("vereinsnummer");
        node.putNull("zvr");
        node.putNull("odaLink");
        if (website == null) {
            node.putNull("homepage");
        } else {
            node.put("homepage", website);
        }
        ObjectNode baseline = node.putObject("baseline");
        baseline.put("name", name);
        baseline.put("latitude", latitude);
        baseline.put("longitude", longitude);
        if (website == null) {
            baseline.putNull("websiteUrl");
        } else {
            baseline.put("websiteUrl", website);
        }
        return node;
    }

    static JsonNode airfieldIn(JsonNode document, String key) {
        JsonNode found = findOrNull(document, key);
        if (found == null) {
            throw new AssertionError("missing airfield " + key);
        }
        return found;
    }

    static JsonNode findOrNull(JsonNode document, String key) {
        for (JsonNode candidate : document.path("airfields")) {
            if (key.equals(candidate.path("key").asText())) {
                return candidate;
            }
        }
        return null;
    }

    /** Builds a Merge file the way the CLI does: the exported state of every selected airfield. */
    static String mergeFile(JsonNode exported, List<ObjectNode> records) throws Exception {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("formatVersion", 1);
        for (String collection : COLLECTIONS) {
            root.putArray(collection);
        }
        root.putArray("pilotImages");
        ArrayNode selected = root.putArray("airfields");
        ObjectNode precondition = root.putObject("airfieldMergePrecondition");
        ArrayNode expectations = precondition.putArray("airfields");
        ArrayNode links = precondition.putArray("sourceLinks");
        for (ObjectNode record : records) {
            selected.add(record);
            ObjectNode expectation = expectations.addObject();
            expectation.put("key", record.path("key").asText());
            JsonNode current = findOrNull(exported, record.path("key").asText());
            expectation.put("exists", current != null);
            if (current == null) {
                expectation.putNull("state");
            } else {
                expectation.set("state", current);
            }
            if (record.path("aeroclub").isObject()) {
                ObjectNode link = links.addObject();
                String clubId = record.at("/aeroclub/clubId").asText();
                link.put("clubId", clubId);
                String holder = null;
                for (JsonNode candidate : exported.path("airfields")) {
                    if (clubId.equals(candidate.at("/aeroclub/clubId").asText())) {
                        holder = candidate.path("key").asText();
                    }
                }
                if (holder == null) {
                    link.putNull("airfieldKey");
                } else {
                    link.put("airfieldKey", holder);
                }
            }
        }
        return MAPPER.writeValueAsString(root);
    }
}
