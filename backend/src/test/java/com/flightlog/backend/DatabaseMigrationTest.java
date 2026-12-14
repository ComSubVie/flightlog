package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flightlog.backend.config.DevDataSourceConfiguration;
import com.flightlog.backend.config.ProductionDataSourceConfiguration;
import com.zaxxer.hikari.HikariDataSource;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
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
            assertEquals("4", flyway.info().current().getVersion().getVersion());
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
    void laterMigrationPreservesValuesAndRelationships() {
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
        assertEquals(3, migrations(dataSource, null).migrate().migrationsExecuted);
        assertEquals(before, representativeState(jdbc));
        assertNull(jdbc.queryForObject("select aeroclub_club_id from airfields where id = 5", String.class));
        assertNull(jdbc.queryForObject(
                "select aeroclub_baseline_latitude from airfields where id = 5", Double.class));
        assertEquals("pending", jdbc.queryForObject("select review_marker from flights where id = 6", String.class));
        assertEquals(4, jdbc.queryForObject(
                "select count(*) from \"flyway_schema_history\" where \"version\" is not null and \"success\" = true",
                Integer.class));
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
        assertEquals(3, migrations(dataSource, null).migrate().migrationsExecuted);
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
        SpringApplication application = new SpringApplication(FlightLogApplication.class);
        application.setWebApplicationType(WebApplicationType.SERVLET);
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        application.setEnvironment(environment);
        return application.run("--server.port=0", "--spring.datasource.url=" + database,
                "--spring.main.banner-mode=off", "--logging.level.root=WARN");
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
                    t.airfield_type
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
