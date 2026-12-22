package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-model-metadata;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class ModelMetadataApiTest {
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();
    private static final List<String> METADATA_FIELDS = List.of(
            "wingspanMm", "lengthMm", "weightGrams", "manufacturer", "sourceUrl", "notes");
    private static final byte[] PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/fXcAAAAASUVORK5CYII=");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void createDefaultsMetadataToNullAndStoresTrimmedValues() throws Exception {
        String admin = loginAdmin();
        long pilotId = createPilot(admin, "Create metadata pilot");

        String omitted = createModel(admin, pilotId, "Omitted metadata", "");
        long omittedId = id(omitted);
        assertMetadataFields(MAPPER.readTree(omitted), ExpectedMetadata.empty());
        assertMetadataFields(MAPPER.readTree(getModel(admin, omittedId)), ExpectedMetadata.empty());
        assertMetadataFields(findModelInPage(listModels(admin), omittedId), ExpectedMetadata.empty());

        String explicitNull = createModel(admin, pilotId, "Explicit null metadata",
                "\"wingspanMm\":null,\"lengthMm\":null,\"weightGrams\":null,"
                        + "\"manufacturer\":null,\"sourceUrl\":null,\"notes\":null");
        long explicitNullId = id(explicitNull);
        assertMetadataFields(MAPPER.readTree(explicitNull), ExpectedMetadata.empty());
        assertMetadataFields(MAPPER.readTree(getModel(admin, explicitNullId)), ExpectedMetadata.empty());

        String blank = createModel(admin, pilotId, "Blank metadata",
                "\"wingspanMm\":null,\"lengthMm\":null,\"weightGrams\":null,"
                        + "\"manufacturer\":\"   \",\"sourceUrl\":\"\\t  \",\"notes\":\"\\n\\t  \"");
        long blankId = id(blank);
        assertMetadataFields(MAPPER.readTree(blank), ExpectedMetadata.empty());
        assertMetadataFields(MAPPER.readTree(getModel(admin, blankId)), ExpectedMetadata.empty());

        String trimmed = createModel(admin, pilotId, "Trimmed metadata",
                "\"wingspanMm\":1500,\"lengthMm\":1200,\"weightGrams\":1234.5678,"
                        + "\"manufacturer\":\"  Acme Aero  \","
                        + "\"sourceUrl\":\"  https://Example.com/Products/Model-1  \","
                        + "\"notes\":\"  Line one\\nLine two   indented  \"");
        long trimmedId = id(trimmed);
        ExpectedMetadata trimmedExpected = new ExpectedMetadata(1500, 1200, "1234.5678", "Acme Aero",
                "https://Example.com/Products/Model-1", "Line one\nLine two   indented");
        assertMetadataFields(MAPPER.readTree(trimmed), trimmedExpected);
        assertMetadataFields(MAPPER.readTree(getModel(admin, trimmedId)), trimmedExpected);
        assertMetadataFields(findModelInPage(listModels(admin), trimmedId), trimmedExpected);
    }

    @Test
    void everyModelResponseOperationIncludesAllSixMetadataProperties() throws Exception {
        String admin = loginAdmin();
        long pilotA = createPilot(admin, "Response operation pilot A");
        long pilotB = createPilot(admin, "Response operation pilot B");
        String populatedFields = metadataFragment(metadataTokens());
        String populatedCreated = createModel(admin, pilotA, "Populated operation model", populatedFields);
        long populatedId = id(populatedCreated);
        String emptyCreated = createModel(admin, pilotA, "Empty operation model", "");
        long emptyId = id(emptyCreated);

        assertMetadataFields(MAPPER.readTree(populatedCreated), populatedExpected());
        assertMetadataFields(MAPPER.readTree(emptyCreated), ExpectedMetadata.empty());

        List<OperationTarget> targets = List.of(
                new OperationTarget(populatedId, populatedExpected(), populatedFields, "Populated"),
                new OperationTarget(emptyId, ExpectedMetadata.empty(), "", "Empty"));
        for (OperationTarget target : targets) {
            assertMetadataFields(findModelInPage(listModels(admin), target.modelId()), target.metadata());
            assertMetadataFields(MAPPER.readTree(getModel(admin, target.modelId())), target.metadata());

            String updated = updateModel(admin, target.modelId(), target.label() + " updated",
                    target.metadataFields());
            assertMetadataFields(MAPPER.readTree(updated), target.metadata());

            String statusChanged = mockMvc.perform(json(patch("/api/models/{id}/status", target.modelId()), admin)
                            .content("{\"status\":\"MAINTENANCE_NEEDED\"}"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertMetadataFields(MAPPER.readTree(statusChanged), target.metadata());

            String imageUploaded = uploadImage(admin, target.modelId());
            assertMetadataFields(MAPPER.readTree(imageUploaded), target.metadata());

            String imageRemoved = mockMvc.perform(json(delete("/api/models/{id}/image", target.modelId()), admin))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertMetadataFields(MAPPER.readTree(imageRemoved), target.metadata());

            String associated = mockMvc.perform(json(post("/api/models/{id}/pilots", target.modelId()), admin)
                            .content("{\"pilotId\":" + pilotB + "}"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertMetadataFields(MAPPER.readTree(associated), target.metadata());
            assertMetadataFields(MAPPER.readTree(getModel(admin, target.modelId())), target.metadata());
            assertMetadataFields(findModelInPage(listModels(admin), target.modelId()), target.metadata());
        }
    }

    @Test
    void fullUpdateClearsEachMetadataFieldOnOmissionNullOrBlank() throws Exception {
        String admin = loginAdmin();
        long pilotA = createPilot(admin, "Update metadata pilot A");
        long pilotB = createPilot(admin, "Update metadata pilot B");
        String created = createModel(admin, pilotA, "Update metadata model", metadataFragment(metadataTokens()));
        long modelId = id(created);
        assertMetadataFields(MAPPER.readTree(created), populatedExpected());

        String updateWithRules = "{\"pilotId\":" + pilotB
                + ",\"name\":\"Metadata model clear\",\"status\":\"READY\",\"type\":\"PLANE\","
                + "\"batteryCompatibility\":{\"minCells\":3,\"maxCells\":4}}";
        String cleared = mockMvc.perform(json(put("/api/models/{id}", modelId), admin).content(updateWithRules))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pilots.length()").value(1))
                .andExpect(jsonPath("$.pilots[0].id").value(pilotA))
                .andExpect(jsonPath("$.batteryCompatibility.minCells").value(3))
                .andExpect(jsonPath("$.batteryCompatibility.maxCells").value(4))
                .andReturn().getResponse().getContentAsString();
        assertMetadataFields(MAPPER.readTree(cleared), ExpectedMetadata.empty());
        assertMetadataFields(MAPPER.readTree(getModel(admin, modelId)), ExpectedMetadata.empty());
        assertMetadataFields(findModelInPage(listModels(admin), modelId), ExpectedMetadata.empty());
        Map<String, Object> reloaded = JsonPath.read(getModel(admin, modelId), "$");
        assertEquals(1, ((List<?>) reloaded.get("pilots")).size());
        assertEquals(pilotA, ((Number) ((Map<?, ?>) ((List<?>) reloaded.get("pilots")).getFirst()).get("id"))
                .longValue());

        for (String field : METADATA_FIELDS) {
            setPopulatedMetadata(admin, modelId);
            Map<String, String> omitted = metadataTokens();
            omitted.remove(field);
            String omissionResponse = updateModel(admin, modelId, "Clear " + field + " omission",
                    metadataFragment(omitted));
            ExpectedMetadata expected = populatedWithNull(field);
            assertMetadataFields(MAPPER.readTree(omissionResponse), expected);
            assertMetadataFields(MAPPER.readTree(getModel(admin, modelId)), expected);

            setPopulatedMetadata(admin, modelId);
            Map<String, String> explicitNull = metadataTokens();
            explicitNull.put(field, "null");
            String nullResponse = updateModel(admin, modelId, "Clear " + field + " null",
                    metadataFragment(explicitNull));
            assertMetadataFields(MAPPER.readTree(nullResponse), expected);
            assertMetadataFields(MAPPER.readTree(getModel(admin, modelId)), expected);

            if (List.of("manufacturer", "sourceUrl", "notes").contains(field)) {
                setPopulatedMetadata(admin, modelId);
                Map<String, String> blank = metadataTokens();
                blank.put(field, "\"   \"");
                String blankResponse = updateModel(admin, modelId, "Clear " + field + " blank",
                        metadataFragment(blank));
                assertMetadataFields(MAPPER.readTree(blankResponse), expected);
                assertMetadataFields(MAPPER.readTree(getModel(admin, modelId)), expected);
            }
        }
    }

    @Test
    void integerMillimetreBoundsAcceptEdgesAndRejectInvalidValues() throws Exception {
        String admin = loginAdmin();
        long pilotId = createPilot(admin, "Millimetre bounds pilot");
        for (String field : List.of("wingspanMm", "lengthMm")) {
            for (int value : new int[] {1, 2_147_483_647}) {
                String created = createModel(admin, pilotId, field + " edge " + value,
                        "\"" + field + "\":" + value);
                long modelId = id(created);
                ExpectedMetadata expected = "wingspanMm".equals(field)
                        ? new ExpectedMetadata(value, null, null, null, null, null)
                        : new ExpectedMetadata(null, value, null, null, null, null);
                assertMetadataFields(MAPPER.readTree(created), expected);
                assertMetadataFields(MAPPER.readTree(getModel(admin, modelId)), expected);
                assertMetadataFields(findModelInPage(listModels(admin), modelId), expected);
            }
            long stableId = id(createModel(admin, pilotId, field + " stable", "\"" + field + "\":1"));
            ExpectedMetadata stableExpected = "wingspanMm".equals(field)
                    ? new ExpectedMetadata(1, null, null, null, null, null)
                    : new ExpectedMetadata(null, 1, null, null, null, null);
            long modelsBefore = count("models");
            long auditsBefore = count("audit_entries");
            long associationsBefore = count("model_pilots");
            long imagesBefore = count("model_images");
            for (String invalid : List.of("0", "-1", "1.5", "2147483648", "\"abc\"")) {
                String label = invalid.replace("\"", "");
                String createBody = modelCreateBody(pilotId, "Invalid " + field + " " + label,
                        "\"" + field + "\":" + invalid);
                String createResponse = mockMvc.perform(json(post("/api/models"), admin).content(createBody))
                        .andExpect(status().isBadRequest())
                        .andReturn().getResponse().getContentAsString();
                assertBadRequest(createResponse, field);
                String updateBody = modelUpdateBody("Invalid update " + field + " " + label,
                        "\"" + field + "\":" + invalid);
                String updateResponse = mockMvc.perform(json(put("/api/models/{id}", stableId), admin)
                                .content(updateBody))
                        .andExpect(status().isBadRequest())
                        .andReturn().getResponse().getContentAsString();
                assertBadRequest(updateResponse, field);
                assertMetadataFields(MAPPER.readTree(getModel(admin, stableId)), stableExpected);
            }
            assertEquals(modelsBefore, count("models"), field + " invalid creates must not create models");
            assertEquals(auditsBefore, count("audit_entries"), field + " invalid requests must not create audits");
            assertEquals(associationsBefore, count("model_pilots"));
            assertEquals(imagesBefore, count("model_images"));
        }
    }

    @Test
    void weightGramsPreservesExactDecimalsAndRejectsInvalidValues() throws Exception {
        String admin = loginAdmin();
        long pilotId = createPilot(admin, "Weight decimals pilot");
        String created = createModel(admin, pilotId, "Small weight", "\"weightGrams\":0.0000001");
        long modelId = id(created);
        ExpectedMetadata small = new ExpectedMetadata(null, null, "0.0000001", null, null, null);
        assertMetadataFields(MAPPER.readTree(created), small);
        assertMetadataFields(MAPPER.readTree(getModel(admin, modelId)), small);
        assertEquals("0.0000001", storedWeight(modelId));

        String updated = updateModel(admin, modelId, "Larger weight", "\"weightGrams\":1234.5678");
        ExpectedMetadata larger = new ExpectedMetadata(null, null, "1234.5678", null, null, null);
        assertMetadataFields(MAPPER.readTree(updated), larger);
        assertMetadataFields(MAPPER.readTree(getModel(admin, modelId)), larger);
        assertMetadataFields(findModelInPage(listModels(admin), modelId), larger);
        assertEquals("1234.5678", storedWeight(modelId));

        String restored = updateModel(admin, modelId, "Small weight again", "\"weightGrams\":0.0000001");
        assertMetadataFields(MAPPER.readTree(restored), small);
        assertMetadataFields(MAPPER.readTree(getModel(admin, modelId)), small);
        assertMetadataFields(findModelInPage(listModels(admin), modelId), small);
        assertEquals("0.0000001", storedWeight(modelId));

        long modelsBefore = count("models");
        long auditsBefore = count("audit_entries");
        for (String invalid : List.of("0", "-0.0001", "\"abc\"")) {
            String expectedField = "\"abc\"".equals(invalid) ? null : "weightGrams";
            String label = invalid.replace("\"", "");
            String createResponse = mockMvc.perform(json(post("/api/models"), admin)
                            .content(modelCreateBody(pilotId, "Invalid weight " + label,
                                    "\"weightGrams\":" + invalid)))
                    .andExpect(status().isBadRequest())
                    .andReturn().getResponse().getContentAsString();
            assertBadRequest(createResponse, expectedField);
            String updateResponse = mockMvc.perform(json(put("/api/models/{id}", modelId), admin)
                            .content(modelUpdateBody("Invalid weight update " + label,
                                    "\"weightGrams\":" + invalid)))
                    .andExpect(status().isBadRequest())
                    .andReturn().getResponse().getContentAsString();
            assertBadRequest(updateResponse, expectedField);
            assertMetadataFields(MAPPER.readTree(getModel(admin, modelId)), small);
            assertEquals("0.0000001", storedWeight(modelId));
        }
        assertEquals(modelsBefore, count("models"));
        assertEquals(auditsBefore, count("audit_entries"));
    }

    @Test
    void textAndUrlMetadataEnforcesTrimmingLengthsAndDomainPolicy() throws Exception {
        String admin = loginAdmin();
        long pilotId = createPilot(admin, "Text policy pilot");

        String manufacturer120 = "x".repeat(120);
        String createdManufacturer = createModel(admin, pilotId, "Manufacturer max",
                "\"manufacturer\":\"  " + manufacturer120 + "  \"");
        ExpectedMetadata manufacturerExpected =
                new ExpectedMetadata(null, null, null, manufacturer120, null, null);
        assertMetadataFields(MAPPER.readTree(createdManufacturer), manufacturerExpected);
        assertMetadataFields(MAPPER.readTree(getModel(admin, id(createdManufacturer))), manufacturerExpected);

        String notes2000 = "n".repeat(2000);
        String createdNotes = createModel(admin, pilotId, "Notes max",
                "\"notes\":\"  " + notes2000 + "  \"");
        ExpectedMetadata notesExpected = new ExpectedMetadata(null, null, null, null, null, notes2000);
        assertMetadataFields(MAPPER.readTree(createdNotes), notesExpected);
        assertMetadataFields(MAPPER.readTree(getModel(admin, id(createdNotes))), notesExpected);

        String createdTrimmed = createModel(admin, pilotId, "Trimmed values",
                "\"manufacturer\":\"  Acme Aero  \",\"notes\":\"  Line one\\nLine two   indented  \"");
        ExpectedMetadata trimmedExpected = new ExpectedMetadata(null, null, null, "Acme Aero", null,
                "Line one\nLine two   indented");
        assertMetadataFields(MAPPER.readTree(createdTrimmed), trimmedExpected);
        assertMetadataFields(MAPPER.readTree(getModel(admin, id(createdTrimmed))), trimmedExpected);

        for (String url : List.of("http://example.com/model",
                "https://www.cults3d.com/en/3d-model/plane",
                "https://Example.com/Products/Model-1")) {
            String created = createModel(admin, pilotId, "URL " + Math.abs(url.hashCode()),
                    "\"sourceUrl\":\"" + url + "\"");
            ExpectedMetadata expected = new ExpectedMetadata(null, null, null, null, url, null);
            assertMetadataFields(MAPPER.readTree(created), expected);
            assertMetadataFields(MAPPER.readTree(getModel(admin, id(created))), expected);
        }
        String paddedUrl = createModel(admin, pilotId, "Padded URL",
                "\"sourceUrl\":\"  https://Example.com/Products/Model-1  \"");
        assertMetadataFields(MAPPER.readTree(paddedUrl), new ExpectedMetadata(null, null, null, null,
                "https://Example.com/Products/Model-1", null));

        String baseUrl = "https://example.com/";
        String url2048 = baseUrl + "a".repeat(2048 - baseUrl.length());
        assertEquals(2048, url2048.length());
        String created2048 = createModel(admin, pilotId, "URL 2048", "\"sourceUrl\":\"" + url2048 + "\"");
        assertMetadataFields(MAPPER.readTree(created2048),
                new ExpectedMetadata(null, null, null, null, url2048, null));

        String populatedCreated = createModel(admin, pilotId, "Text policy stable",
                metadataFragment(metadataTokens()));
        long stableId = id(populatedCreated);
        uploadImage(admin, stableId);
        String stableBefore = getModel(admin, stableId);
        byte[] imageBefore = getImage(admin, stableId);
        List<?> auditBefore = auditEntries(admin, stableId);
        long modelsBefore = count("models");
        long auditsBefore = count("audit_entries");
        long associationsBefore = count("model_pilots");
        long imagesBefore = count("model_images");

        Map<String, List<String>> invalidTextValues = new LinkedHashMap<>();
        invalidTextValues.put("manufacturer", List.of(
                "\"" + "x".repeat(121) + "\"",
                "\"  " + "x".repeat(121) + "  \""));
        invalidTextValues.put("notes", List.of(
                "\"" + "n".repeat(2001) + "\"",
                "\"  " + "n".repeat(2001) + "  \""));
        for (Map.Entry<String, List<String>> entry : invalidTextValues.entrySet()) {
            for (String token : entry.getValue()) {
                assertRejectedMetadataCreateAndUpdate(admin, pilotId, stableId, entry.getKey(),
                        "\"" + entry.getKey() + "\":" + token, entry.getKey());
            }
        }
        List<String> invalidUrls = List.of(
                "https://192.168.0.1/page",
                "https://[2001:db8::1]/page",
                "https://[example.com]/page",
                "https://12345/page",
                "https://123.456/page",
                "https://user:pass@example.com/page",
                "/relative/path",
                "example.com/page",
                "ftp://example.com/page",
                "javascript:alert(1)",
                baseUrl + "a".repeat(2049 - baseUrl.length()));
        for (String url : invalidUrls) {
            assertRejectedMetadataCreateAndUpdate(admin, pilotId, stableId, "sourceUrl",
                    "\"sourceUrl\":\"" + url + "\"", "sourceUrl");
        }

        assertEquals(stableBefore, getModel(admin, stableId));
        assertMetadataFields(MAPPER.readTree(getModel(admin, stableId)), populatedExpected());
        assertArrayEquals(imageBefore, getImage(admin, stableId));
        assertEquals(auditBefore, auditEntries(admin, stableId));
        assertEquals(modelsBefore, count("models"));
        assertEquals(auditsBefore, count("audit_entries"));
        assertEquals(associationsBefore, count("model_pilots"));
        assertEquals(imagesBefore, count("model_images"));
    }

    @Test
    void metadataAuthorizationAllowsAdminAndManagingPilotAndSharesReadsAcrossRoles() throws Exception {
        String admin = loginAdmin();
        Registered manager = registerUser();
        Registered unrelated = registerUser();
        Registered viewerRegistration = registerUser();
        setRole(admin, viewerRegistration.userId(), "VIEWER");
        Registered viewer = new Registered(viewerRegistration.username(),
                loginUser(viewerRegistration.username()), viewerRegistration.userId());
        long managedPilot = createPilot(admin, "Managed metadata pilot");
        long unrelatedPilot = createPilot(admin, "Unrelated metadata pilot");
        assignManager(admin, managedPilot, manager.userId());
        assignManager(admin, unrelatedPilot, unrelated.userId());

        String metadataFields = "\"wingspanMm\":1800,\"lengthMm\":1400,\"weightGrams\":1234.5678,"
                + "\"manufacturer\":\"Acme Aero\","
                + "\"sourceUrl\":\"https://example.com/models/authorized\","
                + "\"notes\":\"Authorized notes\"";
        ExpectedMetadata metadata = new ExpectedMetadata(1800, 1400, "1234.5678", "Acme Aero",
                "https://example.com/models/authorized", "Authorized notes");

        String adminCreated = createModel(admin, managedPilot, "Admin authorized model", metadataFields);
        long modelId = id(adminCreated);
        assertMetadataFields(MAPPER.readTree(adminCreated), metadata);

        String managerCreated = createModel(manager.token(), managedPilot, "Manager authorized model",
                metadataFields);
        long managerModelId = id(managerCreated);
        assertMetadataFields(MAPPER.readTree(managerCreated), metadata);

        String managerUpdatedFields = "\"wingspanMm\":1900,\"lengthMm\":1500,\"weightGrams\":1234.5678,"
                + "\"manufacturer\":\"Manager Aero\","
                + "\"sourceUrl\":\"https://example.com/models/updated\","
                + "\"notes\":\"Manager notes\"";
        ExpectedMetadata managerUpdatedMetadata = new ExpectedMetadata(1900, 1500, "1234.5678",
                "Manager Aero", "https://example.com/models/updated", "Manager notes");
        String managerUpdated = updateModel(manager.token(), modelId, "Manager updated model",
                managerUpdatedFields);
        assertMetadataFields(MAPPER.readTree(managerUpdated), managerUpdatedMetadata);
        assertMetadataFields(MAPPER.readTree(getModel(manager.token(), modelId)), managerUpdatedMetadata);

        String adminUpdated = updateModel(admin, managerModelId, "Admin updated model", metadataFields);
        assertMetadataFields(MAPPER.readTree(adminUpdated), metadata);

        long modelsBefore = count("models");
        long auditsBefore = count("audit_entries");
        mockMvc.perform(json(post("/api/models"), unrelated.token())
                        .content(modelCreateBody(managedPilot, "Forbidden create", metadataFields)))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put("/api/models/{id}", modelId), unrelated.token())
                        .content(modelUpdateBody("Forbidden update", metadataFields)))
                .andExpect(status().isForbidden());
        assertEquals(modelsBefore, count("models"));
        assertEquals(auditsBefore, count("audit_entries"));
        assertMetadataFields(MAPPER.readTree(getModel(admin, modelId)), managerUpdatedMetadata);

        mockMvc.perform(json(post("/api/models"), viewer.token())
                        .content(modelCreateBody(managedPilot, "Viewer create", metadataFields)))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put("/api/models/{id}", modelId), viewer.token())
                        .content(modelUpdateBody("Viewer update", metadataFields)))
                .andExpect(status().isForbidden());
        assertEquals(modelsBefore, count("models"));
        assertEquals(auditsBefore, count("audit_entries"));

        Map<String, String> readers = Map.of(
                "admin", admin,
                "managing-pilot", manager.token(),
                "unrelated-pilot", unrelated.token(),
                "viewer", viewer.token());
        for (Map.Entry<String, String> reader : readers.entrySet()) {
            assertMetadataFields(MAPPER.readTree(getModel(reader.getValue(), modelId)),
                    managerUpdatedMetadata);
            assertMetadataFields(findModelInPage(listModels(reader.getValue()), modelId),
                    managerUpdatedMetadata);
        }
    }

    private void assertRejectedMetadataCreateAndUpdate(String admin, long pilotId, long stableId,
            String label, String metadataFieldJson, String expectedField) throws Exception {
        String createResponse = mockMvc.perform(json(post("/api/models"), admin)
                        .content(modelCreateBody(pilotId, "Invalid " + label, metadataFieldJson)))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        assertBadRequest(createResponse, expectedField);
        String updateResponse = mockMvc.perform(json(put("/api/models/{id}", stableId), admin)
                        .content(modelUpdateBody("Invalid update " + label, metadataFieldJson)))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        assertBadRequest(updateResponse, expectedField);
    }

    private void assertBadRequest(String response, String expectedField) throws Exception {
        JsonNode error = MAPPER.readTree(response);
        assertTrue(error.path("timestamp").isTextual() && !error.path("timestamp").asText().isBlank(),
                "timestamp must be an ISO instant: " + response);
        assertNotNull(Instant.parse(error.path("timestamp").asText()));
        assertTrue(error.path("status").isIntegralNumber(), response);
        assertEquals(400, error.path("status").intValue(), response);
        assertEquals("Bad Request", error.path("error").asText(), response);
        assertTrue(error.path("message").isTextual() && !error.path("message").asText().isBlank(), response);
        assertTrue(error.path("fieldErrors").isObject(), response);
        if (expectedField != null) {
            assertTrue(error.path("fieldErrors").has(expectedField),
                    "fieldErrors must contain " + expectedField + ": " + response);
        }
    }

    private void assertMetadataFields(JsonNode model, ExpectedMetadata expected) {
        for (String field : METADATA_FIELDS) {
            assertTrue(model.has(field), "ModelResponse must include " + field + " explicitly: " + model);
        }
        assertIntegerField(model.get("wingspanMm"), expected.wingspanMm(), "wingspanMm");
        assertIntegerField(model.get("lengthMm"), expected.lengthMm(), "lengthMm");
        assertWeightField(model.get("weightGrams"), expected.weightGrams());
        assertTextField(model.get("manufacturer"), expected.manufacturer(), "manufacturer");
        assertTextField(model.get("sourceUrl"), expected.sourceUrl(), "sourceUrl");
        assertTextField(model.get("notes"), expected.notes(), "notes");
    }

    private void assertIntegerField(JsonNode value, Integer expected, String field) {
        if (expected == null) {
            assertTrue(value.isNull(), field + " must be explicit null but was " + value);
        } else {
            assertTrue(value.isIntegralNumber(), field + " must be a JSON integer but was " + value);
            assertEquals(expected.intValue(), value.intValue(), field);
        }
    }

    private void assertWeightField(JsonNode value, String expected) {
        if (expected == null) {
            assertTrue(value.isNull(), "weightGrams must be explicit null but was " + value);
        } else {
            assertTrue(value.isNumber(), "weightGrams must be a JSON number but was " + value);
            assertEquals(0, value.decimalValue().compareTo(new BigDecimal(expected)),
                    "weightGrams must preserve " + expected + " but was " + value);
        }
    }

    private void assertTextField(JsonNode value, String expected, String field) {
        if (expected == null) {
            assertTrue(value.isNull(), field + " must be explicit null but was " + value);
        } else {
            assertTrue(value.isTextual(), field + " must be a JSON string but was " + value);
            assertEquals(expected, value.textValue(), field);
        }
    }

    private JsonNode findModelInPage(String pageJson, long modelId) throws Exception {
        JsonNode content = MAPPER.readTree(pageJson).get("content");
        assertNotNull(content, "model page must have content");
        for (JsonNode model : content) {
            if (model.path("id").asLong() == modelId) {
                return model;
            }
        }
        throw new AssertionError("Model " + modelId + " not present in page " + pageJson);
    }

    private String storedWeight(long modelId) {
        return jdbcTemplate.queryForObject("select weight_grams from models where id = ?", String.class, modelId);
    }

    private long count(String table) {
        return jdbcTemplate.queryForObject("select count(*) from " + table, Long.class);
    }

    private Map<String, String> metadataTokens() {
        Map<String, String> tokens = new LinkedHashMap<>();
        tokens.put("wingspanMm", "1500");
        tokens.put("lengthMm", "1200");
        tokens.put("weightGrams", "1234.5678");
        tokens.put("manufacturer", "\"Acme Aero\"");
        tokens.put("sourceUrl", "\"https://example.com/models/1\"");
        tokens.put("notes", "\"Build notes\"");
        return tokens;
    }

    private String metadataFragment(Map<String, String> tokens) {
        StringBuilder fragment = new StringBuilder();
        for (String field : METADATA_FIELDS) {
            if (!tokens.containsKey(field)) {
                continue;
            }
            if (fragment.length() > 0) {
                fragment.append(',');
            }
            fragment.append('"').append(field).append("\":").append(tokens.get(field));
        }
        return fragment.toString();
    }

    private ExpectedMetadata populatedExpected() {
        return new ExpectedMetadata(1500, 1200, "1234.5678", "Acme Aero",
                "https://example.com/models/1", "Build notes");
    }

    private ExpectedMetadata populatedWithNull(String field) {
        return switch (field) {
            case "wingspanMm" -> new ExpectedMetadata(null, 1200, "1234.5678", "Acme Aero",
                    "https://example.com/models/1", "Build notes");
            case "lengthMm" -> new ExpectedMetadata(1500, null, "1234.5678", "Acme Aero",
                    "https://example.com/models/1", "Build notes");
            case "weightGrams" -> new ExpectedMetadata(1500, 1200, null, "Acme Aero",
                    "https://example.com/models/1", "Build notes");
            case "manufacturer" -> new ExpectedMetadata(1500, 1200, "1234.5678", null,
                    "https://example.com/models/1", "Build notes");
            case "sourceUrl" -> new ExpectedMetadata(1500, 1200, "1234.5678", "Acme Aero",
                    null, "Build notes");
            case "notes" -> new ExpectedMetadata(1500, 1200, "1234.5678", "Acme Aero",
                    "https://example.com/models/1", null);
            default -> throw new IllegalArgumentException(field);
        };
    }

    private void setPopulatedMetadata(String token, long modelId) throws Exception {
        updateModel(token, modelId, "Metadata model " + modelId, metadataFragment(metadataTokens()));
    }

    private String modelCreateBody(long pilotId, String name, String metadataFields) {
        return "{\"pilotId\":" + pilotId + ",\"name\":\"" + name
                + "\",\"status\":\"READY\",\"type\":\"PLANE\""
                + (metadataFields.isEmpty() ? "" : "," + metadataFields) + "}";
    }

    private String modelUpdateBody(String name, String metadataFields) {
        return "{\"name\":\"" + name + "\",\"status\":\"READY\",\"type\":\"PLANE\""
                + (metadataFields.isEmpty() ? "" : "," + metadataFields) + "}";
    }

    private String createModel(String token, long pilotId, String name, String metadataFields) throws Exception {
        return mockMvc.perform(json(post("/api/models"), token)
                        .content(modelCreateBody(pilotId, name, metadataFields)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private String updateModel(String token, long modelId, String name, String metadataFields) throws Exception {
        return mockMvc.perform(json(put("/api/models/{id}", modelId), token)
                        .content(modelUpdateBody(name, metadataFields)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String getModel(String token, long modelId) throws Exception {
        return mockMvc.perform(json(get("/api/models/{id}", modelId), token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String listModels(String token) throws Exception {
        return mockMvc.perform(json(get("/api/models").param("size", "100"), token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String uploadImage(String token, long modelId) throws Exception {
        return mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                        .file(new MockMultipartFile("file", "model.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private byte[] getImage(String token, long modelId) throws Exception {
        return mockMvc.perform(get("/api/models/{id}/image", modelId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
    }

    private List<?> auditEntries(String token, long modelId) throws Exception {
        return allPageContents(token, "/api/models/" + modelId + "/audit");
    }

    private List<?> allPageContents(String token, String path) throws Exception {
        List<Object> contents = new ArrayList<>();
        int page = 0;
        int totalPages;
        do {
            String separator = path.contains("?") ? "&" : "?";
            String response = mockMvc.perform(json(get(path + separator + "page=" + page + "&size=100"), token))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            contents.addAll(JsonPath.read(response, "$.content"));
            totalPages = ((Number) JsonPath.read(response, "$.totalPages")).intValue();
            page++;
        } while (page < totalPages);
        return contents;
    }

    private long createPilot(String token, String name) throws Exception {
        String result = mockMvc.perform(json(post("/api/pilots"), token)
                        .content("{\"name\":\"" + name + "\",\"description\":\"\",\"registration\":null}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return id(result);
    }

    private void assignManager(String admin, long pilotId, long userId) throws Exception {
        mockMvc.perform(json(post("/api/pilots/{id}/managers", pilotId), admin)
                        .content("{\"userId\":" + userId + "}"))
                .andExpect(status().isOk());
    }

    private void setRole(String admin, long userId, String role) throws Exception {
        mockMvc.perform(json(patch("/api/users/{id}/role", userId), admin)
                        .content("{\"role\":\"" + role + "\"}"))
                .andExpect(status().isOk());
    }

    private Registered registerUser() throws Exception {
        String username = "metadata" + UUID.randomUUID().toString().replace("-", "");
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + username + "\",\"username\":\"" + username
                                + "\",\"email\":\"synthetic-" + username + "@example.org\","
                                + "\"password\":\"PilotPassword123!\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Registered(username, JsonPath.read(response, "$.token"),
                ((Number) JsonPath.read(response, "$.userId")).longValue());
    }

    private String loginUser(String username) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"PilotPassword123!\"}"))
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

    private long id(String response) {
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private record ExpectedMetadata(Integer wingspanMm, Integer lengthMm, String weightGrams,
            String manufacturer, String sourceUrl, String notes) {
        static ExpectedMetadata empty() {
            return new ExpectedMetadata(null, null, null, null, null, null);
        }
    }

    private record OperationTarget(long modelId, ExpectedMetadata metadata, String metadataFields,
            String label) {
    }

    private record Registered(String username, String token, Long userId) {
    }
}
