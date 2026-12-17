package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.airfield.AirfieldRepository;
import com.flightlog.backend.audit.AuditEntry;
import com.flightlog.backend.audit.AuditEntryRepository;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.battery.BatteryRepository;
import com.flightlog.backend.battery.BatteryStatus;
import com.flightlog.backend.battery.Charge;
import com.flightlog.backend.battery.ChargeRepository;
import com.flightlog.backend.comment.Comment;
import com.flightlog.backend.comment.CommentRepository;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.persistence.TransferIdentityBackfill;
import com.flightlog.backend.flight.Flight;
import com.flightlog.backend.flight.FlightRepository;
import com.flightlog.backend.maintenance.MaintenanceEntry;
import com.flightlog.backend.maintenance.MaintenanceRepository;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.model.AircraftModelRepository;
import com.flightlog.backend.model.ModelImage;
import com.flightlog.backend.model.ModelImageRepository;
import com.flightlog.backend.model.ModelStatus;
import com.flightlog.backend.model.ModelType;
import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import java.sql.Blob;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;

class TransferIdentityBackfillTest {
    private static final List<String> ENTITY_TABLES = List.of("users", "pilots", "models", "batteries", "airfields",
            "flights", "charges", "maintenance_entries", "model_images", "comments", "audit_entries");
    private static final List<String> BUSINESS_TABLES = List.of("users", "pilots", "models", "batteries", "airfields",
            "flights", "charges", "maintenance_entries", "model_images", "comments", "audit_entries",
            "pilot_managers", "model_pilots", "battery_pilots", "flight_batteries", "charge_cell_voltages",
            "charge_cell_resistances");

    @Test
    void backfillsEveryPersistedCollectionStablyAcrossRealRestartsWithoutChangingBusinessState() {
        String database = "transfer_identity_" + System.nanoTime();
        Map<String, List<Map<String, String>>> legacyBusinessState;

        try (ConfigurableApplicationContext context = start(database)) {
            seedLegacyRecords(context);
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            for (String table : ENTITY_TABLES) {
                jdbc.update("update " + table + " set transfer_key = null");
            }
            legacyBusinessState = businessState(jdbc);
            assertEquals(22, ENTITY_TABLES.stream().mapToLong(table ->
                    jdbc.queryForObject("select count(*) from " + table, Long.class)).sum());
        }

        Map<String, Map<Long, String>> firstBackfill;
        try (ConfigurableApplicationContext context = start(database)) {
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            firstBackfill = identities(jdbc);
            assertEquals(legacyBusinessState, businessState(jdbc));
        }

        try (ConfigurableApplicationContext context = start(database)) {
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            assertEquals(firstBackfill, identities(jdbc), "a real restart must retain each generated key");
            assertEquals(legacyBusinessState, businessState(jdbc),
                    "backfill may change only the new transfer_key field");
            context.getBean(TransferIdentityBackfill.class).run(null);
            assertEquals(firstBackfill, identities(jdbc), "repeated backfill must be a no-op");
            assertEquals(legacyBusinessState, businessState(jdbc));
        }
    }

    private ConfigurableApplicationContext start(String database) {
        SpringApplication application = new SpringApplication(FlightLogApplication.class);
        application.setWebApplicationType(WebApplicationType.SERVLET);
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        application.setEnvironment(environment);
        application.setDefaultProperties(Map.of(
                "spring.datasource.url",
                "jdbc:h2:mem:" + database + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
                "spring.jpa.hibernate.ddl-auto", "update",
                "server.port", "0",
                "spring.main.banner-mode", "off",
                "logging.level.root", "WARN"));
        return application.run();
    }

