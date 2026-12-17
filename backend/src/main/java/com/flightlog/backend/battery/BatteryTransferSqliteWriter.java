package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.ApiException;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.List;

public final class BatteryTransferSqliteWriter {
    private static final String FILE_SIZE_MESSAGE = "Battery export exceeds the file size limit";
    private static final String INSERT_BATTERY = "insert into batteries (key, name, cell_count, capacity, "
            + "c_rating, charge_c_rating, max_discharge_c_rating, manufacturer, battery_type, weight_grams, "
            + "cycles, purchase_date, status) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    public byte[] write(BatteryTransferDocument document, long maxBytes) {
        Path file = null;
        Connection connection = null;
        try {
            file = Files.createTempFile("flightlog-battery-export-", ".sqlite");
            connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
            createSchema(connection);
            connection.setAutoCommit(false);
            insertMeta(connection, document.formatVersion());
            insertBatteries(connection, document.batteries());
            insertPilots(connection, document.batteries());
            insertCharges(connection, document.charges());
            connection.commit();
            connection.close();
            connection = null;
            long size = Files.size(file);
            if (size > maxBytes) {
                throw ApiException.badRequest(FILE_SIZE_MESSAGE);
            }
            return Files.readAllBytes(file);
        } catch (SQLException | IOException exception) {
            throw new IllegalStateException("Could not build battery SQLite export", exception);
        } finally {
            closeQuietly(connection);
            deleteQuietly(file);
        }
    }

    private void createSchema(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("pragma foreign_keys = on");
            statement.execute("create table battery_transfer_meta (format_version integer not null)");
            statement.execute("create table batteries (key text primary key, name text not null, "
                    + "cell_count integer not null, capacity text not null, c_rating text, charge_c_rating text, "
                    + "max_discharge_c_rating text, manufacturer text, battery_type text, weight_grams text, "
                    + "cycles integer, purchase_date text, status text not null)");
            statement.execute("create table battery_pilots (battery_key text not null references batteries(key), "
                    + "pilot_key text not null)");
            statement.execute("create table charges (key text primary key, "
                    + "battery_key text not null references batteries(key), charged_at text not null, "
                    + "capacity_charged text not null, cell_voltages text not null, cell_resistances text)");
        }
    }

    private void insertMeta(Connection connection, int formatVersion) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "insert into battery_transfer_meta (format_version) values (?)")) {
            statement.setInt(1, formatVersion);
            statement.executeUpdate();
        }
    }

    private void insertBatteries(Connection connection, List<BatteryTransferDocument.BatteryRecord> batteries)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_BATTERY)) {
            for (BatteryTransferDocument.BatteryRecord battery : batteries) {
                int index = 1;
                statement.setString(index++, battery.key());
                statement.setString(index++, battery.name());
                statement.setInt(index++, battery.cellCount());
                statement.setString(index++, decimalText(battery.capacity()));
                setText(statement, index++, decimalText(battery.cRating()));
                setText(statement, index++, decimalText(battery.chargeCRating()));
                setText(statement, index++, decimalText(battery.maxDischargeCRating()));
                setText(statement, index++, battery.manufacturer());
                setText(statement, index++, battery.batteryType());
                setText(statement, index++, decimalText(battery.weightGrams()));
                setInteger(statement, index++, battery.cycles());
                setText(statement, index++, battery.purchaseDate() == null ? null : battery.purchaseDate().toString());
                statement.setString(index, battery.status());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private void insertPilots(Connection connection, List<BatteryTransferDocument.BatteryRecord> batteries)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "insert into battery_pilots (battery_key, pilot_key) values (?, ?)")) {
            for (BatteryTransferDocument.BatteryRecord battery : batteries) {
                for (String pilotKey : battery.pilotKeys()) {
                    statement.setString(1, battery.key());
                    statement.setString(2, pilotKey);
                    statement.addBatch();
                }
            }
            statement.executeBatch();
        }
    }

    private void insertCharges(Connection connection, List<BatteryTransferDocument.ChargeRecord> charges)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "insert into charges (key, battery_key, charged_at, capacity_charged, cell_voltages, "
                        + "cell_resistances) values (?, ?, ?, ?, ?, ?)")) {
            for (BatteryTransferDocument.ChargeRecord charge : charges) {
                int index = 1;
                statement.setString(index++, charge.key());
                statement.setString(index++, charge.batteryKey());
                statement.setString(index++, charge.chargedAt().toString());
                statement.setString(index++, decimalText(charge.capacityCharged()));
                statement.setString(index++, jsonDecimalArray(charge.cellVoltages()));
                setText(statement, index, charge.cellResistances() == null
                        ? null : jsonDecimalArray(charge.cellResistances()));
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private String decimalText(BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }

    private String jsonDecimalArray(List<BigDecimal> values) {
        if (values == null) {
            return "[]";
        }
        StringBuilder result = new StringBuilder("[");
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                result.append(',');
            }
            result.append(values.get(index).toPlainString());
        }
        return result.append(']').toString();
    }

    private void setText(PreparedStatement statement, int index, String value) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.VARCHAR);
        } else {
            statement.setString(index, value);
        }
    }

    private void setInteger(PreparedStatement statement, int index, Integer value) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.INTEGER);
        } else {
            statement.setInt(index, value);
        }
    }

    private void closeQuietly(Connection connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (SQLException ignored) {
            // The temporary database is deleted after the response bytes are produced.
        }
    }

    private void deleteQuietly(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // A temporary file cleanup failure does not change the completed export.
        }
    }
}
