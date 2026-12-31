package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flightlog.backend.config.DevDataSourceConfiguration;
import com.flightlog.backend.config.ProductionDataSourceConfiguration;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class DatabaseMigrationTest {
    @Test
    void freshDatabaseAppliesAllMigrationsAndHibernateValidates() {
        String database = databaseUrl();
        try (ConfigurableApplicationContext context = start(database)) {
            Flyway flyway = context.getBean(Flyway.class);
            assertEquals(0, flyway.info().pending().length);
            assertEquals(flyway.info().all().length, flyway.info().applied().length);
            assertEquals("15", flyway.info().current().getVersion().getVersion());
            assertEquals("validate", context.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto"));
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            assertEquals(1, jdbc.queryForObject(
                    "select count(*) from \"flyway_schema_history\" where \"version\" = '1' and \"success\" = true",
                    Integer.class));
            jdbc.execute("alter table pilots drop column description");
        }
        Exception failure = assertThrows(Exception.class, () -> {
            try (ConfigurableApplicationContext ignored = start(database)) {
                throw new AssertionError("Hibernate accepted a missing column");
            }
        });
        assertTrue(causeMessages(failure).contains("description"), causeMessages(failure));
    }

    @Test
    void laterMigrationPreservesValuesAndRelationships() throws Exception {
        String database = databaseUrl();
        DataSource dataSource = new DriverManagerDataSource(database, "sa", "");
        Flyway initial = migrations(dataSource, "1");
        assertEquals(1, initial.migrate().migrationsExecuted);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("insert into users (id, version, transfer_key, username, password_hash, role, session_epoch)"
                + " values (1, 3, 'user-key', 'pilot-one', 'synthetic-hash', 'PILOT', 17)");
        jdbc.update("insert into pilots (id, version, transfer_key, name, description, registration)"
                + " values (2, 4, 'pilot-key', 'Pilot One', 'Experienced pilot', 'REG-1')");
        jdbc.update("insert into pilot_managers values (2, 1)");
        jdbc.update("insert into models (id, version, transfer_key, pilot_id, name, status, type,"
                + " min_battery_capacity) values (3, 5, 'model-key', 2, 'Model One', 'READY', 'PLANE', '2200.50')");
        jdbc.update("insert into model_pilots values (3, 2)");
        jdbc.update("insert into batteries (id, version, transfer_key, pilot_id, name, cell_count, capacity, status)"
                + " values (4, 6, 'battery-key', 2, 'Battery One', 3, 2200.50, 'ACTIVE')");
        jdbc.update("insert into airfields (id, version, transfer_key, name, latitude, longitude, owner_pilot_id,"
                + " visibility) values (5, 7, 'field-key', 'Field One', 12.5, -34.5, 2, 'PRIVATE')");
        jdbc.update("insert into airfield_shared_pilots values (5, 2)");
        jdbc.update("insert into airfield_types values (5, 'INDOOR')");
        jdbc.update("insert into flights (id, version, transfer_key, pilot_id, airfield_id, model_id,"
                + " takeoff_at, duration_seconds, takeoff_landing_count, event, battery_connection_mode)"
                + " values (6, 8, 'flight-key', 2, 5, 3, timestamp with time zone '2025-03-04 05:06:07+00:00',"
                + " 600, 2, 'Synthetic flight', 'SERIES')");
        jdbc.update("insert into flight_batteries values (6, 4)");
        jdbc.update("insert into charges (id, version, transfer_key, battery_id, charged_at, capacity_charged)"
                + " values (7, 9, 'charge-key', 4, timestamp with time zone '2025-03-05 06:07:08+00:00', 1800)");
        jdbc.update("insert into charge_cell_voltages values (7, 0, 3.720)");
        jdbc.update("insert into comments (id, version, transfer_key, entity_type, entity_id,"
                + " author_username, text, created_at)"
                + " values (8, 10, 'comment-key', 'FLIGHT', 6, 'pilot-one', 'Synthetic migration comment',"
                + " timestamp with time zone '2025-03-06 07:08:09+00:00')");
        jdbc.update("insert into audit_entries (id, version, transfer_key, entity_type, entity_id,"
                + " actor_username, action, summary, created_at)"
                + " values (9, 11, 'audit-key', 'FLIGHT', 6, 'pilot-one', 'SYNTHETIC_MIGRATION',"
                + " 'Synthetic migration audit', timestamp with time zone '2025-03-06 07:08:10+00:00')");
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update users set role = 'INVALID' where id = 1"));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("insert into pilot_managers values (2, 1)"));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("insert into flight_batteries values (6, 999)"));
        Map<String, Object> before = representativeState(jdbc);
        assertEquals("Pilot One", before.get("PILOT_NAME"));
        assertEquals("2200.50", before.get("MIN_BATTERY_CAPACITY"));
        assertEquals("Synthetic flight", before.get("EVENT"));
        assertEquals(6L, ((Number) before.get("FLIGHT_ID")).longValue());
        assertEquals(4L, ((Number) before.get("BATTERY_ID")).longValue());
        assertEquals(14, migrations(dataSource, null).migrate().migrationsExecuted);
        assertEquals(before, representativeState(jdbc));
        assertEquals(java.util.Set.of("ID", "VERSION", "TRANSFER_KEY", "TARGET_TYPE", "TARGET_ID", "KIND",
                "FILENAME", "CONTENT_TYPE", "SIZE_BYTES", "CONTENT"),
                new java.util.HashSet<>(jdbc.queryForList(
                        "select column_name from information_schema.columns where table_name = 'ATTACHMENTS'",
                        String.class)),
                "attachments table exposes the required columns");
        assertEquals(java.util.List.of("TARGET_TYPE", "TARGET_ID"), jdbc.queryForList(
                "select column_name from information_schema.index_columns where table_name = 'ATTACHMENTS'"
                        + " and index_name = 'IDX_ATTACHMENTS_TARGET' order by ordinal_position",
                String.class), "attachments target index covers target_type and target_id");
        java.util.Set<String> tables = new java.util.HashSet<>(jdbc.queryForList(
                "select lower(table_name) from information_schema.tables where table_schema = 'PUBLIC'",
                String.class));
        assertTrue(tables.containsAll(java.util.List.of("users", "pilots", "pilot_managers", "models",
                "model_pilots", "batteries", "airfields", "airfield_types", "airfield_shared_pilots", "flights",
                "flight_batteries", "charges", "charge_cell_voltages", "charge_cell_resistances",
                "maintenance_entries", "model_images", "comments", "audit_entries", "pilot_images",
                "battery_pilots", "attachments", "saved_views", "user_preferences")),
                "migration preserves every existing table and adds attachments and saved views");
        jdbc.update("insert into attachments (id, version, transfer_key, target_type, target_id, kind, filename,"
                + " content_type, size_bytes, content) values (91, 0, 'attachment-key', 'FLIGHT', 6, 'TELEMETRY',"
                + " 'log.txt', 'text/plain', 2, X'0102')");
        assertTrue(java.util.Arrays.equals(new byte[] {1, 2}, jdbc.queryForObject(
                "select content from attachments where id = 91", byte[].class)));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into attachments (id, version, transfer_key, target_type, target_id, kind, filename,"
                        + " content_type, size_bytes, content) values (92, 0, 'bad-target', 'PILOT', 6,"
                        + " 'TELEMETRY', 'log.txt', 'text/plain', 1, X'01')"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into attachments (id, version, transfer_key, target_type, target_id, kind, filename,"
                        + " content_type, size_bytes, content) values (93, 0, 'bad-kind', 'FLIGHT', 6,"
                        + " 'DOCUMENT', 'log.txt', 'text/plain', 1, X'01')"));
        jdbc.update("delete from attachments where id = 91");
        assertEquals(java.util.Set.of("ID", "VERSION", "TRANSFER_KEY", "USER_ID", "KIND", "NAME", "FILTERS"),
                new java.util.HashSet<>(jdbc.queryForList(
                        "select column_name from information_schema.columns where table_name = 'SAVED_VIEWS'",
                        String.class)),
                "saved_views table exposes the required columns");
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from information_schema.table_constraints where table_name = 'SAVED_VIEWS'"
                        + " and constraint_type = 'UNIQUE'", Integer.class),
                "saved_views has a unique transfer key constraint");
        assertEquals("CASCADE", jdbc.queryForObject(
                "select delete_rule from information_schema.referential_constraints"
                        + " where constraint_name = 'FK_SAVED_VIEWS_USER'", String.class),
                "saved_views user foreign key cascades on delete");
        jdbc.update("insert into users (id, version, transfer_key, username, name, password_hash, role,"
                + " session_epoch) values (900, 0, 'cascade-user', 'cascade-user', 'Cascade user',"
                + " 'synthetic-hash', 'PILOT', 0)");
        jdbc.update("insert into saved_views (id, version, transfer_key, user_id, kind, name, filters)"
                + " values (901, 0, 'saved-view-key', 900, 'PILOTS', 'Cascade view', '{\"search\":\"Alpha\"}')");
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into saved_views (id, version, transfer_key, user_id, kind, name, filters)"
                        + " values (902, 0, 'saved-view-key', 900, 'MODELS', 'Duplicate key', '{}')"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into saved_views (id, version, transfer_key, user_id, kind, name, filters)"
                        + " values (903, 0, 'saved-view-bad-user', 999, 'PILOTS', 'Missing user', '{}')"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into saved_views (id, version, transfer_key, user_id, kind, name, filters)"
                        + " values (904, 0, 'saved-view-bad-kind', 900, 'CALENDAR', 'Bad kind', '{}')"));
        jdbc.update("delete from users where id = 900");
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from saved_views where id = 901", Integer.class),
                "deleting a user removes its saved views through the database cascade");
        assertEquals(java.util.Set.of("ID", "VERSION", "TRANSFER_KEY", "USER_ID", "THEME", "TIMEZONE"),
                new java.util.HashSet<>(jdbc.queryForList(
                        "select column_name from information_schema.columns where table_name = 'USER_PREFERENCES'",
                        String.class)),
                "user_preferences table exposes the required columns");
        assertEquals(2, jdbc.queryForObject(
                "select count(*) from information_schema.table_constraints where table_name = 'USER_PREFERENCES'"
                        + " and constraint_type = 'UNIQUE'", Integer.class),
                "user_preferences has unique transfer key and user constraints");
        assertEquals("CASCADE", jdbc.queryForObject(
                "select delete_rule from information_schema.referential_constraints"
                        + " where constraint_name = 'FK_USER_PREFERENCES_USER'", String.class),
                "user_preferences user foreign key cascades on delete");
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from user_preferences where user_id = 1", Integer.class),
                "migration does not backfill preference rows for existing users");
        assertEquals(64, jdbc.queryForObject(
                "select character_maximum_length from information_schema.columns where table_name ="
                        + " 'USER_PREFERENCES' and column_name = 'TIMEZONE'", Integer.class),
                "user_preferences timezone is limited to 64 characters");
        jdbc.update("insert into users (id, version, transfer_key, username, name, password_hash, role,"
                + " session_epoch) values (910, 0, 'preference-user', 'preference-user', 'Preference user',"
                + " 'synthetic-hash', 'PILOT', 0)");
        jdbc.update("insert into user_preferences (id, version, transfer_key, user_id, theme, timezone)"
                + " values (911, 0, 'preference-key', 910, 'DARK', 'Europe/Vienna')");
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into user_preferences (id, version, transfer_key, user_id, theme, timezone)"
                        + " values (912, 0, 'preference-key', 910, 'LIGHT', 'UTC')"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into user_preferences (id, version, transfer_key, user_id, theme, timezone)"
                        + " values (913, 0, 'preference-user-duplicate', 910, 'LIGHT', 'UTC')"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into user_preferences (id, version, transfer_key, user_id, theme, timezone)"
                        + " values (914, 0, 'preference-bad-theme', 1, 'BLUE', 'UTC')"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into user_preferences (id, version, transfer_key, user_id, theme, timezone)"
                        + " values (915, 0, 'preference-missing-user', 999, 'LIGHT', 'UTC')"));
        jdbc.update("delete from users where id = 910");
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from user_preferences where id = 911", Integer.class),
                "deleting a user removes its preference row through the database cascade");
        for (String column : java.util.List.of("health_score", "health_status", "health_trend",
                "health_algorithm_version")) {
            assertEquals("YES", jdbc.queryForObject(
                    "select is_nullable from information_schema.columns where table_name = 'BATTERIES'"
                            + " and column_name = ?", String.class, column.toUpperCase(java.util.Locale.ROOT)),
                    column);
        }
        for (String column : java.util.List.of("health_score", "health_algorithm_version")) {
            assertEquals("YES", jdbc.queryForObject(
                    "select is_nullable from information_schema.columns where table_name = 'CHARGES'"
                            + " and column_name = ?", String.class, column.toUpperCase(java.util.Locale.ROOT)),
                    column);
        }
        for (String column : java.util.List.of("wingspan_mm", "length_mm", "weight_grams", "manufacturer",
                "source_url", "notes")) {
            assertEquals("YES", jdbc.queryForObject(
                    "select is_nullable from information_schema.columns where table_name = 'MODELS'"
                            + " and column_name = ?", String.class, column.toUpperCase(java.util.Locale.ROOT)),
                    column);
        }
        for (String column : java.util.List.of("purpose", "weather", "temperature_celsius", "wind_speed_kmh",
                "wind_gust_kmh", "wind_direction_degrees", "air_pressure_hpa", "humidity_percent",
                "sun_duration_seconds", "weather_category", "energy_used_wh", "fuel_used_ml",
                "motor_run_time_seconds")) {
            assertEquals("YES", jdbc.queryForObject(
                    "select is_nullable from information_schema.columns where table_name = 'FLIGHTS'"
                            + " and column_name = ?", String.class, column.toUpperCase(java.util.Locale.ROOT)),
                    column);
            assertNull(jdbc.queryForObject("select " + column + " from flights where id = 6", Object.class),
                    column + " is null for the preserved pre-migration flight");
        }
        Map<String, Object> upgradedModel = jdbc.queryForMap(
                "select name, status, type, min_battery_capacity, pilot_id from models where id = 3");
        assertEquals("Model One", upgradedModel.get("NAME"));
        assertEquals("READY", upgradedModel.get("STATUS"));
        assertEquals("PLANE", upgradedModel.get("TYPE"));
        assertEquals("2200.50", upgradedModel.get("MIN_BATTERY_CAPACITY"));
        assertEquals(2L, ((Number) upgradedModel.get("PILOT_ID")).longValue());
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from model_pilots where model_id = 3 and pilot_id = 2", Integer.class));
        assertNull(jdbc.queryForObject("select wingspan_mm from models where id = 3", Integer.class));
        assertNull(jdbc.queryForObject("select length_mm from models where id = 3", Integer.class));
        assertNull(jdbc.queryForObject("select weight_grams from models where id = 3", String.class));
        assertNull(jdbc.queryForObject("select manufacturer from models where id = 3", String.class));
        assertNull(jdbc.queryForObject("select source_url from models where id = 3", String.class));
        assertNull(jdbc.queryForObject("select notes from models where id = 3", String.class));
        jdbc.update("insert into models (id, version, transfer_key, pilot_id, name, status, type)"
                + " values (12, 0, 'retired-model-key', 2, 'Retired Model', 'RETIRED', 'PLANE')");
        jdbc.update("insert into model_pilots values (12, 2)");
        assertEquals("RETIRED", jdbc.queryForObject("select status from models where id = 12", String.class));
        assertEquals("READY", jdbc.queryForObject("select status from models where id = 3", String.class));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from model_pilots where model_id = 12 and pilot_id = 2", Integer.class));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into models (id, version, transfer_key, pilot_id, name, status, type)"
                        + " values (13, 0, 'invalid-model-key', 2, 'Invalid Model', 'FLYING', 'PLANE')"));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update models set status = 'FLYING' where id = 3"));
        assertEquals("READY", jdbc.queryForObject("select status from models where id = 3", String.class));
        assertNull(jdbc.queryForObject("select health_score from batteries where id = 4", Integer.class));
        assertNull(jdbc.queryForObject("select health_algorithm_version from charges where id = 7", Integer.class));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from battery_pilots where battery_id = 4 and pilot_id = 2", Integer.class));
        assertNull(jdbc.queryForObject("select aeroclub_club_id from airfields where id = 5", String.class));
        assertNull(jdbc.queryForObject(
                "select aeroclub_baseline_latitude from airfields where id = 5", Double.class));
        assertEquals("pending", jdbc.queryForObject("select review_marker from flights where id = 6", String.class));
        assertEquals(15, jdbc.queryForObject(
                "select count(*) from \"flyway_schema_history\" where \"version\" is not null and \"success\" = true",
                Integer.class));
        assertEquals(0L, jdbc.queryForObject("select count(*) from pilot_images", Long.class));
        jdbc.update("insert into pilot_images (id, version, transfer_key, pilot_id, content)"
                + " values (10, 0, 'image-key', 2, X'010203')");
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into pilot_images (id, version, transfer_key, pilot_id, content)"
                        + " values (11, 0, 'second-image-key', 2, X'040506')"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into pilot_images (id, version, transfer_key, pilot_id, content)"
                        + " values (12, 0, 'image-key', 999, X'070809')"));
        jdbc.update("delete from pilot_images where id = 10");
        assertEquals(0L, jdbc.queryForObject("select count(*) from pilot_images", Long.class));

        jdbc.update("update users set password_hash = ? where id = 1",
                new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder()
                        .encode("MigrationPilot2026!"));
        try (ConfigurableApplicationContext context = start(database, null, null,
                "--spring.flyway.locations=classpath:db/migration,classpath:db/test-migration")) {
            int port = ((ServletWebServerApplicationContext) context).getWebServer().getPort();
            String token = migrationLogin(port, "pilot-one", "MigrationPilot2026!");
            HttpResponse<byte[]> image = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/pilots/2/image"))
                            .header("Authorization", "Bearer " + token).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, image.statusCode());
            assertEquals("image/svg+xml", image.headers().firstValue("Content-Type").orElse(""));
            assertTrue(java.util.Arrays.equals(
                    new ClassPathResource("pilot-images/default.svg").getInputStream().readAllBytes(),
                    image.body()));
            HttpResponse<String> model = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/models/3"))
                            .header("Authorization", "Bearer " + token).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(200, model.statusCode(), model.body());
            JsonNode migratedModel = new ObjectMapper().readTree(model.body());
            for (String field : java.util.List.of("wingspanMm", "lengthMm", "weightGrams", "manufacturer",
                    "sourceUrl", "notes")) {
                assertTrue(migratedModel.has(field), "Migrated model response must include " + field);
                assertTrue(migratedModel.get(field).isNull(), "Migrated model " + field + " must be null");
            }
        }
    }

    @Test
    void accountMigrationBackfillsNamesAndKeepsEmailShapedUsernamesEmailFree() {
        String database = databaseUrl();
        DataSource dataSource = new DriverManagerDataSource(database, "sa", "");
        assertEquals(1, migrations(dataSource, "1").migrate().migrationsExecuted);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("insert into users (id, version, transfer_key, username, password_hash, role, session_epoch)"
                + " values (1, 0, 'legacy-normal', 'legacy-normal', 'synthetic-hash', 'PILOT', 0)");
        jdbc.update("insert into users (id, version, transfer_key, username, password_hash, role, session_epoch)"
                + " values (2, 0, 'legacy-email', 'legacy@example.org', 'synthetic-hash', 'ADMIN', 0)");
        assertEquals(14, migrations(dataSource, null).migrate().migrationsExecuted);
        assertEquals("legacy-normal", jdbc.queryForObject(
                "select name from users where username = 'legacy-normal'", String.class));
        assertNull(jdbc.queryForObject("select email from users where username = 'legacy-normal'", String.class));
        assertEquals("legacy@example.org", jdbc.queryForObject(
                "select name from users where username = 'legacy@example.org'", String.class));
        assertNull(jdbc.queryForObject("select email from users where username = 'legacy@example.org'",
                String.class));
    }

    @Test
    void productionUsesRequiredEnvironmentValuesWithoutH2Fallback() {
        Map<String, Object> values = Map.of(
                "SPRING_DATASOURCE_URL", "jdbc:postgresql://localhost:1/synthetic",
                "SPRING_DATASOURCE_USERNAME", "synthetic-user",
                "SPRING_DATASOURCE_PASSWORD", "synthetic-password");
        StandardEnvironment environment = productionEnvironment(values);
        DataSourceProperties properties = Binder.get(environment)
                .bind("spring.datasource", DataSourceProperties.class).get();
        assertEquals(values.get("SPRING_DATASOURCE_URL"), properties.getUrl());
        assertEquals(values.get("SPRING_DATASOURCE_USERNAME"), properties.getUsername());
        assertEquals(values.get("SPRING_DATASOURCE_PASSWORD"), properties.getPassword());
        assertEquals("org.postgresql.Driver", properties.getDriverClassName());
        assertEquals("org.hibernate.dialect.PostgreSQLDialect",
                environment.getRequiredProperty("spring.jpa.database-platform"));
        assertEquals("oid", environment.getRequiredProperty("spring.flyway.placeholders.image_type"));
        for (String variable : values.keySet()) {
            Map<String, Object> missing = new java.util.HashMap<>(values);
            missing.remove(variable);
            StandardEnvironment incomplete = productionEnvironment(missing);
            String property = switch (variable) {
                case "SPRING_DATASOURCE_URL" -> "spring.datasource.url";
                case "SPRING_DATASOURCE_USERNAME" -> "spring.datasource.username";
                default -> "spring.datasource.password";
            };
            Exception failure = assertThrows(IllegalArgumentException.class,
                    () -> incomplete.getRequiredProperty(property));
            assertTrue(causeMessages(failure).contains(variable), causeMessages(failure));
            Exception startupFailure = assertThrows(Exception.class, () -> {
                try (ConfigurableApplicationContext ignored = startProduction(missing)) {
                    throw new AssertionError("Production accepted a missing datasource variable");
                }
            });
            assertTrue(causeMessages(startupFailure).contains(
                    "Production requires environment variable " + variable), causeMessages(startupFailure));
            Map<String, Object> blank = new java.util.HashMap<>(values);
            blank.put(variable, "  ");
            Exception blankFailure = assertThrows(Exception.class, () -> {
                try (ConfigurableApplicationContext ignored = startProduction(blank)) {
                    throw new AssertionError("Production accepted a blank datasource variable");
                }
            });
            assertTrue(causeMessages(blankFailure).contains(
                    "Production requires environment variable " + variable), causeMessages(blankFailure));
        }
    }

    @Test
    void productionWithDevProfileSelectsPostgresDataSource() {
        Map<String, Object> values = Map.of(
                "SPRING_DATASOURCE_URL", "jdbc:postgresql://127.0.0.1:1/synthetic",
                "SPRING_DATASOURCE_USERNAME", "synthetic-user",
                "SPRING_DATASOURCE_PASSWORD", "synthetic-password");
        StandardEnvironment environment = productionEnvironment(values, "dev", "production");
        new ApplicationContextRunner()
                .withInitializer(context -> context.setEnvironment(environment))
                .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class))
                .withUserConfiguration(DevDataSourceConfiguration.class, ProductionDataSourceConfiguration.class)
                .run(context -> {
                    assertEquals(1, context.getBeansOfType(DataSource.class).size());
                    assertFalse(context.containsBean("devDataSource"));
                    DataSource selected = context.getBean(DataSource.class);
                    assertTrue(selected instanceof HikariDataSource);
                    HikariDataSource dataSource = (HikariDataSource) selected;
                    assertEquals(values.get("SPRING_DATASOURCE_URL"), dataSource.getJdbcUrl());
                    assertEquals(values.get("SPRING_DATASOURCE_USERNAME"), dataSource.getUsername());
                    assertEquals(values.get("SPRING_DATASOURCE_PASSWORD"), dataSource.getPassword());
                    assertEquals("org.postgresql.Driver", dataSource.getDriverClassName());
                });
    }

    private ConfigurableApplicationContext start(String database) {
        return start(database, null, null);
    }

    private ConfigurableApplicationContext start(String database, String adminUsername, String adminPassword,
            String... extraArguments) {
        SpringApplication application = new SpringApplication(FlightLogApplication.class);
        application.setWebApplicationType(WebApplicationType.SERVLET);
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        application.setEnvironment(environment);
        java.util.List<String> arguments = new java.util.ArrayList<>(java.util.List.of(
                "--server.port=0", "--spring.datasource.url=" + database,
                "--spring.main.banner-mode=off", "--logging.level.root=WARN"));
        if (adminUsername != null) {
            arguments.add("--flightlog.bootstrap-admin.username=" + adminUsername);
            arguments.add("--flightlog.bootstrap-admin.password=" + adminPassword);
        }
        arguments.addAll(java.util.List.of(extraArguments));
        return application.run(arguments.toArray(String[]::new));
    }

    private String migrationLogin(int port, String username, String password) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/auth/login"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}",
                                StandardCharsets.UTF_8))
                        .build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(200, response.statusCode(), response.body());
        JsonNode body = mapper.readTree(response.body());
        return body.path("token").asText();
    }

    private StandardEnvironment productionEnvironment(Map<String, Object> values) {
        return productionEnvironment(values, "production");
    }

    private StandardEnvironment productionEnvironment(Map<String, Object> values, String... profiles) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource("synthetic-env", values));
        environment.setActiveProfiles(profiles);
        ConfigDataEnvironmentPostProcessor.applyTo(environment);
        return environment;
    }

    private ConfigurableApplicationContext startProduction(Map<String, Object> values) {
        StandardEnvironment environment = productionEnvironment(values);
        SpringApplication application = new SpringApplication(FlightLogApplication.class);
        application.setEnvironment(environment);
        return application.run("--server.port=0", "--spring.main.banner-mode=off", "--logging.level.root=OFF");
    }

    private Flyway migrations(DataSource dataSource, String target) {
        var configuration = Flyway.configure().dataSource(dataSource)
                .locations("classpath:db/migration", "classpath:db/test-migration")
                .placeholders(Map.of("image_type", "blob"));
        if (target != null) {
            configuration.target(target);
        }
        return configuration.load();
    }

    private Map<String, Object> representativeState(JdbcTemplate jdbc) {
        return jdbc.queryForMap("""
                select f.id as flight_id, f.version as flight_version, f.transfer_key as flight_key,
                    f.takeoff_at, f.duration_seconds, f.takeoff_landing_count, f.event, f.battery_connection_mode,
                    p.id as pilot_id, p.name as pilot_name, p.description, p.registration,
                    u.id as user_id, u.username, u.password_hash, u.session_epoch,
                    m.id as model_id, m.name as model_name, m.status as model_status, m.type,
                    m.min_battery_capacity, a.id as field_id, a.name as field_name, a.latitude, a.longitude,
                    a.visibility, b.id as battery_id, b.name as battery_name, b.capacity,
                    c.id as charge_id, c.charged_at, c.capacity_charged, v.cell_index, v.voltage,
                    t.airfield_type,
                    (select cm.id from comments cm where cm.id = 8) as comment_id,
                    (select cm.version from comments cm where cm.id = 8) as comment_version,
                    (select cm.transfer_key from comments cm where cm.id = 8) as comment_key,
                    (select cm.entity_type from comments cm where cm.id = 8) as comment_entity_type,
                    (select cm.entity_id from comments cm where cm.id = 8) as comment_entity_id,
                    (select cm.author_username from comments cm where cm.id = 8) as comment_author,
                    (select cm.text from comments cm where cm.id = 8) as comment_text,
                    (select au.id from audit_entries au where au.id = 9) as audit_id,
                    (select au.version from audit_entries au where au.id = 9) as audit_version,
                    (select au.transfer_key from audit_entries au where au.id = 9) as audit_key,
                    (select au.entity_type from audit_entries au where au.id = 9) as audit_entity_type,
                    (select au.entity_id from audit_entries au where au.id = 9) as audit_entity_id,
                    (select au.actor_username from audit_entries au where au.id = 9) as audit_actor,
                    (select au.action from audit_entries au where au.id = 9) as audit_action,
                    (select au.summary from audit_entries au where au.id = 9) as audit_summary
                from flights f
                join pilots p on p.id = f.pilot_id
                join pilot_managers pm on pm.pilot_id = p.id
                join users u on u.id = pm.user_id
                join models m on m.id = f.model_id and m.pilot_id = p.id
                join model_pilots mp on mp.model_id = m.id and mp.pilot_id = p.id
                join airfields a on a.id = f.airfield_id and a.owner_pilot_id = p.id
                join airfield_shared_pilots asp on asp.airfield_id = a.id and asp.pilot_id = p.id
                join airfield_types t on t.airfield_id = a.id
                join flight_batteries fb on fb.flight_id = f.id
                join batteries b on b.id = fb.battery_id and b.pilot_id = p.id
                join charges c on c.battery_id = b.id
                join charge_cell_voltages v on v.charge_id = c.id
                where f.id = 6
                """);
    }

    private String databaseUrl() {
        return "jdbc:h2:mem:migration-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
    }

    private String causeMessages(Throwable failure) {
        StringBuilder messages = new StringBuilder();
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            messages.append(cause.getMessage()).append('\n');
        }
        return messages.toString();
    }
}