    private void seedLegacyRecords(ConfigurableApplicationContext context) {
        UserAccountRepository users = context.getBean(UserAccountRepository.class);
        PilotRepository pilots = context.getBean(PilotRepository.class);
        AircraftModelRepository models = context.getBean(AircraftModelRepository.class);
        BatteryRepository batteries = context.getBean(BatteryRepository.class);
        AirfieldRepository airfields = context.getBean(AirfieldRepository.class);
        FlightRepository flights = context.getBean(FlightRepository.class);

        UserAccount user = users.saveAndFlush(new UserAccount("synthetic-legacy-user", "synthetic-hash",
                UserRole.PILOT));
        UserAccount otherUser = users.saveAndFlush(new UserAccount("synthetic-second-legacy-user",
                "synthetic-second-hash", UserRole.VIEWER));
        Pilot pilot = new Pilot("Synthetic legacy pilot", null, null);
        pilot.getManagers().add(user);
        pilot = pilots.saveAndFlush(pilot);
        Pilot otherPilot = pilots.saveAndFlush(new Pilot("Synthetic second legacy pilot", null, null));

        AircraftModel model = models.saveAndFlush(new AircraftModel(pilot, "Synthetic legacy model",
                LocalDate.of(2024, 1, 2), ModelStatus.READY, ModelType.PLANE));
        AircraftModel otherModel = models.saveAndFlush(new AircraftModel(otherPilot, "Synthetic second legacy model",
                LocalDate.of(2024, 2, 3), ModelStatus.BUILDING, ModelType.DRONE));
        Battery battery = new Battery(pilot, "Synthetic legacy battery", 3, new java.math.BigDecimal("2200"),
                new java.math.BigDecimal("45"));
        battery.setPurchaseDate(LocalDate.of(2024, 2, 3));
        battery.initializeDevelopmentState(17, BatteryStatus.ACTIVE);
        battery = batteries.saveAndFlush(battery);
        Battery otherBattery = new Battery(otherPilot, "Synthetic second legacy battery", 4,
                new java.math.BigDecimal("3000"), new java.math.BigDecimal("50"));
        otherBattery.setPurchaseDate(LocalDate.of(2024, 3, 4));
        otherBattery = batteries.saveAndFlush(otherBattery);
        Airfield airfield = airfields.saveAndFlush(new Airfield("Synthetic legacy airfield", 12.5, -34.5));
        Airfield otherAirfield = airfields.saveAndFlush(
                new Airfield("Synthetic second legacy airfield", -12.5, 34.5));

        Flight flight = new Flight(pilot, airfield, model, java.util.Set.of(battery));
        flight.setFlightDetails(Instant.parse("2025-03-04T05:06:07Z"), 600, "synthetic historic flight", null);
        flight = flights.saveAndFlush(flight);
        Flight otherFlight = new Flight(otherPilot, otherAirfield, otherModel, java.util.Set.of(otherBattery));
        otherFlight.setFlightDetails(Instant.parse("2025-03-08T09:10:11Z"), 300,
                "synthetic second historic flight", null);
        otherFlight = flights.saveAndFlush(otherFlight);

        ChargeRepository charges = context.getBean(ChargeRepository.class);
        charges.saveAndFlush(new Charge(battery.getId(),
                Instant.parse("2025-03-05T06:07:08Z"), new java.math.BigDecimal("1800"),
                List.of(new java.math.BigDecimal("3.72"), new java.math.BigDecimal("3.71"),
                        new java.math.BigDecimal("3.73")),
                List.of(new java.math.BigDecimal("0.001"), new java.math.BigDecimal("0.002"),
                        new java.math.BigDecimal("0.003"))));
        charges.saveAndFlush(new Charge(otherBattery.getId(), Instant.parse("2025-03-09T10:11:12Z"),
                new java.math.BigDecimal("2400"), List.of(new java.math.BigDecimal("3.80"),
                        new java.math.BigDecimal("3.81"), new java.math.BigDecimal("3.82"),
                        new java.math.BigDecimal("3.83")), null));
        MaintenanceRepository maintenance = context.getBean(MaintenanceRepository.class);
        maintenance.saveAndFlush(new MaintenanceEntry(model, LocalDate.of(2025, 3, 6), false));
        maintenance.saveAndFlush(new MaintenanceEntry(otherModel, LocalDate.of(2025, 3, 10), true));
        ModelImageRepository images = context.getBean(ModelImageRepository.class);
        images.saveAndFlush(new ModelImage(model, new byte[] {1, 2, 3}));
        images.saveAndFlush(new ModelImage(otherModel, new byte[] {4, 5, 6}));
        CommentRepository comments = context.getBean(CommentRepository.class);
        comments.saveAndFlush(new Comment(EntityType.FLIGHT, flight.getId(), user.getUsername(),
                "synthetic historical comment", Instant.parse("2025-03-07T08:09:10Z")));
        comments.saveAndFlush(new Comment(EntityType.PILOT, otherPilot.getId(), otherUser.getUsername(),
                "synthetic second historical comment", Instant.parse("2025-03-11T12:13:14Z")));
        AuditEntryRepository audit = context.getBean(AuditEntryRepository.class);
        audit.saveAndFlush(new AuditEntry(EntityType.FLIGHT, flight.getId(), user.getUsername(),
                "SYNTHETIC_HISTORY", "Synthetic historical audit"));
        audit.saveAndFlush(new AuditEntry(EntityType.USER, otherUser.getId(), otherUser.getUsername(),
                "SYNTHETIC_SECOND_HISTORY", "Synthetic second historical audit"));
    }

