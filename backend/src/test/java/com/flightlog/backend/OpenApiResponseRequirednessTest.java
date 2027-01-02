package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "flightlog.bootstrap-admin.username=test-admin",
        "flightlog.bootstrap-admin.password=StrongTestPassword123!",
        "spring.datasource.url=jdbc:h2:mem:flightlog-openapi-required;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class OpenApiResponseRequirednessTest {
    private static final Set<String> FLIGHT_SUMMARY_SCHEMAS = Set.of("AirfieldResponse", "PilotResponse",
            "ModelResponse",
            "FlightDayResponse", "FlightStatisticsAirfieldRankingResponse", "FlightStatisticsBatteryResponse",
            "FlightStatisticsMonthResponse", "FlightStatisticsPeriodResponse", "FlightStatisticsRankingResponse",
            "FlightStatisticsSummaryResponse", "FlightStatisticsYearResponse");

    @Autowired
    private MockMvc mockMvc;

    private String openApi;

    @BeforeEach
    void loadOpenApi() throws Exception {
        openApi = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void airfieldPilotIdParameterDocumentsRoleBehavior() throws Exception {
        JsonNode parameters = new ObjectMapper().readTree(openApi)
                .path("paths").path("/api/airfields").path("get").path("parameters");
        JsonNode pilotId = null;
        for (JsonNode parameter : parameters) {
            if ("pilotId".equals(parameter.path("name").asText())) {
                pilotId = parameter;
                break;
            }
        }
        assertNotNull(pilotId, "GET /api/airfields must document pilotId");
        assertEquals("pilotId", pilotId.path("name").asText());
        assertEquals("query", pilotId.path("in").asText());
        assertTrue(pilotId.has("required"), "OpenAPI must state that pilotId is optional");
        assertTrue(pilotId.path("required").isBoolean());
        assertFalse(pilotId.path("required").booleanValue());
        assertEquals("integer", pilotId.path("schema").path("type").asText());
        assertEquals("int64", pilotId.path("schema").path("format").asText());

        JsonNode descriptionNode = pilotId.get("description");
        assertNotNull(descriptionNode, "pilotId must explain role behavior and fallback");
        assertTrue(descriptionNode.isTextual());
        String description = descriptionNode.textValue();
        assertTrue(description.contains("ADMIN receives all airfields"));
        assertTrue(description.contains("VIEWER receives public airfields"));
        assertTrue(description.contains("A PILOT receives public airfields"));
        assertTrue(description.contains("owner-visible and explicitly shared airfields"));
        assertTrue(description.contains("omitted, unknown, or unmanaged"));
        assertTrue(description.contains("all profiles the PILOT currently manages"));
        assertTrue(description.contains("public airfields only if no profiles are managed"));
        assertTrue(description.contains("does not grant access"));
    }

    @Test
    void apiErrorResponseRequiresEveryAlwaysEmittedField() {
        assertRequired("ApiErrorResponse", "timestamp", "status", "error", "message", "fieldErrors");
    }

    @Test
    void nullablePilotResponseFieldsAreRequiredButRemainNullable() {
        assertRequired("PilotResponse", "id", "name", "description", "registration", "managerIds", "imageUrl",
                "flightCount", "totalDurationSeconds", "lastFlightDate");
        assertEquals(List.of("string", "null"), JsonPath.read(openApi,
                "$.components.schemas.PilotResponse.properties.description.type"));
        assertEquals(List.of("string", "null"), JsonPath.read(openApi,
                "$.components.schemas.PilotResponse.properties.registration.type"));
        assertEquals(List.of("string", "null"), JsonPath.read(openApi,
                "$.components.schemas.PilotResponse.properties.lastFlightDate.type"));
        assertEquals("date", JsonPath.read(openApi,
                "$.components.schemas.PilotResponse.properties.lastFlightDate.format"));
        assertEquals("Date of the latest recorded flight for this pilot in the caller's preferred timezone, "
                + "or null when the pilot has no recorded flights.", JsonPath.read(openApi,
                "$.components.schemas.PilotResponse.properties.lastFlightDate.description"));
        assertEquals("string", JsonPath.read(openApi, "$.components.schemas.PilotResponse.properties.name.type"));
        assertEquals("string", JsonPath.read(openApi, "$.components.schemas.PilotResponse.properties.imageUrl.type"));
    }

    @Test
    void pilotAndModelResponseFlightSummarySchemasAreExactAndRequired() {
        JsonNode schemas = readTree().path("components").path("schemas");
        Set<String> pilotProperties = Set.of("id", "name", "description", "registration", "managerIds",
                "imageUrl", "flightCount", "totalDurationSeconds", "lastFlightDate");
        Set<String> modelProperties = Set.of("id", "pilots", "name", "buildDate", "status", "type",
                "imageUrl", "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                "sourceUrl", "notes", "flightCount", "totalDurationSeconds");
        assertFlightSummarySchema(schemas, "PilotResponse", pilotProperties,
                Set.of("description", "registration", "lastFlightDate"),
                "Total number of recorded flights for this pilot; 0 when none exist.",
                "Sum of durationSeconds across all recorded flights for this pilot; 0 when none exist.");
        assertFlightSummarySchema(schemas, "ModelResponse", modelProperties,
                Set.of("buildDate", "batteryCompatibility", "wingspanMm", "lengthMm", "weightGrams",
                        "manufacturer", "sourceUrl", "notes"),
                "Total number of recorded flights for this model; 0 when none exist.",
                "Sum of durationSeconds across all recorded flights for this model; 0 when none exist.");
        assertAirfieldFlightSummarySchema(schemas);
        for (String schemaName : List.of("PilotRequest", "ModelRequest", "ModelUpdateRequest", "ModelRecord",
                "PilotRecord", "AirfieldRequest", "AirfieldShareRequest", "AirfieldShareResponse",
                "BackupDocument", "BatteryTransferDocument", "FlightRecord", "PilotImageRecord",
                "ModelImageRecord")) {
            JsonNode properties = schemas.path(schemaName).path("properties");
            assertTrue(properties.isObject(), schemaName + " must expose properties");
            assertFalse(properties.has("flightCount"), schemaName + " must not expose flightCount");
            assertFalse(properties.has("totalDurationSeconds"),
                    schemaName + " must not expose totalDurationSeconds");
        }
        schemas.fields().forEachRemaining(entry -> {
            String schemaName = entry.getKey();
            JsonNode properties = entry.getValue().path("properties");
            if (properties.isObject() && !Set.of("AirfieldResponse", "PilotResponse",
                    "PilotStatisticsSummaryResponse", "ModelStatisticsSummaryResponse").contains(schemaName)) {
                assertFalse(properties.has("lastFlightDate"),
                        schemaName + " must not expose lastFlightDate");
            }
            if (FLIGHT_SUMMARY_SCHEMAS.contains(schemaName)) {
                return;
            }
            if (properties.isObject()) {
                assertFalse(properties.has("flightCount"), schemaName + " must not expose flightCount");
                assertFalse(properties.has("totalDurationSeconds"),
                        schemaName + " must not expose totalDurationSeconds");
            }
        });
    }

    private void assertFlightSummarySchema(JsonNode schemas, String schemaName, Set<String> expectedProperties,
            Set<String> expectedNullable, String flightCountDescription, String durationDescription) {
        JsonNode schema = schemas.path(schemaName);
        JsonNode properties = schema.path("properties");
        assertTrue(properties.isObject(), schemaName + " properties");
        Set<String> actualProperties = new java.util.HashSet<>();
        properties.fieldNames().forEachRemaining(actualProperties::add);
        assertEquals(expectedProperties, actualProperties, schemaName + " properties");
        assertEquals(expectedProperties, requiredFields(schema), schemaName + " required");
        Set<String> nullable = new java.util.HashSet<>();
        properties.fields().forEachRemaining(entry -> {
            JsonNode property = entry.getValue();
            boolean nullableType = property.path("type").isArray()
                    && textSet(property.path("type")).contains("null");
            boolean nullableBranch = (property.path("anyOf").isArray()
                    && property.path("anyOf").findValuesAsText("type").contains("null"))
                    || (property.path("oneOf").isArray()
                    && property.path("oneOf").findValuesAsText("type").contains("null"));
            if (nullableType || nullableBranch || property.path("nullable").asBoolean(false)) {
                nullable.add(entry.getKey());
            }
        });
        assertEquals(expectedNullable, nullable, schemaName + " nullable properties");
        assertFlightSummaryProperty(properties.path("flightCount"), schemaName + ".flightCount",
                flightCountDescription);
        assertFlightSummaryProperty(properties.path("totalDurationSeconds"), schemaName + ".totalDurationSeconds",
                durationDescription);
    }

    private void assertAirfieldFlightSummarySchema(JsonNode schemas) {
        Set<String> expectedProperties = Set.of("id", "name", "latitude", "longitude", "elevationMeters",
                "types", "websiteUrl", "madbId", "ownerPilotId", "visibility", "canEdit", "aeroclub",
                "flightCount", "lastFlightDate");
        JsonNode schema = schemas.path("AirfieldResponse");
        JsonNode properties = schema.path("properties");
        assertTrue(properties.isObject(), "AirfieldResponse properties");
        Set<String> actualProperties = new java.util.HashSet<>();
        properties.fieldNames().forEachRemaining(actualProperties::add);
        assertEquals(expectedProperties, actualProperties, "AirfieldResponse properties");
        assertEquals(expectedProperties, requiredFields(schema), "AirfieldResponse required");
        Set<String> nullable = new java.util.HashSet<>();
        properties.fields().forEachRemaining(entry -> {
            JsonNode property = entry.getValue();
            boolean nullableType = property.path("type").isArray()
                    && textSet(property.path("type")).contains("null");
            boolean nullableBranch = (property.path("anyOf").isArray()
                    && property.path("anyOf").findValuesAsText("type").contains("null"))
                    || (property.path("oneOf").isArray()
                    && property.path("oneOf").findValuesAsText("type").contains("null"));
            if (nullableType || nullableBranch || property.path("nullable").asBoolean(false)) {
                nullable.add(entry.getKey());
            }
        });
        assertEquals(Set.of("elevationMeters", "websiteUrl", "madbId", "ownerPilotId", "lastFlightDate",
                "aeroclub"), nullable, "AirfieldResponse nullable properties");
        assertFlightSummaryProperty(properties.path("flightCount"), "AirfieldResponse.flightCount",
                "Total number of recorded flights at this airfield; 0 when none exist.");
        JsonNode lastFlightDate = properties.path("lastFlightDate");
        assertEquals(List.of("string", "null"), textList(lastFlightDate.path("type")),
                "AirfieldResponse.lastFlightDate type");
        assertEquals("date", lastFlightDate.path("format").asText(), "AirfieldResponse.lastFlightDate format");
        assertEquals("Date of the latest recorded flight at this airfield in the caller's preferred timezone, "
                + "or null when the airfield has no recorded flights.",
                lastFlightDate.path("description").asText(), "AirfieldResponse.lastFlightDate description");
    }

    private void assertFlightSummaryProperty(JsonNode property, String label, String description) {
        assertTrue(property.isObject(), label + " must be an object schema");
        assertTrue(property.path("type").isTextual(), label + " type must be a single string");
        assertEquals("integer", property.path("type").asText(), label + " type");
        assertEquals("int64", property.path("format").asText(), label + " format");
        assertTrue(property.path("minimum").isNumber(), label + " minimum must be a number");
        assertEquals(0, property.path("minimum").decimalValue().compareTo(java.math.BigDecimal.ZERO),
                label + " minimum");
        assertFalse(property.has("maximum"), label + " must not set maximum");
        assertFalse(property.has("nullable"), label + " must not set nullable");
        assertFalse(property.has("anyOf"), label + " must not use anyOf");
        assertFalse(property.has("oneOf"), label + " must not use oneOf");
        assertEquals(description, property.path("description").asText(), label + " description");
    }

    @Test
    void pilotImageOperationsDocumentRequestAndBinaryResponses() throws Exception {
        JsonNode paths = new ObjectMapper().readTree(openApi).path("paths").path("/api/pilots/{id}/image");
        JsonNode get = paths.path("get");
        JsonNode put = paths.path("put");
        JsonNode delete = paths.path("delete");
        assertEquals("getPilotImage", get.path("operationId").asText());
        assertEquals("uploadPilotImage", put.path("operationId").asText());
        assertEquals("deletePilotImage", delete.path("operationId").asText());
        assertTrue(get.path("summary").asText().contains("placeholder image"));
        assertTrue(put.path("summary").asText().contains("assigned manager or administrator"));
        assertTrue(delete.path("summary").asText().contains("assigned manager or administrator"));

        JsonNode binaryContent = get.path("responses").path("200").path("content");
        for (String mediaType : List.of("image/png", "image/svg+xml")) {
            JsonNode schema = binaryContent.path(mediaType).path("schema");
            assertEquals("string", schema.path("type").asText());
            assertEquals("binary", schema.path("format").asText());
        }
        String binaryDescription = get.path("responses").path("200").path("description").asText();
        assertFalse(binaryDescription.toLowerCase(java.util.Locale.ROOT).contains("model"),
                "The shared binary image response description must not be model-specific");

        JsonNode multipart = put.path("requestBody").path("content").path("multipart/form-data").path("schema");
        assertEquals("object", multipart.path("type").asText());
        assertEquals("binary", multipart.path("properties").path("file").path("format").asText());
        assertEquals("file", multipart.path("required").get(0).asText());
        assertEquals("#/components/schemas/PilotResponse",
                put.path("responses").path("200").path("content").path("application/json").path("schema").path("$ref").asText());
        assertEquals("#/components/schemas/PilotResponse",
                delete.path("responses").path("200").path("content").path("application/json").path("schema").path("$ref").asText());
        for (String error : List.of("400", "401", "403", "404")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    put.path("responses").path(error).path("content").path("application/json").path("schema")
                            .path("$ref").asText(), "PUT error " + error);
            assertEquals("#/components/schemas/ApiErrorResponse",
                    delete.path("responses").path(error).path("content").path("application/json").path("schema")
                            .path("$ref").asText(), "DELETE error " + error);
        }
        for (String error : List.of("400", "401", "404")) {
            assertEquals("#/components/schemas/ApiErrorResponse",
                    get.path("responses").path(error).path("content").path("application/json").path("schema")
                            .path("$ref").asText(), "GET error " + error);
        }
    }

    @Test
    void backupDocumentRequiresPilotImagesAndPilotImageRecordRequiredFields() {
        JsonNode document = readTree();
        JsonNode backupDocument = document.path("components").path("schemas").path("BackupDocument");
        JsonNode backupRequiredNode = backupDocument.path("required");
        assertTrue(backupRequiredNode.isArray(), "BackupDocument required must be an array");
        List<String> backupRequired = new java.util.ArrayList<>();
        backupRequiredNode.forEach(node -> {
            assertTrue(node.isTextual(), "BackupDocument required entries must be strings");
            backupRequired.add(node.textValue());
        });
        assertTrue(backupRequired.contains("pilotImages"), "BackupDocument must require pilotImages");
        JsonNode pilotImages = backupDocument.path("properties").path("pilotImages");
        assertEquals("array", pilotImages.path("type").asText());
        assertEquals("#/components/schemas/PilotImageRecord", pilotImages.path("items").path("$ref").asText());
        JsonNode pilotImageRecord = document.path("components").path("schemas").path("PilotImageRecord");
        List<String> required = new java.util.ArrayList<>();
        pilotImageRecord.path("required").forEach(node -> required.add(node.asText()));
        assertEquals(Set.of("key", "pilotKey", "imageBase64"), Set.copyOf(required));
        for (String field : List.of("key", "pilotKey", "imageBase64")) {
            assertEquals("string", pilotImageRecord.path("properties").path(field).path("type").asText());
        }
    }

    @Test
    void batterySharingSchemasAndAssociationEndpointsDocumentRequiredContract() {
        JsonNode document = readTree();
        JsonNode schemas = document.path("components").path("schemas");
        JsonNode response = schemas.path("BatteryResponse");
        assertTrue(required("BatteryResponse").contains("pilots"));
        assertFalse(required("BatteryResponse").contains("pilotId"));
        JsonNode pilots = response.path("properties").path("pilots");
        assertEquals("array", pilots.path("type").asText());
        assertFalse(pilots.path("nullable").asBoolean(false));
        assertFalse(pilots.path("types").isArray());
        assertEquals("#/components/schemas/BatteryPilotResponse", pilots.path("items").path("$ref").asText());
        JsonNode summary = schemas.path("BatteryPilotResponse");
        assertEquals(Set.of("id", "name"), Set.copyOf(required("BatteryPilotResponse")));
        assertEquals("integer", summary.path("properties").path("id").path("type").asText());
        assertEquals("string", summary.path("properties").path("name").path("type").asText());

        assertTrue(required("BatteryRequest").contains("pilotId"));
        JsonNode update = schemas.path("BatteryUpdateRequest");
        assertFalse(update.path("properties").has("pilotId"));
        assertEquals(Set.of("name", "cellCount", "capacity"), Set.copyOf(required("BatteryUpdateRequest")));
        assertEquals(Set.of("pilotId"), Set.copyOf(required("BatteryPilotRequest")));

        JsonNode paths = document.path("paths");
        JsonNode add = paths.path("/api/batteries/{id}/pilots").path("post");
        assertEquals("BatteryPilotRequest", add.path("requestBody").path("content")
                .path("application/json").path("schema").path("$ref").asText()
                .replace("#/components/schemas/", ""));
        assertEquals("#/components/schemas/BatteryResponse", add.path("responses").path("200")
                .path("content").path("application/json").path("schema").path("$ref").asText());
        for (String status : List.of("400", "401", "403", "404")) {
            assertEquals("#/components/schemas/ApiErrorResponse", add.path("responses").path(status)
                    .path("content").path("application/json").path("schema").path("$ref").asText());
        }
        JsonNode remove = paths.path("/api/batteries/{id}/pilots/{pilotId}").path("delete");
        assertTrue(remove.path("responses").has("204"));
        for (String status : List.of("400", "401", "403", "404", "409")) {
            assertEquals("#/components/schemas/ApiErrorResponse", remove.path("responses").path(status)
                    .path("content").path("application/json").path("schema").path("$ref").asText());
        }
        JsonNode updatePath = paths.path("/api/batteries/{id}").path("put");
        assertEquals("#/components/schemas/BatteryUpdateRequest", updatePath.path("requestBody").path("content")
                .path("application/json").path("schema").path("$ref").asText());
    }

    @Test
    void batteryImportSchemasAndOperationsDocumentRequiredContract() {
        JsonNode document = readTree();
        JsonNode paths = document.path("paths");
        JsonNode preview = paths.path("/api/battery-transfers/preview").path("post");
        JsonNode commit = paths.path("/api/battery-transfers/import").path("post");
        assertEquals("previewBatteryImport", preview.path("operationId").asText());
        assertEquals("importBatteryData", commit.path("operationId").asText());
        assertTrue(preview.path("parameters").findValuesAsText("name").containsAll(
                List.of("format", "defaultPilotIds")));
        assertTrue(commit.path("parameters").findValuesAsText("name").containsAll(
                List.of("format", "defaultPilotIds", "previewToken")));
        for (JsonNode operation : List.of(preview, commit)) {
            JsonNode defaultPilotIds = findParameter(operation, "defaultPilotIds");
            assertNotNull(defaultPilotIds, "Both operations must document defaultPilotIds");
            assertText("defaultPilotIds", defaultPilotIds.path("name"));
            assertText("query", defaultPilotIds.path("in"));
            assertTrue(defaultPilotIds.path("required").isBoolean(), "required must be a boolean");
            assertTrue(defaultPilotIds.path("required").booleanValue());
            assertText("Default pilot IDs; repeat for each pilot", defaultPilotIds.path("description"));
            JsonNode schema = defaultPilotIds.path("schema");
            assertText("array", schema.path("type"));
            assertText("Default pilot IDs; repeat for each pilot", schema.path("description"));
            assertTrue(schema.path("minItems").isIntegralNumber(), "minItems must be an integer");
            assertEquals(1, schema.path("minItems").intValue());
            assertTrue(schema.path("uniqueItems").isBoolean(), "uniqueItems must be a boolean");
            assertTrue(schema.path("uniqueItems").booleanValue());
            assertFalse(schema.has("maxItems"), "defaultPilotIds schema must not set maxItems");
            JsonNode items = schema.path("items");
            assertText("integer", items.path("type"));
            assertText("int64", items.path("format"));
            assertText("Default pilot IDs; repeat for each pilot", items.path("description"));
            assertTrue(items.path("minimum").isIntegralNumber(), "items.minimum must be an integer");
            assertEquals(1, items.path("minimum").intValue());
            assertFalse(items.has("maximum"), "defaultPilotIds items must not set maximum");

            JsonNode multipart = operation.path("requestBody").path("content")
                    .path("multipart/form-data").path("schema");
            assertEquals("object", multipart.path("type").asText());
            assertEquals("binary", multipart.path("properties").path("file").path("format").asText());
            JsonNode assignments = multipart.path("properties").path("assignments");
            assertText("string", assignments.path("type"));
            assertText("Optional raw JSON object mapping a battery key in the file to a nonempty array of "
                    + "unique positive pilot IDs", assignments.path("description"));
            assertEquals(List.of("file"), textList(multipart.path("required")));
        }
        assertEquals("#/components/schemas/BatteryImportPreviewResponse",
                preview.path("responses").path("200").path("content").path("application/json")
                        .path("schema").path("$ref").asText());
        assertEquals("#/components/schemas/BatteryImportResponse",
                commit.path("responses").path("200").path("content").path("application/json")
                        .path("schema").path("$ref").asText());
        for (String status : List.of("400", "401", "403", "409")) {
            assertEquals("#/components/schemas/ApiErrorResponse", commit.path("responses").path(status)
                    .path("content").path("application/json").path("schema").path("$ref").asText());
        }
        JsonNode schemas = document.path("components").path("schemas");
        assertEquals(Set.of("previewToken", "counts", "batteries"),
                requiredFields(schemas.path("BatteryImportPreviewResponse")));
        assertEquals(Set.of("batteries", "charges"), requiredFields(schemas.path("BatteryImportCounts")));
        assertEquals(Set.of("counts"), requiredFields(schemas.path("BatteryImportResponse")));
        assertEquals(Set.of("key", "name", "action", "existingPilots"),
                requiredFields(schemas.path("BatteryImportPreviewBattery")));
    }

    private JsonNode readTree() {
        try {
            return new ObjectMapper().readTree(openApi);
        } catch (Exception exception) {
            throw new AssertionError("Generated OpenAPI document could not be parsed", exception);
        }
    }

    @Test
    void batteryTransferSchemasRequireEveryEmittedField() {
        JsonNode schemas = readTree().path("components").path("schemas");
        assertEquals(Set.of("formatVersion", "batteries", "charges"),
                requiredFields(schemas.path("BatteryTransferDocument")));
        assertEquals(Set.of("key", "pilotKeys", "name", "cellCount", "capacity", "cRating",
                "chargeCRating", "maxDischargeCRating", "manufacturer", "batteryType", "weightGrams",
                "cycles", "purchaseDate", "status"),
                requiredFields(schemas.path("BatteryTransferBattery")));
        assertEquals(Set.of("key", "batteryKey", "chargedAt", "capacityCharged", "cellVoltages",
                "cellResistances"), requiredFields(schemas.path("BatteryTransferCharge")));
        JsonNode battery = schemas.path("BatteryTransferBattery").path("properties");
        for (String field : List.of("cRating", "chargeCRating", "maxDischargeCRating", "manufacturer",
                "batteryType", "weightGrams", "cycles", "purchaseDate")) {
            assertEquals(Set.of(batteryType(field), "null"), textSet(battery.path(field).path("type")),
                    field + " remains required but nullable");
        }
        assertEquals(Set.of("ACTIVE", "RETIRED"), textSet(battery.path("status").path("enum")));
        JsonNode charge = schemas.path("BatteryTransferCharge").path("properties");
        assertEquals(Set.of("array", "null"), textSet(charge.path("cellResistances").path("type")));
        assertEquals("number", charge.path("cellVoltages").path("items").path("type").asText());
    }

    private JsonNode findParameter(JsonNode operation, String name) {
        JsonNode parameters = operation.path("parameters");
        assertTrue(parameters.isArray(), "parameters must be an array");
        JsonNode found = null;
        for (JsonNode parameter : parameters) {
            assertTrue(parameter.isObject(), "parameters entries must be objects");
            if (name.equals(parameter.path("name").textValue())) {
                assertTrue(found == null, "duplicate parameter " + name);
                found = parameter;
            }
        }
        return found;
    }

    private void assertText(String expected, JsonNode node) {
        assertTrue(node.isTextual(), "Expected a JSON string");
        assertEquals(expected, node.textValue());
    }

    private List<String> textList(JsonNode node) {
        assertTrue(node.isArray(), "Expected a JSON array");
        List<String> values = new java.util.ArrayList<>();
        node.forEach(value -> {
            assertTrue(value.isTextual(), "Array entries must be strings");
            values.add(value.textValue());
        });
        return values;
    }

    private Set<String> requiredFields(JsonNode schema) {
        JsonNode required = schema.path("required");
        assertTrue(required.isArray(), "required must be an array");
        List<String> values = new java.util.ArrayList<>();
        required.forEach(node -> {
            assertTrue(node.isTextual(), "required entries must be strings");
            values.add(node.textValue());
        });
        assertEquals(values.size(), new java.util.HashSet<>(values).size(), "required entries must be unique");
        return Set.copyOf(values);
    }

    private Set<String> textSet(JsonNode node) {
        assertTrue(node.isArray(), "Expected a JSON array");
        Set<String> values = new java.util.HashSet<>();
        node.forEach(value -> {
            assertTrue(value.isTextual());
            values.add(value.textValue());
        });
        return values;
    }

    private String batteryType(String field) {
        return switch (field) {
            case "cRating", "chargeCRating", "maxDischargeCRating", "weightGrams" -> "number";
            case "cycles" -> "integer";
            default -> "string";
        };
    }

    @Test
    void paginatedResponsesRequirePagingFields() {
        assertRequired("PageResponsePilotResponse", "content", "page", "size", "totalElements", "totalPages");
    }

    @Test
    void everyResponseSchemaRequiresAllOfItsProperties() {
        Map<String, Object> schemas = JsonPath.read(openApi, "$.components.schemas");
        int checked = 0;
        for (String name : schemas.keySet()) {
            if (name.endsWith("Response")) {
                Map<String, Object> properties = JsonPath.read(openApi,
                        "$.components.schemas." + name + ".properties");
                assertEquals(properties.keySet(), Set.copyOf(required(name)), name);
                checked++;
            }
        }
        assertTrue(checked > 10);
    }

    @Test
    void requestSchemasKeepTheirExistingRequiredness() {
        assertEquals(Set.of("username", "password"), Set.copyOf(required("LoginRequest")));
        assertEquals(Set.of("name"), Set.copyOf(required("PilotRequest")));
        List<String> flightRequired = required("FlightRequest");
        assertTrue(flightRequired.contains("durationSeconds"));
        assertFalse(flightRequired.contains("event"));
    }

    private void assertRequired(String schemaName, String... fields) {
        assertEquals(Set.of(fields), Set.copyOf(required(schemaName)), schemaName);
    }

    private List<String> required(String schemaName) {
        return JsonPath.read(openApi, "$.components.schemas." + schemaName + ".required");
    }
}
