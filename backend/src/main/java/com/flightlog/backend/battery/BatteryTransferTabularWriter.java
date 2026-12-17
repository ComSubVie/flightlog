package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class BatteryTransferTabularWriter {
    private static final int CELL_COUNT_COLUMN = 3;
    private static final int CAPACITY_COLUMN = 4;
    private static final int C_RATING_COLUMN = 5;
    private static final int CHARGE_C_RATING_COLUMN = 6;
    private static final int MAX_DISCHARGE_C_RATING_COLUMN = 7;
    private static final int WEIGHT_GRAMS_COLUMN = 10;
    private static final int CYCLES_COLUMN = 11;
    private static final int CAPACITY_CHARGED_COLUMN = 16;
    private static final String FILE_SIZE_MESSAGE = "Battery export exceeds the file size limit";
    private static final String EXPANDED_MESSAGE = "Battery export exceeds the expanded workbook limit";
    private static final String ENTRY_MESSAGE = "Battery export exceeds the ZIP entry limit";
    private static final String ROW_MESSAGE = "Battery export exceeds the worksheet row limit";
    private static final String XLSX_MEDIA_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String XML_DECLARATION = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>";
    private static final char MIN_XML_CHARACTER = 0x20;
    private static final int ALPHABET_SIZE = 26;
    private static final byte[] CSV_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final List<String> HEADERS = List.of(
            "batteryKey", "pilotKeys", "batteryName", "cellCount", "capacity", "cRating",
            "chargeCRating", "maxDischargeCRating", "manufacturer", "batteryType", "weightGrams",
            "cycles", "purchaseDate", "status", "chargeKey", "chargedAt", "capacityCharged",
            "cellVoltages", "cellResistances");
    private static final String NULL_LITERAL = "null";
    private static final String CELL_PREFIX = "<c r=\"";
    private static final Map<Character, String> JSON_ESCAPES = Map.of(
            '"', "\\\"", '\\', "\\\\", '\b', "\\b", '\f', "\\f", '\n', "\\n", '\r', "\\r", '\t', "\\t");
    private static final Map<Character, String> XML_ESCAPES = Map.of(
            '&', "&amp;", '<', "&lt;", '>', "&gt;", '"', "&quot;", '\'', "&apos;", '\r', "&#13;");

    public byte[] csv(BatteryTransferDocument document, boolean bom, BatteryTransferService.Limits limits) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (bom) {
            appendBounded(output, CSV_BOM, limits.fileBytes());
        }
        long rows = 0;
        rows = nextRow(rows, limits);
        appendCsvRow(output, HEADERS, limits.fileBytes());
        Map<String, List<BatteryTransferDocument.ChargeRecord>> charges = groupCharges(document.charges());
        for (BatteryTransferDocument.BatteryRecord battery : document.batteries()) {
            List<BatteryTransferDocument.ChargeRecord> batteryCharges =
                    charges.getOrDefault(battery.key(), List.of());
            if (batteryCharges.isEmpty()) {
                rows = nextRow(rows, limits);
                appendCsvRow(output, row(battery, null), limits.fileBytes());
            } else {
                for (BatteryTransferDocument.ChargeRecord charge : batteryCharges) {
                    rows = nextRow(rows, limits);
                    appendCsvRow(output, row(battery, charge), limits.fileBytes());
                }
            }
        }
        return output.toByteArray();
    }

    public byte[] xlsx(BatteryTransferDocument document, BatteryTransferService.Limits limits) {
        XlsxState state = new XlsxState(limits);
        String worksheet = worksheet(document, state);
        BoundedByteArrayOutputStream bytes = new BoundedByteArrayOutputStream(limits.fileBytes());
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            addWorkbookParts(zip, state);
            addEntry(zip, state, "xl/worksheets/sheet1.xml", worksheet, true);
            zip.finish();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not build battery workbook", exception);
        }
        return bytes.toByteArray();
    }

    private Map<String, List<BatteryTransferDocument.ChargeRecord>> groupCharges(
            List<BatteryTransferDocument.ChargeRecord> charges) {
        Map<String, List<BatteryTransferDocument.ChargeRecord>> grouped = new HashMap<>();
        for (BatteryTransferDocument.ChargeRecord charge : charges) {
            grouped.computeIfAbsent(charge.batteryKey(), key -> new ArrayList<>()).add(charge);
        }
        for (List<BatteryTransferDocument.ChargeRecord> batteryCharges : grouped.values()) {
            batteryCharges.sort(Comparator.comparing(BatteryTransferDocument.ChargeRecord::key));
        }
        return grouped;
    }

    private String worksheet(BatteryTransferDocument document, XlsxState state) {
        appendExpanded(state, worksheetPrefix());
        long rowNumber = nextRow(0, state.limits);
        appendHeaderRow(state, rowNumber, HEADERS);
        Map<String, List<BatteryTransferDocument.ChargeRecord>> charges = groupCharges(document.charges());
        for (BatteryTransferDocument.BatteryRecord battery : document.batteries()) {
            List<BatteryTransferDocument.ChargeRecord> batteryCharges =
                    charges.getOrDefault(battery.key(), List.of());
            if (batteryCharges.isEmpty()) {
                rowNumber = nextRow(rowNumber, state.limits);
                appendWorksheetRow(state, rowNumber, row(battery, null));
            } else {
                for (BatteryTransferDocument.ChargeRecord charge : batteryCharges) {
                    rowNumber = nextRow(rowNumber, state.limits);
                    appendWorksheetRow(state, rowNumber, row(battery, charge));
                }
            }
        }
        appendExpanded(state, "</sheetData></worksheet>");
        return state.worksheet.toString();
    }

    private void appendHeaderRow(XlsxState state, long rowNumber, List<String> values) {
        StringBuilder record = new StringBuilder("<row r=\"").append(rowNumber).append("\">");
        for (int column = 0; column < values.size(); column++) {
            appendTextCell(record, columnName(column + 1) + rowNumber, values.get(column));
        }
        record.append("</row>");
        appendExpanded(state, record);
    }

    private void appendWorksheetRow(XlsxState state, long rowNumber, List<String> values) {
        StringBuilder record = new StringBuilder("<row r=\"").append(rowNumber).append("\">");
        for (int column = 0; column < values.size(); column++) {
            appendCell(record, columnName(column + 1) + rowNumber, column, values.get(column));
        }
        record.append("</row>");
        appendExpanded(state, record);
    }

    private void appendCell(StringBuilder output, String reference, int column, String value) {
        if (value.isEmpty()) {
            output.append(CELL_PREFIX).append(reference).append("\"></c>");
        } else if (isNumericColumn(column)) {
            output.append(CELL_PREFIX).append(reference).append("\"><v>").append(value).append("</v></c>");
        } else {
            appendTextCell(output, reference, value);
        }
    }

    private void appendTextCell(StringBuilder output, String reference, String value) {
        if (value.isEmpty()) {
            output.append(CELL_PREFIX).append(reference).append("\"></c>");
        } else {
            output.append(CELL_PREFIX).append(reference).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                    .append(xmlEscape(value)).append("</t></is></c>");
        }
    }

    private boolean isNumericColumn(int column) {
        return switch (column) {
            case CELL_COUNT_COLUMN, CAPACITY_COLUMN, C_RATING_COLUMN, CHARGE_C_RATING_COLUMN,
                    MAX_DISCHARGE_C_RATING_COLUMN, WEIGHT_GRAMS_COLUMN, CYCLES_COLUMN,
                    CAPACITY_CHARGED_COLUMN -> true;
            default -> false;
        };
    }

    private List<String> row(BatteryTransferDocument.BatteryRecord battery,
            BatteryTransferDocument.ChargeRecord charge) {
        List<String> values = new ArrayList<>(HEADERS.size());
        values.add(battery.key());
        values.add(jsonStringArray(battery.pilotKeys()));
        values.add(battery.name());
        values.add(text(battery.cellCount()));
        values.add(decimal(battery.capacity()));
        values.add(decimal(battery.cRating()));
        values.add(decimal(battery.chargeCRating()));
        values.add(decimal(battery.maxDischargeCRating()));
        values.add(text(battery.manufacturer()));
        values.add(text(battery.batteryType()));
        values.add(decimal(battery.weightGrams()));
        values.add(text(battery.cycles()));
        values.add(text(battery.purchaseDate()));
        values.add(text(battery.status()));
        if (charge == null) {
            values.addAll(List.of("", "", "", "", ""));
        } else {
            values.add(charge.key());
            values.add(text(charge.chargedAt()));
            values.add(decimal(charge.capacityCharged()));
            values.add(jsonDecimalArray(charge.cellVoltages()));
            values.add(charge.cellResistances() == null ? "" : jsonDecimalArray(charge.cellResistances()));
        }
        return values;
    }

    private String text(Object value) {
        return value == null ? "" : value.toString();
    }

    private String decimal(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    private String jsonStringArray(List<String> values) {
        if (values == null) {
            return "";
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

    private String jsonDecimalArray(List<BigDecimal> values) {
        if (values == null) {
            return "";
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
            } else if (character < MIN_XML_CHARACTER) {
                escaped.append(String.format("\\u%04x", (int) character));
            } else {
                escaped.append(character);
            }
        }
        return escaped.append('"').toString();
    }

    private void appendCsvRow(ByteArrayOutputStream output, List<String> values, long limit) {
        StringBuilder row = new StringBuilder();
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                row.append(',');
            }
            row.append('"').append(protectFormula(values.get(index)).replace("\"", "\"\"")).append('"');
        }
        row.append("\r\n");
        appendBounded(output, row.toString().getBytes(StandardCharsets.UTF_8), limit);
    }

    private String protectFormula(String value) {
        if (value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        return isFormulaPrefix(first) ? "'" + value : value;
    }

    private boolean isFormulaPrefix(char character) {
        return character == '\'' || "=+-@".indexOf(character) >= 0
                || character == '\t' || character == '\r';
    }

    private void appendBounded(ByteArrayOutputStream output, byte[] bytes, long limit) {
        if (bytes.length > limit - output.size()) {
            throw ApiException.badRequest(FILE_SIZE_MESSAGE);
        }
        output.writeBytes(bytes);
    }

    private long nextRow(long currentRows, BatteryTransferService.Limits limits) {
        if (currentRows >= limits.worksheetRows()) {
            throw ApiException.badRequest(ROW_MESSAGE);
        }
        return currentRows + 1;
    }

    private void appendExpanded(XlsxState state, CharSequence content) {
        byte[] bytes = content.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > state.limits.expandedBytes() - state.expandedBytes) {
            throw ApiException.badRequest(EXPANDED_MESSAGE);
        }
        state.expandedBytes += bytes.length;
        state.worksheet.append(content);
    }

    private void addWorkbookParts(ZipOutputStream zip, XlsxState state) throws IOException {
        addEntry(zip, state, "[Content_Types].xml", contentTypesXml(), false);
        addEntry(zip, state, "_rels/.rels", rootRelationshipsXml(), false);
        addEntry(zip, state, "xl/workbook.xml", workbookXml(), false);
        addEntry(zip, state, "xl/_rels/workbook.xml.rels", workbookRelationshipsXml(), false);
    }

    private void addEntry(ZipOutputStream zip, XlsxState state, String name, String content,
            boolean alreadyCounted) throws IOException {
        if (state.entryCount >= state.limits.zipEntries()) {
            throw ApiException.badRequest(ENTRY_MESSAGE);
        }
        state.entryCount += 1;
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        if (!alreadyCounted) {
            if (bytes.length > state.limits.expandedBytes() - state.expandedBytes) {
                throw ApiException.badRequest(EXPANDED_MESSAGE);
            }
            state.expandedBytes += bytes.length;
        }
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private String worksheetPrefix() {
        return XML_DECLARATION.replace("?>", " standalone=\"yes\"?>")
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>";
    }

    private String contentTypesXml() {
        return XML_DECLARATION
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" "
                + "ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" "
                + "ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "</Types>";
    }

    private String rootRelationshipsXml() {
        return XML_DECLARATION
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" "
                + "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" "
                + "Target=\"xl/workbook.xml\"/></Relationships>";
    }

    private String workbookXml() {
        return XML_DECLARATION
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"Battery data\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>";
    }

    private String workbookRelationshipsXml() {
        return XML_DECLARATION
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" "
                + "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" "
                + "Target=\"worksheets/sheet1.xml\"/></Relationships>";
    }

    private String columnName(int column) {
        StringBuilder result = new StringBuilder();
        for (int current = column; current > 0; current = (current - 1) / ALPHABET_SIZE) {
            result.insert(0, (char) ('A' + (current - 1) % ALPHABET_SIZE));
        }
        return result.toString();
    }

    private String xmlEscape(String value) {
        StringBuilder escaped = new StringBuilder();
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            String replacement = XML_ESCAPES.get(character);
            if (replacement != null) {
                escaped.append(replacement);
            } else if (character == '\t' || character == '\n' || character == '\r'
                    || character >= MIN_XML_CHARACTER) {
                escaped.append(character);
            }
        }
        return escaped.toString();
    }

    private static final class XlsxState {
        private final BatteryTransferService.Limits limits;
        private final StringBuilder worksheet = new StringBuilder();
        private long expandedBytes;
        private long entryCount;

        private XlsxState(BatteryTransferService.Limits limits) {
            this.limits = limits;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private final long maximum;

        private BoundedByteArrayOutputStream(long maximum) {
            this.maximum = maximum;
        }

        @Override
        public synchronized void write(int value) {
            check(1);
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            check(length);
            super.write(bytes, offset, length);
        }

        private void check(long amount) {
            if (amount > maximum - count) {
                throw ApiException.badRequest(FILE_SIZE_MESSAGE);
            }
        }
    }
}