    private Map<String, Map<Long, String>> identities(JdbcTemplate jdbc) {
        Map<String, Map<Long, String>> result = new LinkedHashMap<>();
        for (String table : ENTITY_TABLES) {
            Map<Long, String> tableKeys = new TreeMap<>();
            for (Map<String, Object> row : jdbc.queryForList("select id, transfer_key from " + table)) {
                Long id = ((Number) row.get("ID")).longValue();
                String key = (String) row.get("TRANSFER_KEY");
                assertNotNull(key, table + " key");
                assertFalse(key.isBlank(), table + " key");
                assertTrue(key.length() <= 80, table + " key length");
                assertNull(tableKeys.put(id, key), table + " numeric IDs must be unique");
            }
            assertTrue(tableKeys.size() >= 2, table + " must contain multiple synthetic legacy records");
            assertEquals(tableKeys.size(), tableKeys.values().stream().distinct().count(),
                    table + " keys must be unique within the collection");
            result.put(table, tableKeys);
        }
        return result;
    }

    private Map<String, List<Map<String, String>>> businessState(JdbcTemplate jdbc) {
        Map<String, List<Map<String, String>>> result = new LinkedHashMap<>();
        for (String table : BUSINESS_TABLES) {
            List<Map<String, String>> rows = jdbc.query("select * from " + table, resultSet -> {
                List<Map<String, String>> tableRows = new ArrayList<>();
                ResultSetMetaData metadata = resultSet.getMetaData();
                while (resultSet.next()) {
                    Map<String, String> row = new LinkedHashMap<>();
                    for (int column = 1; column <= metadata.getColumnCount(); column++) {
                        String name = metadata.getColumnLabel(column).toLowerCase(java.util.Locale.ROOT);
                        if (!"transfer_key".equals(name)) {
                            Object value = resultSet.getObject(column);
                            row.put(name, normalized(value));
                        }
                    }
                    tableRows.add(row);
                }
                return tableRows;
            });
            rows.sort(Comparator.comparing(Map::toString));
            result.put(table, rows);
        }
        return result;
    }

    private String normalized(Object value) throws SQLException {
        if (value instanceof byte[] bytes) {
            return Base64.getEncoder().encodeToString(bytes);
        }
        if (value instanceof Blob blob) {
            return Base64.getEncoder().encodeToString(blob.getBytes(1, (int) blob.length()));
        }
        return String.valueOf(value);
    }
}
