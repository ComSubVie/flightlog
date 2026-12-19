package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.ApiException;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class BatteryImportParser {
    private static final String FORMAT_JSON = "json";
    private static final String FORMAT_SQLITE = "sqlite";
    private static final int MAX_NAME_LENGTH = 120;
    private static final int MIN_CELL_COUNT = 1;
    private static final int MIN_CYCLES = 0;
    private static final BigDecimal MIN_BATTERY_AMOUNT = new BigDecimal("0.01");
    private static final Set<String> BATTERY_STATUSES = Set.of("ACTIVE", "RETIRED");
    private final BatteryImportJsonReader jsonReader;
    private final BatteryImportSqliteReader sqliteReader;

    public BatteryImportParser(BatteryImportJsonReader jsonReader, BatteryImportSqliteReader sqliteReader) {
        this.jsonReader = jsonReader;
        this.sqliteReader = sqliteReader;
    }

    public BatteryTransferDocument parse(byte[] bytes, String format) {
        BatteryTransferDocument document;
        if (FORMAT_JSON.equals(format)) {
            document = jsonReader.read(bytes);
        } else if (FORMAT_SQLITE.equals(format)) {
            document = sqliteReader.read(bytes);
        } else {
            throw ApiException.badRequest("format must be json or sqlite");
        }
        validate(document);
        return document;
    }

    static void validateAssignmentKeys(BatteryTransferDocument document, Map<String, List<Long>> assignments) {
        Set<String> keys = new HashSet<>();
        for (BatteryTransferDocument.BatteryRecord battery : document.batteries()) {
            keys.add(battery.key());
        }
        for (String key : assignments.keySet()) {
            require(keys.contains(key), "assignments must reference a battery key in the file");
        }
    }

    private static void validate(BatteryTransferDocument document) {
        require(document != null && document.formatVersion() == BatteryTransferDocument.FORMAT_VERSION,
                "Unsupported battery transfer format version");
        require(document.batteries() != null && document.charges() != null,
                "Battery transfer file is malformed");
        Map<String, BatteryTransferDocument.BatteryRecord> batteries = validateBatteries(document.batteries());
        validateCharges(document.charges(), batteries);
    }

    private static Map<String, BatteryTransferDocument.BatteryRecord> validateBatteries(
            List<BatteryTransferDocument.BatteryRecord> records) {
        Map<String, BatteryTransferDocument.BatteryRecord> batteries = new HashMap<>();
        for (BatteryTransferDocument.BatteryRecord battery : records) {
            validateBattery(battery);
            require(batteries.putIfAbsent(battery.key(), battery) == null,
                    "Battery transfer file contains duplicate battery keys");
        }
        return batteries;
    }

    private static void validateBattery(BatteryTransferDocument.BatteryRecord battery) {
        require(battery != null, "Battery record is malformed");
        BatteryImportPreviewQuery.requireKey(battery.key(), "Battery key is invalid");
        requireText(battery.name(), MAX_NAME_LENGTH, "Battery name is invalid");
        require(battery.cellCount() != null && battery.cellCount() >= MIN_CELL_COUNT,
                "Battery cell count is invalid");
        require(battery.capacity() != null && atLeast(battery.capacity(), MIN_BATTERY_AMOUNT),
                "Battery capacity is invalid");
        validateBatteryRatings(battery);
        validateBatteryDetails(battery);
        validatePilotKeys(battery.pilotKeys());
    }

    private static void validateBatteryRatings(BatteryTransferDocument.BatteryRecord battery) {
        require(battery.cRating() == null || atLeast(battery.cRating(), MIN_BATTERY_AMOUNT),
                "Battery rating is invalid");
        require(battery.chargeCRating() == null || atLeast(battery.chargeCRating(), MIN_BATTERY_AMOUNT),
                "Battery rating is invalid");
        require(battery.maxDischargeCRating() == null
                        || atLeast(battery.maxDischargeCRating(), MIN_BATTERY_AMOUNT),
                "Battery rating is invalid");
    }

    private static void validateBatteryDetails(BatteryTransferDocument.BatteryRecord battery) {
        require(battery.weightGrams() == null || battery.weightGrams().signum() > 0,
                "Battery weight is invalid");
        require(battery.cycles() == null || battery.cycles() >= MIN_CYCLES, "Battery cycles are invalid");
        require(battery.status() != null && BATTERY_STATUSES.contains(battery.status()),
                "Battery status is invalid");
    }

    private static void validatePilotKeys(List<String> pilotKeys) {
        require(pilotKeys != null, "Battery pilot keys are invalid");
        Set<String> seen = new HashSet<>();
        for (String key : pilotKeys) {
            BatteryImportPreviewQuery.requireKey(key, "Battery pilot key is invalid");
            require(seen.add(key), "Battery pilot keys must be unique");
        }
    }

    private static void validateCharges(List<BatteryTransferDocument.ChargeRecord> charges,
            Map<String, BatteryTransferDocument.BatteryRecord> batteries) {
        Set<String> keys = new HashSet<>();
        for (BatteryTransferDocument.ChargeRecord charge : charges) {
            validateCharge(charge, batteries);
            require(keys.add(charge.key()), "Battery transfer file contains duplicate charge keys");
        }
    }

    private static void validateCharge(BatteryTransferDocument.ChargeRecord charge,
            Map<String, BatteryTransferDocument.BatteryRecord> batteries) {
        require(charge != null, "Charge record is malformed");
        BatteryImportPreviewQuery.requireKey(charge.key(), "Charge key is invalid");
        BatteryImportPreviewQuery.requireKey(charge.batteryKey(), "Charge battery key is invalid");
        BatteryTransferDocument.BatteryRecord battery = batteries.get(charge.batteryKey());
        require(battery != null, "Charge battery key does not resolve");
        require(charge.chargedAt() != null, "Charge timestamp is invalid");
        require(charge.capacityCharged() != null && charge.capacityCharged().signum() > 0,
                "Charge capacity is invalid");
        validatePositiveDecimals(charge.cellVoltages(), false, "Charge voltages are invalid");
        validatePositiveDecimals(charge.cellResistances(), true, "Charge resistances are invalid");
        require(charge.cellVoltages().size() == battery.cellCount(),
                "Charge voltage count must match the battery cell count");
        require(charge.cellResistances() == null || charge.cellResistances().size() == battery.cellCount(),
                "Charge resistance count must match the battery cell count");
    }

    private static void validatePositiveDecimals(List<BigDecimal> values, boolean nullable, String message) {
        if (nullable && values == null) {
            return;
        }
        require(values != null && !values.isEmpty(), message);
        for (BigDecimal value : values) {
            require(value != null && value.signum() > 0, message);
        }
    }

    private static boolean atLeast(BigDecimal value, BigDecimal minimum) {
        return value.compareTo(minimum) >= 0;
    }

    private static void requireText(String value, int maximumLength, String message) {
        require(value != null && !value.isBlank() && value.length() <= maximumLength, message);
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw ApiException.badRequest(message);
        }
    }
}
