package com.flightlog.backend.flight;

import static com.flightlog.backend.flight.FlightImportFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import com.flightlog.backend.common.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class FlightImportSafetyTest {
    private List<String> row(String event) {
        return List.of("flight", "pilot", "field", "model", "[]", "2026-03-01T10:00:00Z",
                "42", "1", event, "false", "PARALLEL", "Pilot", "Field", "Model", "[]");
    }

    @Test
    void flightMergeFormatRoundtripIndependentlyAuthoredSharedInlineAndCsvTextMatrix() throws Exception {
        List<String> events = List.of("", " \r\nquoted,\"雪\uFEFF\" ", "'literal", "''double",
                "=SUM(A1)", "+plus", "-minus", "@at", "\ttab", "\rcarriage", "'=literal-protection");
        for (String event : events) {
            List<String> expected = row(event);
            for (boolean bom : List.of(false, true)) {
                assertEquals(List.of(expected), FlightImportParser.parse(csv(List.of(expected), bom), "csv"));
            }
            for (boolean shared : List.of(false, true)) {
                var parsed = FlightImportParser.parse(zip(workbook(List.of(expected), shared)), "xlsx");
                assertEquals(List.of(expected), parsed);
                assertEquals(event, FlightImportRowParser.parse(parsed.getFirst()).event());
            }
        }
    }

    @Test
    void flightMergeValidationRejectsIndependentMalformedWorkbooks() throws Exception {
        List<Consumer<Map<String, byte[]>>> corruptions = List.of(
                parts -> parts.remove("_rels/.rels"),
                parts -> parts.remove("xl/_rels/workbook.xml.rels"),
                parts -> parts.remove("xl/workbook.xml"),
                parts -> replace(parts, "xl/_rels/workbook.xml.rels", "worksheets/sheet1.xml", "missing.xml"),
                parts -> replace(parts, "xl/_rels/workbook.xml.rels", "Id=\"sheet\"", "Id=\"\""),
                parts -> replace(parts, "xl/_rels/workbook.xml.rels", "Target=", "TargetMode=\"External\" Target="),
                parts -> replace(parts, "xl/workbook.xml", "name=\"Flights\"", "name=\"Other\""),
                parts -> replace(parts, SHEET, "durationSeconds", "event"),
                parts -> replace(parts, SHEET, "<c r=\"G2\" t=\"n\"><v>42.0</v>",
                        "<c r=\"G2\" t=\"n\"><f>1+41</f><v>42.0</v>"),
                parts -> replace(parts, SHEET, "<c r=\"G2\" t=\"n\"><v>42.0</v>",
                        "<c r=\"G2\" t=\"e\"><v>42</v>"),
                parts -> replace(parts, SHEET, "<c r=\"J2\" t=\"b\"><v>0</v>",
                        "<c r=\"J2\" t=\"n\"><v>0</v>"),
                parts -> replace(parts, SHEET, "r=\"H2\"", "r=\"G2\""),
                parts -> replace(parts, SHEET, "2026-03-01T10:00:00Z", "46200"),
                parts -> replace(parts, SHEET, NS, "urn:not-spreadsheet"),
                parts -> put(parts, "xl/vbaProject.bin", "macro"),
                parts -> put(parts, "xl/embeddings/object.bin", "OLE"),
                parts -> replace(parts, "[Content_Types].xml", "application/xml",
                        "application/vnd.ms-excel.sheet.macroEnabled.main+xml"),
                parts -> put(parts, "[Content_Types].xml", "<!DOCTYPE Types [<!ENTITY x SYSTEM "
                        + "\"file:///not-to-be-read\">]><Types>&x;</Types>"),
                parts -> replace(parts, SHEET, "<worksheet", "<!DOCTYPE worksheet [<!ENTITY x SYSTEM "
                        + "\"file:///not-to-be-read\">]><worksheet"),
                parts -> put(parts, "../escape", "bad"),
                parts -> put(parts, "/absolute", "bad"),
                parts -> put(parts, "C:/absolute", "bad"));
        int index = 0;
        for (Consumer<Map<String, byte[]>> corruption : corruptions) {
            Map<String, byte[]> parts = workbook(List.of(row("control")), false);
            corruption.accept(parts);
            byte[] bytes = zip(parts);
            ApiException error = assertThrows(ApiException.class, () -> {
                for (List<String> parsed : FlightImportParser.parse(bytes, "xlsx")) {
                    FlightImportRowParser.parse(parsed);
                }
            }, "corruption " + index++);
            assertEquals(400, error.getStatus().value());
        }
        var shared = workbook(List.of(row("control")), true);
        shared.remove("xl/sharedStrings.xml");
        assertThrows(ApiException.class, () -> FlightImportParser.parse(zip(shared), "xlsx"));
        var invalidIndex = workbook(List.of(row("control")), true);
        replace(invalidIndex, SHEET, "<v>14</v>", "<v>9999</v>");
        assertThrows(ApiException.class, () -> FlightImportParser.parse(zip(invalidIndex), "xlsx"));
        byte[] truncated = zip(workbook(List.of(row("control")), false));
        assertThrows(ApiException.class, () -> FlightImportParser.parse(
                Arrays.copyOf(truncated, truncated.length - 22), "xlsx"));
        // ZipOutputStream disallows duplicate names; patch equal-length local and central names independently.
        var duplicate = workbook(List.of(), false);
        put(duplicate, "duplicate-a.bin", "a");
        put(duplicate, "duplicate-b.bin", "b");
        byte[] duplicateBytes = zip(duplicate);
        replaceAscii(duplicateBytes, "duplicate-b.bin", "duplicate-a.bin");
        assertThrows(ApiException.class, () -> FlightImportParser.parse(duplicateBytes, "xlsx"));
    }

    @Test
    void flightMergeValidationRejectsMalformedCsvAndValuesWithoutDiscardingPopulatedInvalidRows() {
        String header = new String(csv(List.of(), false), StandardCharsets.UTF_8);
        for (String suffix : List.of("\"unfinished", "\"closed\"junk", "un\"quoted", "one,two", ",,,,,,,,,,,,,")) {
            byte[] bytes = (header + suffix).getBytes(StandardCharsets.UTF_8);
            assertThrows(ApiException.class, () -> {
                for (List<String> parsed : FlightImportParser.parse(bytes, "csv")) {
                    FlightImportRowParser.parse(parsed);
                }
            });
        }
        assertThrows(ApiException.class, () -> FlightImportParser.parse(
                ("\uFEFF\uFEFF" + header).getBytes(StandardCharsets.UTF_8), "csv"));
        for (var entry : Map.of(
                0, List.of("", "x".repeat(81)),
                4, List.of("[\"same\",\"same\"]", "[] []", "[1]"),
                5, List.of("46200", "2026-03-01T10:00:00"),
                6, List.of("0", "-1", "1.5", "2147483648"),
                7, List.of("0", "-1", "1.5", "2147483648"),
                9, List.of("1", "FALSE"),
                10, List.of("INVALID"),
                14, List.of("[] trailing", "{}")).entrySet()) {
            for (String value : entry.getValue()) {
                var invalid = new ArrayList<>(row("control"));
                invalid.set(entry.getKey(), value);
                assertThrows(ApiException.class, () -> FlightImportRowParser.parse(invalid));
            }
        }
        var invalidNull = new ArrayList<>(row("not null"));
        invalidNull.set(9, "true");
        assertThrows(ApiException.class, () -> FlightImportRowParser.parse(invalidNull));
        var nullEvent = new ArrayList<>(row(""));
        nullEvent.set(9, "true");
        assertNull(FlightImportRowParser.parse(nullEvent).event());
        assertEquals("", FlightImportRowParser.parse(row("")).event());
    }

    @Test
    void flightMergeLimitsCountActualExpandedBytesAndAllEntriesIncludingSkippedContent() throws Exception {
        Map<String, byte[]> parts = workbook(List.of(row("control")), false);
        long base = parts.values().stream().mapToLong(bytes -> bytes.length).sum();
        long padding = 128L * 1024 * 1024 - base;
        assertEquals(1, FlightImportParser.parse(zip(parts, padding, false), "xlsx").size());
        ApiException expanded = assertThrows(ApiException.class,
                () -> FlightImportParser.parse(zip(parts, padding + 1, false), "xlsx"));
        assertTrue(expanded.getMessage().contains("128 MiB"));
        for (int i = parts.size(); i < 255; i++) {
            put(parts, "ignored-" + i + ".bin", "x");
        }
        assertEquals(1, FlightImportParser.parse(zip(parts), "xlsx").size()); // 255 + padding entry
        put(parts, "one-too-many.bin", "x");
        ApiException entries = assertThrows(ApiException.class,
                () -> FlightImportParser.parse(zip(parts), "xlsx"));
        assertTrue(entries.getMessage().contains("256"));
    }

    @Test
    void flightMergeLimitsCountEveryEmptyWorksheetRowIncludingHeader() throws Exception {
        Map<String, byte[]> parts = workbook(List.of(), false);
        replace(parts, SHEET, "</sheetData>", "<row><c r=\"G2\" t=\"n\"/><c r=\"I2\" t=\"b\"/></row></sheetData>");
        assertEquals(List.of(), FlightImportParser.parse(zip(parts), "xlsx"), "typed empty cells are wholly empty");
        parts = workbook(List.of(), false);
        replace(parts, SHEET, "</sheetData>", "<row/>".repeat(1_048_575) + "</sheetData>");
        assertEquals(List.of(), FlightImportParser.parse(zip(parts), "xlsx"));
        replace(parts, SHEET, "</sheetData>", "<row/>" + "</sheetData>");
        byte[] tooManyRows = zip(parts);
        ApiException rows = assertThrows(ApiException.class, () -> FlightImportParser.parse(tooManyRows, "xlsx"));
        assertTrue(rows.getMessage().contains("1,048,576"));
    }

    private void replaceAscii(byte[] bytes, String from, String to) {
        byte[] source = from.getBytes(StandardCharsets.US_ASCII);
        byte[] target = to.getBytes(StandardCharsets.US_ASCII);
        for (int index = 0; index <= bytes.length - source.length; index++) {
            if (Arrays.equals(bytes, index, index + source.length, source, 0, source.length)) {
                System.arraycopy(target, 0, bytes, index, target.length);
            }
        }
    }
}
