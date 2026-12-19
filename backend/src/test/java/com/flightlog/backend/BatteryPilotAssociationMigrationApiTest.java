package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class BatteryPilotAssociationMigrationApiTest {
    private static final String ADMIN_USERNAME = "battery-migration-admin";
    private static final String ADMIN_PASSWORD = "StrongTestPassword123!";
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Test
    void preV6BatterySchemaBackfillsOneLegacyAssociationAndPreservesHistory() throws Exception {
        String database = "jdbc:h2:mem:battery-pilot-migration-"
                + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        Flyway.configure().dataSource(database, "sa", "")
                .locations("classpath:db/migration")
                .placeholders(Map.of("image_type", "blob"))
                .target("5")
                .load()
                .migrate();
        DriverManagerDataSource dataSource = new DriverManagerDataSource(database, "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("INSERT INTO pilots (version, transfer_key, name, description, registration)"
                + " VALUES (4, 'migration-pilot-one', 'Migration Pilot One', 'Legacy pilot', 'MIG-1')");
        jdbc.update("INSERT INTO pilots (version, transfer_key, name, description, registration)"
                + " VALUES (4, 'migration-pilot-two', 'Migration Pilot Two', 'Second pilot', 'MIG-2')");
        long pilotOne = jdbc.queryForObject(
                "SELECT id FROM pilots WHERE transfer_key = 'migration-pilot-one'", Long.class);
        long pilotTwo = jdbc.queryForObject(
                "SELECT id FROM pilots WHERE transfer_key = 'migration-pilot-two'", Long.class);
        jdbc.update("INSERT INTO models (version, transfer_key, pilot_id, name, status, type)"
                + " VALUES (5, 'migration-model', ?, 'Migration Model', 'READY', 'PLANE')", pilotOne);
        long modelId = jdbc.queryForObject(
                "SELECT id FROM models WHERE transfer_key = 'migration-model'", Long.class);
        jdbc.update("INSERT INTO model_pilots (model_id, pilot_id) VALUES (?, ?)", modelId, pilotOne);
        jdbc.update("INSERT INTO batteries (version, transfer_key, pilot_id, name, cell_count, capacity,"
                + " c_rating, cycles, purchase_date, status)"
                + " VALUES (6, 'migration-battery', ?, 'Migration Battery', 2, 2200.50, 35.00, 17,"
                + " DATE '2024-02-03', 'ACTIVE')", pilotOne);
        long batteryId = jdbc.queryForObject(
                "SELECT id FROM batteries WHERE transfer_key = 'migration-battery'", Long.class);
        jdbc.update("INSERT INTO airfields (version, transfer_key, name, latitude, longitude)"
                + " VALUES (7, 'migration-airfield', 'Migration Field', 48.1, 14.8)");
        long airfieldId = jdbc.queryForObject(
                "SELECT id FROM airfields WHERE transfer_key = 'migration-airfield'", Long.class);
        jdbc.update("INSERT INTO charges (version, transfer_key, battery_id, charged_at, capacity_charged)"
                + " VALUES (8, 'migration-charge', ?, TIMESTAMP WITH TIME ZONE '2025-01-01 10:00:00+00:00',"
                + " 750.25)", batteryId);
        long chargeId = jdbc.queryForObject(
                "SELECT id FROM charges WHERE transfer_key = 'migration-charge'", Long.class);
        jdbc.update("INSERT INTO charge_cell_voltages (charge_id, cell_index, voltage) VALUES (?, 0, 3.710)",
                chargeId);
        jdbc.update("INSERT INTO charge_cell_voltages (charge_id, cell_index, voltage) VALUES (?, 1, 3.720)",
                chargeId);
        jdbc.update("INSERT INTO flights (version, transfer_key, pilot_id, airfield_id, model_id, takeoff_at,"
                + " duration_seconds, takeoff_landing_count, event)"
                + " VALUES (9, 'migration-flight', ?, ?, ?,"
                + " TIMESTAMP WITH TIME ZONE '2025-01-02 11:00:00+00:00', 300, 2, 'Migration flight')",
                pilotOne, airfieldId, modelId);
        long flightId = jdbc.queryForObject(
                "SELECT id FROM flights WHERE transfer_key = 'migration-flight'", Long.class);
        jdbc.update("INSERT INTO flight_batteries (flight_id, battery_id) VALUES (?, ?)", flightId, batteryId);
        jdbc.update("INSERT INTO comments (version, transfer_key, entity_type, entity_id, author_username,"
                + " text, created_at) VALUES (10, 'migration-comment', 'BATTERY', ?, 'legacy-author',"
                + " 'Legacy comment', TIMESTAMP WITH TIME ZONE '2025-01-03 12:00:00+00:00')", batteryId);
        jdbc.update("INSERT INTO audit_entries (version, transfer_key, entity_type, entity_id, actor_username,"
                + " action, summary, created_at) VALUES (11, 'migration-audit', 'BATTERY', ?, 'legacy-actor',"
                + " 'BATTERY_CHARGED', 'Legacy audit entry',"
                + " TIMESTAMP WITH TIME ZONE '2025-01-03 12:01:00+00:00')", batteryId);
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'BATTERY_PILOTS'",
                Integer.class));
        List<Map<String, Object>> originalBattery = jdbc.queryForList(
                "SELECT id, transfer_key, pilot_id, name, cell_count, capacity, c_rating, cycles,"
                        + " purchase_date, status FROM batteries WHERE id = ?", batteryId);
        List<Map<String, Object>> originalCharge = jdbc.queryForList(
                "SELECT id, transfer_key, battery_id, capacity_charged FROM charges WHERE id = ?",
                chargeId);
        List<Map<String, Object>> originalFlight = jdbc.queryForList(
                "SELECT id, transfer_key, pilot_id, airfield_id, model_id, duration_seconds, event, version"
                        + " FROM flights WHERE id = ?", flightId);
        List<Map<String, Object>> originalComment = jdbc.queryForList(
                "SELECT id, transfer_key, entity_type, entity_id, author_username, text, version"
                        + " FROM comments WHERE entity_type = 'BATTERY' AND entity_id = ?", batteryId);
        List<Map<String, Object>> originalAudit = jdbc.queryForList(
                "SELECT id, transfer_key, entity_type, entity_id, actor_username, action, summary, version"
                        + " FROM audit_entries WHERE entity_type = 'BATTERY' AND entity_id = ?", batteryId);

        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(FlightLogApplication.class)
                .web(WebApplicationType.SERVLET)
                .run("--server.port=0", "--spring.datasource.url=" + database,
                        "--spring.datasource.username=sa", "--spring.datasource.password=",
                        "--flightlog.bootstrap-admin.username=" + ADMIN_USERNAME,
                        "--flightlog.bootstrap-admin.password=" + ADMIN_PASSWORD,
                        "--spring.main.banner-mode=off")) {
            String base = baseUrl(context);
            String admin = login(base);
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM battery_pilots WHERE battery_id = ? AND pilot_id = ?",
                    Integer.class, batteryId, pilotOne));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM battery_pilots WHERE battery_id = ?", Integer.class, batteryId));
            assertEquals(originalBattery, jdbc.queryForList(
                    "SELECT id, transfer_key, pilot_id, name, cell_count, capacity, c_rating, cycles,"
                            + " purchase_date, status FROM batteries WHERE id = ?", batteryId));
            assertEquals(59, jdbc.queryForObject(
                    "SELECT health_score FROM batteries WHERE id = ?", Integer.class, batteryId));
            assertEquals("POOR", jdbc.queryForObject(
                    "SELECT health_status FROM batteries WHERE id = ?", String.class, batteryId));
            assertEquals("UNKNOWN", jdbc.queryForObject(
                    "SELECT health_trend FROM batteries WHERE id = ?", String.class, batteryId));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT health_algorithm_version FROM batteries WHERE id = ?", Integer.class, batteryId));
            assertEquals(59, jdbc.queryForObject(
                    "SELECT health_score FROM charges WHERE id = ?", Integer.class, chargeId));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT health_algorithm_version FROM charges WHERE id = ?", Integer.class, chargeId));

            String battery = get(base, admin, "/api/batteries/" + batteryId, 200);
            assertEquals(batteryId, ((Number) JsonPath.read(battery, "$.id")).longValue());
            assertEquals("Migration Battery", JsonPath.read(battery, "$.name"));
            assertEquals(17, ((Number) JsonPath.read(battery, "$.cycles")).intValue());
            assertEquals(2200.50, ((Number) JsonPath.read(battery, "$.capacity")).doubleValue(), 0.00001);
            assertEquals(59, ((Number) JsonPath.read(battery, "$.health.score")).intValue());
            assertEquals("POOR", JsonPath.read(battery, "$.health.status"));
            assertEquals("UNKNOWN", JsonPath.read(battery, "$.health.trend"));
            assertEquals(1, ((Number) JsonPath.read(battery, "$.pilots.length()")).intValue());
            assertEquals(pilotOne, ((Number) JsonPath.read(battery, "$.pilots[0].id")).longValue());
            assertEquals("Migration Pilot One", JsonPath.read(battery, "$.pilots[0].name"));
            assertEquals(List.of(batteryId), ((List<?>) JsonPath.read(
                    get(base, admin, "/api/flights/" + flightId, 200), "$.batteryIds")).stream()
                    .map(value -> ((Number) value).longValue()).toList());
            assertEquals("Migration flight", JsonPath.read(
                    get(base, admin, "/api/flights/" + flightId, 200), "$.event"));
            String charges = get(base, admin, "/api/batteries/" + batteryId + "/charges?size=100", 200);
            assertEquals(1, ((Number) JsonPath.read(charges, "$.content.length()")).intValue());
            assertEquals(750.25, ((Number) JsonPath.read(charges, "$.content[0].capacityCharged")).doubleValue(),
                    0.00001);
            assertEquals(List.of(3.71, 3.72), ((List<?>) JsonPath.read(
                    charges, "$.content[0].cellVoltages")).stream()
                    .map(value -> ((Number) value).doubleValue()).toList());
            assertEquals(59, ((Number) JsonPath.read(charges, "$.content[0].healthScore")).intValue());
            String comments = get(base, admin, "/api/batteries/" + batteryId + "/comments?size=100", 200);
            assertEquals(1, ((Number) JsonPath.read(comments, "$.content.length()")).intValue());
            assertEquals("Legacy comment", JsonPath.read(comments, "$.content[0].text"));
            String audit = get(base, admin, "/api/batteries/" + batteryId + "/audit?size=100", 200);
            assertTrue(((List<?>) JsonPath.read(audit, "$.content")).stream()
                    .map(entry -> (Map<?, ?>) entry)
                    .anyMatch(entry -> "BATTERY_CHARGED".equals(entry.get("action"))
                            && "Legacy audit entry".equals(entry.get("summary"))));

            String added = sendJson(base, admin, "POST", "/api/batteries/" + batteryId + "/pilots",
                    "{\"pilotId\":" + pilotTwo + "}", 200);
            assertEquals(2, ((Number) JsonPath.read(added, "$.pilots.length()")).intValue());
            assertEquals(pilotOne, ((Number) JsonPath.read(added, "$.pilots[0].id")).longValue());
            assertEquals(pilotTwo, ((Number) JsonPath.read(added, "$.pilots[1].id")).longValue());
            assertEquals("Migration Pilot Two", JsonPath.read(added, "$.pilots[1].name"));
            assertEquals(2L, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM battery_pilots WHERE battery_id = ?", Long.class, batteryId));
            assertEquals(originalCharge, jdbc.queryForList(
                    "SELECT id, transfer_key, battery_id, capacity_charged FROM charges WHERE id = ?",
                    chargeId));
            assertEquals(originalFlight, jdbc.queryForList(
                    "SELECT id, transfer_key, pilot_id, airfield_id, model_id, duration_seconds, event, version"
                            + " FROM flights WHERE id = ?", flightId));
            assertTrue(originalComment.stream().allMatch(row -> jdbc.queryForList(
                    "SELECT id, transfer_key, entity_type, entity_id, author_username, text, version"
                            + " FROM comments WHERE entity_type = 'BATTERY' AND entity_id = ?", batteryId)
                    .contains(row)));
            assertTrue(originalAudit.stream().allMatch(row -> jdbc.queryForList(
                    "SELECT id, transfer_key, entity_type, entity_id, actor_username, action, summary, version"
                            + " FROM audit_entries WHERE entity_type = 'BATTERY' AND entity_id = ?", batteryId)
                    .contains(row)));
            assertFalse(get(base, admin, "/api/batteries/" + batteryId, 200).contains("\"pilotId\""));
        }
    }

    private String baseUrl(ConfigurableApplicationContext application) {
        int port = ((ServletWebServerApplicationContext) application).getWebServer().getPort();
        return "http://127.0.0.1:" + port;
    }

    private String login(String base) throws Exception {
        String response = sendJson(base, null, "POST", "/api/auth/login",
                "{\"username\":\"" + ADMIN_USERNAME + "\",\"password\":\"" + ADMIN_PASSWORD + "\"}", 200);
        return JsonPath.read(response, "$.token");
    }

    private String get(String base, String token, String path, int expectedStatus) throws Exception {
        return send(base, token, "GET", path, null, expectedStatus);
    }

    private String sendJson(String base, String token, String method, String path, String body, int expectedStatus)
            throws Exception {
        return send(base, token, method, path, body, expectedStatus);
    }

    private String send(String base, String token, String method, String path, String body, int expectedStatus)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                .header("Accept", "application/json");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        HttpResponse<String> response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(expectedStatus, response.statusCode(), response.body());
        return response.body();
    }
}
