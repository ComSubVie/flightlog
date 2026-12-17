package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.ApiException;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public final class BatteryTransferJsonWriter {
    private static final String FILE_SIZE_MESSAGE = "Battery export exceeds the file size limit";
    private static final String NULL_LITERAL = "null";
    private static final Map<Character, String> JSON_ESCAPES = Map.of(
            '"', "\\\"", '\\', "\\\\", '\b', "\\b", '\f', "\\f", '\n', "\\n", '\r', "\\r", '\t', "\\t");
    private static final int MIN_PRINTABLE = 0x20;

    public byte[] write(BatteryTransferDocument document, long maxBytes) {
        BoundedOutput output = new BoundedOutput(maxBytes);
        output.append("{\"formatVersion\":");
        output.append(Integer.toString(document.formatVersion()));
        output.append(",\"batteries\":[");
        appendRecords(output, document.batteries(), this::appendBattery);
        output.append("],\"charges\":[");
        appendRecords(output, document.charges(), this::appendCharge);
        output.append("]}");
        return output.toByteArray();
    }

    private <T> void appendRecords(BoundedOutput output, List<T> records, RecordAppender<T> appender) {
        boolean first = true;
        for (T record : records) {
            if (!first) {
                output.append(",");
            }
            first = false;
            appender.append(output, record);
        }
    }

    private void appendBattery(BoundedOutput output, BatteryTransferDocument.BatteryRecord battery) {
        output.append("{\"key\":");
        output.append(jsonString(battery.key()));
        output.append(",\"pilotKeys\":");
        output.append(jsonStringArray(battery.pilotKeys()));
        output.append(",\"name\":");
        output.append(jsonString(battery.name()));
        output.append(",\"cellCount\":");
        output.append(number(battery.cellCount()));
        output.append(",\"capacity\":");
        output.append(decimal(battery.capacity()));
        output.append(",\"cRating\":");
        output.append(decimal(battery.cRating()));
        output.append(",\"chargeCRating\":");
        output.append(decimal(battery.chargeCRating()));
        output.append(",\"maxDischargeCRating\":");
        output.append(decimal(battery.maxDischargeCRating()));
        output.append(",\"manufacturer\":");
        output.append(jsonString(battery.manufacturer()));
        output.append(",\"batteryType\":");
        output.append(jsonString(battery.batteryType()));
        output.append(",\"weightGrams\":");
        output.append(decimal(battery.weightGrams()));
        output.append(",\"cycles\":");
        output.append(number(battery.cycles()));
        output.append(",\"purchaseDate\":");
        output.append(text(battery.purchaseDate()));
        output.append(",\"status\":");
        output.append(jsonString(battery.status()));
        output.append("}");
    }

    private void appendCharge(BoundedOutput output, BatteryTransferDocument.ChargeRecord charge) {
        output.append("{\"key\":");
        output.append(jsonString(charge.key()));
        output.append(",\"batteryKey\":");
        output.append(jsonString(charge.batteryKey()));
        output.append(",\"chargedAt\":");
        output.append(text(charge.chargedAt()));
        output.append(",\"capacityCharged\":");
        output.append(decimal(charge.capacityCharged()));
        output.append(",\"cellVoltages\":");
        output.append(decimalArray(charge.cellVoltages()));
        output.append(",\"cellResistances\":");
        output.append(decimalArray(charge.cellResistances()));
        output.append("}");
    }

    private String text(Object value) {
        return value == null ? NULL_LITERAL : jsonString(value.toString());
    }

    private String number(Integer value) {
        return value == null ? NULL_LITERAL : value.toString();
    }

    private String decimal(BigDecimal value) {
        return value == null ? NULL_LITERAL : value.toPlainString();
    }

    private String jsonStringArray(List<String> values) {
        if (values == null) {
            return NULL_LITERAL;
        }
        StringBuilder result = new StringBuilder("[");
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                result.append(',');
            }
            result.append(jsonString(values.get(index)));
        }
        return result.append(']').toString();
    }

    private String decimalArray(List<BigDecimal> values) {
        if (values == null) {
            return NULL_LITERAL;
        }
        StringBuilder result = new StringBuilder("[");
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                result.append(',');
            }
            result.append(decimal(values.get(index)));
        }
        return result.append(']').toString();
    }

    private String jsonString(String value) {
        if (value == null) {
            return NULL_LITERAL;
        }
        StringBuilder escaped = new StringBuilder("\"");
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            String replacement = JSON_ESCAPES.get(character);
            if (replacement != null) {
                escaped.append(replacement);
            } else if (character < MIN_PRINTABLE) {
                escaped.append(String.format("\\u%04x", (int) character));
            } else {
                escaped.append(character);
            }
        }
        return escaped.append('"').toString();
    }

    @FunctionalInterface
    private interface RecordAppender<T> {
        void append(BoundedOutput output, T record);
    }

    private static final class BoundedOutput {
        private final ByteArrayOutputStream output = new ByteArrayOutputStream();
        private final long maximum;

        private BoundedOutput(long maximum) {
            this.maximum = maximum;
        }

        private void append(String value) {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > maximum - output.size()) {
                throw ApiException.badRequest(FILE_SIZE_MESSAGE);
            }
            output.writeBytes(bytes);
        }

        private byte[] toByteArray() {
            return output.toByteArray();
        }
    }
}
