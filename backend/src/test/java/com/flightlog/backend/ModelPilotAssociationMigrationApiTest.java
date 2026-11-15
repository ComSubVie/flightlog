package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.flightlog.backend.model.ModelPilotAssociationBackfill;
import com.jayway.jsonpath.JsonPath;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;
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
        "spring.datasource.url=jdbc:h2:mem:flightlog-model-pilot-migration;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
class ModelPilotAssociationMigrationApiTest {
    private static final byte[] PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/fXcAAAAASUVORK5CYII=");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ModelPilotAssociationBackfill migration;

    @Test
    void legacyModelPilotLinkIsBackfilledAndHistoryRemainsReadable() throws Exception {
        String admin = loginAdmin();
        long pilotId = createPilot(admin);
        long modelId = createModel(admin, pilotId);
        long fieldId = createAirfield(admin);
        long batteryId = createBattery(admin, pilotId);
        String flight = mockMvc.perform(json(post("/api/flights"), admin)
                        .content(flightBody(pilotId, fieldId, modelId, batteryId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long flightId = id(flight);
        String maintenance = mockMvc.perform(json(post("/api/models/{id}/maintenance", modelId), admin)
                        .content("{\"date\":\"2025-01-02\",\"testEntry\":false}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long maintenanceId = id(maintenance);
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/models/{id}/image", modelId)
                        .file(new MockMultipartFile("file", "legacy.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
        String comment = mockMvc.perform(json(post("/api/models/{id}/comments", modelId), admin)
                        .content("{\"text\":\"legacy comment\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long commentId = id(comment);
        String audit = mockMvc.perform(json(get("/api/models/{id}/audit", modelId), admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long auditId = ((Number) JsonPath.read(audit, "$.content[0].id")).longValue();

        assertEquals(1, jdbc.update("DELETE FROM model_pilots WHERE model_id = ?", modelId));
        jdbc.update("DELETE FROM model_pilot_backfill");
        ApplicationArguments arguments = new DefaultApplicationArguments(new String[0]);
        migration.run(arguments);

        mockMvc.perform(json(get("/api/models/{id}", modelId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(modelId))
                .andExpect(jsonPath("$.pilots.length()").value(1))
                .andExpect(jsonPath("$.pilots[0].id").value(pilotId));
        mockMvc.perform(json(get("/api/models?pilotId={id}", pilotId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(modelId));
        mockMvc.perform(json(get("/api/flights?modelId={id}", modelId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(flightId));
        mockMvc.perform(json(get("/api/models/{id}/maintenance", modelId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(maintenanceId));
        byte[] image = mockMvc.perform(get("/api/models/{id}/image", modelId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        java.awt.image.BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(image));
        assertEquals(1, decoded.getWidth());
        assertEquals(1, decoded.getHeight());
        mockMvc.perform(json(get("/api/models/{id}/comments", modelId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(commentId));
        mockMvc.perform(json(get("/api/models/{id}/audit", modelId), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(auditId));
    }

    private long createPilot(String token) throws Exception {
        String body = mockMvc.perform(json(post("/api/pilots"), token)
                        .content("{\"name\":\"Legacy pilot\",\"description\":\"\",\"registration\":null}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(body);
    }

    private long createModel(String token, long pilotId) throws Exception {
        String body = mockMvc.perform(json(post("/api/models"), token)
                        .content("{\"pilotId\":" + pilotId
                                + ",\"name\":\"Legacy model\",\"status\":\"READY\",\"type\":\"PLANE\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(body);
    }

    private long createAirfield(String token) throws Exception {
        String body = mockMvc.perform(json(post("/api/airfields"), token)
                        .content("{\"name\":\"Legacy airfield\",\"latitude\":0,\"longitude\":0}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(body);
    }

    private long createBattery(String token, long pilotId) throws Exception {
        String body = mockMvc.perform(json(post("/api/batteries"), token)
                        .content("{\"pilotId\":" + pilotId
                                + ",\"name\":\"Legacy battery\",\"cellCount\":2,\"capacity\":1000,"
                                + "\"cRating\":20,\"purchaseDate\":\"2024-01-01\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id(body);
    }

    private String loginAdmin() throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"test-admin","password":"StrongTestPassword123!"}
                                """))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private long id(String response) {
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private String flightBody(long pilotId, long airfieldId, long modelId, long batteryId) {
        return "{\"pilotId\":" + pilotId + ",\"airfieldId\":" + airfieldId + ",\"modelId\":" + modelId
                + ",\"batteryIds\":[" + batteryId + "],\"takeoffAt\":\"2025-01-01T10:00:00Z\","
                + "\"durationSeconds\":60}";
    }
}
