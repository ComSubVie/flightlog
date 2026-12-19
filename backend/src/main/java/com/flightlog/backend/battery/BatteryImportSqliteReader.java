package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.ApiException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class BatteryImportSqliteReader {
    private static final String MALFORMED =
            "Battery import SQLite file is malformed or contains unsupported values";
    private static final String UNSUPPORTED_SCHEMA = "Battery import SQLite file has an unsupported schema";
    private static final String KEY = "key";
    private static final String BATTERY_KEY = "battery_key";
    private static final List<String> TABLES = sorted("batteries", "battery_pilots",
            "battery_transfer_meta", "charges");
    private static final List<String> META_COLUMNS = sorted("format_version");
    private static final List<String> BATTERY_COLUMNS = sorted(KEY, "name", "cell_count", "capacity",
            "c_rating", "charge_c_rating", "max_discharge_c_rating", "manufacturer", "battery_type",
            "weight_grams", "cycles", "purchase_date", "status");
    private static final List<String> PILOT_COLUMNS = sorted(BATTERY_KEY, "pilot_key");
    private static final List<String> CHARGE_COLUMNS = sorted(KEY, BATTERY_KEY, "charged_at",
            "capacity_charged", "cell_voltages", "cell_resistances");

    public BatteryTransferDocument read(byte[] bytes) {
        Path file = null;
        try {
            file = Files.createTempFile("flightlog-battery-import-", ".sqlite");
            Files.write(file, bytes);
            try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath())) {
                validateSchema(connection);
                Map<String, List<String>> pilotKeys = readPilotKeys(connection);
                List<BatteryTransferDocument.BatteryRecord> batteries = readBatteries(connection, pilotKeys);
                List<BatteryTransferDocument.ChargeRecord> charges = readCharges(connection);
                return new BatteryTransferDocument(BatteryTransferDocument.FORMAT_VERSION, batteries, charges);
            }
        } catch (ApiException exception) {
            throw exception;
        } catch (SQLException | IOException exception) {
            throw ApiException.badRequest(MALFORMED);
        } finally {
            deleteQuietly(file);
        }
    }

    private void validateSchema(Connection connection) throws SQLException {
        require(readTableNames(connection).equals(TABLES), UNSUPPORTED_SCHEMA);
        validateColumns(connection, "battery_transfer_meta", META_COLUMNS);
        validateColumns(connection, "batteries", BATTERY_COLUMNS);
        validateColumns(connection, "battery_pilots", PILOT_COLUMNS);
        validateColumns(connection, "charges", CHARGE_COLUMNS);
        validateMeta(connection);
    }

    private List<String> readTableNames(Connection connection) throws SQLException {
        List<String> names = new ArrayList<>();
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("select name from sqlite_master "
                        + "where type = 'table' and name not like 'sqlite_%'")) {
            while (result.next()) {
                names.add(result.getString(1));
            }
        }
        names.sort(null);
        return names;
    }

    private void validateColumns(Connection connection, String table, List<String> expected)
            throws SQLException {
        List<String> names = new ArrayList<>();
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("pragma table_info(" + table + ")")) {
            while (result.next()) {
                names.add(result.getString("name"));
            }
        }
        names.sort(null);
        require(names.equals(expected), UNSUPPORTED_SCHEMA);
    }

    private void validateMeta(Connection connection) throws SQLException {
        Integer formatVersion = null;
        int rows = 0;
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("select format_version from battery_transfer_meta")) {
            while (result.next()) {
                rows++;
                formatVersion = BatteryImportPreviewQuery.parseDbInteger(result.getObject(1), true);
            }
        }
        require(rows == 1 && formatVersion != null
                && formatVersion == BatteryTransferDocument.FORMAT_VERSION, UNSUPPORTED_SCHEMA);
    }

    private Map<String, List<String>> readPilotKeys(Connection connection) throws SQLException {
        Map<String, List<String>> pilots = new LinkedHashMap<>();
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(
                        "select battery_key, pilot_key from battery_pilots")) {
            while (result.next()) {
                String batteryKey = result.getString(BATTERY_KEY);
                pilots.computeIfAbsent(batteryKey, key -> new ArrayList<>())
                        .add(result.getString("pilot_key"));
            }
        }
        return pilots;
    }

    private List<BatteryTransferDocument.BatteryRecord> readBatteries(Connection connection,
            Map<String, List<String>> pilotKeys) throws SQLException {
        List<BatteryTransferDocument.BatteryRecord> batteries = new ArrayList<>();
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("select key, name, cell_count, capacity, c_rating, "
                        + "charge_c_rating, max_discharge_c_rating, manufacturer, battery_type, weight_grams, "
                        + "cycles, purchase_date, status from batteries")) {
            while (result.next()) {
                String key = result.getString(KEY);
                batteries.add(readBattery(result, pilotKeys.remove(key)));
            }
        }
        require(pilotKeys.isEmpty(), UNSUPPORTED_SCHEMA);
        return batteries;
    }

    private BatteryTransferDocument.BatteryRecord readBattery(ResultSet result, List<String> pilotKeys)
            throws SQLException {
        List<String> assigned = pilotKeys == null ? new ArrayList<>() : pilotKeys;
        return new BatteryTransferDocument.BatteryRecord(
                result.getString(KEY),
                assigned,
                result.getString("name"),
                BatteryImportPreviewQuery.parseDbInteger(result.getObject("cell_count"), true),
                BatteryImportPreviewQuery.parseDbDecimal(result.getObject("capacity"), true),
                BatteryImportPreviewQuery.parseDbDecimal(result.getObject("c_rating"), false),
                BatteryImportPreviewQuery.parseDbDecimal(result.getObject("charge_c_rating"), false),
                BatteryImportPreviewQuery.parseDbDecimal(result.getObject("max_discharge_c_rating"), false),
                result.getString("manufacturer"),
                result.getString("battery_type"),
                BatteryImportPreviewQuery.parseDbDecimal(result.getObject("weight_grams"), false),
                BatteryImportPreviewQuery.parseDbInteger(result.getObject("cycles"), false),
                BatteryImportPreviewQuery.parseDateText(result.getString("purchase_date"), false),
                result.getString("status"));
    }

    private List<BatteryTransferDocument.ChargeRecord> readCharges(Connection connection) throws SQLException {
        List<BatteryTransferDocument.ChargeRecord> charges = new ArrayList<>();
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("select key, battery_key, charged_at, "
                        + "capacity_charged, cell_voltages, cell_resistances from charges")) {
            while (result.next()) {
                charges.add(new BatteryTransferDocument.ChargeRecord(
                        result.getString(KEY),
                        result.getString(BATTERY_KEY),
                        BatteryImportPreviewQuery.parseInstantText(result.getString("charged_at"), true),
                        BatteryImportPreviewQuery.parseDbDecimal(result.getObject("capacity_charged"), true),
                        BatteryImportPreviewQuery.parseDecimalArrayText(result.getString("cell_voltages"), false),
                        BatteryImportPreviewQuery.parseDecimalArrayText(result.getString("cell_resistances"),
                                true)));
            }
        }
        return charges;
    }

    private void require(boolean valid, String message) {
        if (!valid) {
            throw ApiException.badRequest(message);
        }
    }

    private void deleteQuietly(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // A temporary file cleanup failure does not change the import result.
        }
    }

    private static List<String> sorted(String... values) {
        List<String> result = new ArrayList<>(List.of(values));
        result.sort(null);
        return result;
    }
}
