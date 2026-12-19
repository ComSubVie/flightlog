package com.flightlog.backend.battery;

import com.fasterxml.jackson.databind.JsonNode;
import com.flightlog.backend.common.web.ApiException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class BatteryImportJsonReader {
    private static final String MALFORMED =
            "Battery transfer JSON file is malformed or contains unsupported values";
    private static final String KEY = "key";
    private static final Set<String> ROOT_FIELDS = Set.of("formatVersion", "batteries", "charges");
    private static final Set<String> BATTERY_FIELDS = Set.of(KEY, "pilotKeys", "name", "cellCount",
            "capacity", "cRating", "chargeCRating", "maxDischargeCRating", "manufacturer", "batteryType",
            "weightGrams", "cycles", "purchaseDate", "status");
    private static final Set<String> CHARGE_FIELDS = Set.of(KEY, "batteryKey", "chargedAt",
            "capacityCharged", "cellVoltages", "cellResistances");

    public BatteryTransferDocument read(byte[] bytes) {
        JsonNode root = BatteryImportPreviewQuery.readJsonBytes(bytes);
        requireObject(root, ROOT_FIELDS);
        validateVersion(root);
        JsonNode batteriesNode = root.get("batteries");
        JsonNode chargesNode = root.get("charges");
        require(batteriesNode != null && batteriesNode.isArray(), MALFORMED);
        require(chargesNode != null && chargesNode.isArray(), MALFORMED);
        List<BatteryTransferDocument.BatteryRecord> batteries = new ArrayList<>();
        for (JsonNode node : batteriesNode) {
            batteries.add(readBattery(node));
        }
        List<BatteryTransferDocument.ChargeRecord> charges = new ArrayList<>();
        for (JsonNode node : chargesNode) {
            charges.add(readCharge(node));
        }
        return new BatteryTransferDocument(BatteryTransferDocument.FORMAT_VERSION, batteries, charges);
    }

    private void validateVersion(JsonNode root) {
        JsonNode version = root.get("formatVersion");
        require(version != null && version.isIntegralNumber() && version.canConvertToInt()
                && version.intValue() == BatteryTransferDocument.FORMAT_VERSION,
                "Unsupported battery transfer format version");
    }

    private BatteryTransferDocument.BatteryRecord readBattery(JsonNode node) {
        requireObject(node, BATTERY_FIELDS);
        String purchaseDate = nullableText(node, "purchaseDate");
        return new BatteryTransferDocument.BatteryRecord(
                requireText(node, KEY),
                readPilotKeys(node.get("pilotKeys")),
                requireText(node, "name"),
                requireInt(node, "cellCount"),
                requireDecimal(node, "capacity"),
                nullableDecimal(node, "cRating"),
                nullableDecimal(node, "chargeCRating"),
                nullableDecimal(node, "maxDischargeCRating"),
                nullableText(node, "manufacturer"),
                nullableText(node, "batteryType"),
                nullableDecimal(node, "weightGrams"),
                nullableInt(node, "cycles"),
                BatteryImportPreviewQuery.parseDateText(purchaseDate, false),
                requireText(node, "status"));
    }

    private BatteryTransferDocument.ChargeRecord readCharge(JsonNode node) {
        requireObject(node, CHARGE_FIELDS);
        return new BatteryTransferDocument.ChargeRecord(
                requireText(node, KEY),
                requireText(node, "batteryKey"),
                BatteryImportPreviewQuery.parseInstantText(requireText(node, "chargedAt"), true),
                requireDecimal(node, "capacityCharged"),
                decimalList(node.get("cellVoltages"), false),
                decimalList(node.get("cellResistances"), true));
    }

    private List<String> readPilotKeys(JsonNode node) {
        require(node != null && node.isArray(), MALFORMED);
        List<String> keys = new ArrayList<>();
        for (JsonNode element : node) {
            require(element != null && element.isTextual(), MALFORMED);
            keys.add(element.textValue());
        }
        return keys;
    }

    private List<BigDecimal> decimalList(JsonNode node, boolean nullable) {
        if (node == null || node.isNull()) {
            require(nullable, MALFORMED);
            return null;
        }
        require(node.isArray(), MALFORMED);
        List<BigDecimal> values = new ArrayList<>();
        for (JsonNode element : node) {
            require(element != null && element.isNumber(), MALFORMED);
            values.add(element.decimalValue());
        }
        return values;
    }

    private void requireObject(JsonNode node, Set<String> expected) {
        require(node != null && node.isObject(), MALFORMED);
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        require(names.equals(expected), MALFORMED);
    }

    private String requireText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        require(value != null && value.isTextual(), MALFORMED);
        return value.textValue();
    }

    private String nullableText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        require(value.isTextual(), MALFORMED);
        return value.textValue();
    }

    private BigDecimal requireDecimal(JsonNode node, String field) {
        JsonNode value = node.get(field);
        require(value != null && value.isNumber(), MALFORMED);
        return value.decimalValue();
    }

    private BigDecimal nullableDecimal(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        require(value.isNumber(), MALFORMED);
        return value.decimalValue();
    }

    private Integer requireInt(JsonNode node, String field) {
        JsonNode value = node.get(field);
        require(value != null && value.isIntegralNumber() && value.canConvertToInt(), MALFORMED);
        return value.intValue();
    }

    private Integer nullableInt(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        require(value.isIntegralNumber() && value.canConvertToInt(), MALFORMED);
        return value.intValue();
    }

    private void require(boolean valid, String message) {
        if (!valid) {
            throw ApiException.badRequest(message);
        }
    }
}
