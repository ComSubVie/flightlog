package com.flightlog.backend.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.flightlog.backend.common.web.ApiException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

class FlightImportParserTest {
    private static final List<String> HEADERS = List.of("key", "pilotKey", "airfieldKey", "modelKey",
            "batteryKeys", "takeoffAt", "durationSeconds", "takeoffLandingCount", "event", "eventIsNull",
            "batteryConnectionMode", "pilotName", "airfieldName", "modelName", "batteryNames");

    @Test
    void acceptsUtf8BomLfCrLfAndReversesFormulaProtectionWithoutRemovingEmbeddedBom() {
        List<String> row = List.of("flight-1", "pilot-1", "field-1", "model-1", "[]",
                "2026-03-01T10:00:00Z", "42", "1", "'=literal\r\nline\uFEFF", "false", "SERIES",
                "Pilot", "Field", "Model", "[]");
        String text = "\uFEFF" + csvRow(HEADERS) + "\r\n" + csvRow(row);

        List<List<String>> rows = FlightImportParser.parse(text.getBytes(StandardCharsets.UTF_8), "csv");

        assertEquals(1, rows.size());
        assertEquals("=literal\r\nline\uFEFF", rows.getFirst().get(8));
    }

    @Test
    void rejectsMalformedUtf8HeadersQuotingAndRowWidths() {
        assertThrows(ApiException.class, () -> FlightImportParser.parse(new byte[] {(byte) 0xc3, 0x28}, "csv"));
        assertThrows(ApiException.class, () -> FlightImportParser.parse(
                csvRow(List.of("wrong")).getBytes(StandardCharsets.UTF_8), "csv"));
        assertThrows(ApiException.class, () -> FlightImportParser.parse(
                (csvRow(HEADERS) + "\n\"unfinished").getBytes(StandardCharsets.UTF_8), "csv"));
        assertThrows(ApiException.class, () -> FlightImportParser.parse(
                (csvRow(HEADERS) + "\n\"only-one\"").getBytes(StandardCharsets.UTF_8), "csv"));
    }

    @Test
    void acceptsExportedMinutePrecisionIsoInstantsButRequiresAnExplicitOffset() {
        FlightImportService.FlightData parsed = FlightImportRowParser.parse(List.of(
                "flight-1", "pilot-1", "field-1", "model-1", "[]", "2026-11-19T11:53Z",
                "42", "1", "", "true", "", "Pilot", "Field", "Model", "[]"));
        assertEquals(Instant.parse("2026-11-19T11:53:00Z"), parsed.takeoffAt());
        assertThrows(ApiException.class, () -> FlightImportRowParser.parse(List.of(
                "flight-1", "pilot-1", "field-1", "model-1", "[]", "2026-11-19T11:53",
                "42", "1", "", "true", "", "Pilot", "Field", "Model", "[]")));
    }

    @Test
    void enforcesTheInclusiveFileAndZipEntryLimitsBeforeParsingWorkbookContent() throws Exception {
        byte[] oversized = new byte[Math.toIntExact(FlightImportParser.FILE_LIMIT + 1)];
        assertThrows(ApiException.class, () -> FlightImportParser.parse(oversized, "xlsx"));
        assertThrows(ApiException.class, () -> FlightImportParser.parse(archiveWithEntries(257), "xlsx"));
        assertThrows(ApiException.class, () -> FlightImportParser.parse(archive("../outside.xml"), "xlsx"));
    }

    @Test
    void readsAnIndependentlyAuthoredInlineStringWorkbookAndRejectsFormulas() throws Exception {
        byte[] valid = workbook(false);
        List<List<String>> rows = FlightImportParser.parse(valid, "xlsx");
        assertEquals(1, rows.size());
        assertEquals("2026-03-01T10:00:00Z", rows.getFirst().get(5));
        assertEquals("42", rows.getFirst().get(6));
        assertEquals("false", rows.getFirst().get(9));

        assertThrows(ApiException.class, () -> FlightImportParser.parse(workbook(true), "xlsx"));
    }

    private byte[] workbook(boolean formula) throws Exception {
        StringBuilder header = new StringBuilder("<row r=\"1\">");
        for (int i = 0; i < HEADERS.size(); i++) {
            header.append(inlineCell(column(i) + "1", HEADERS.get(i)));
        }
        header.append("</row>");
        List<String> values = List.of("flight-1", "pilot-1", "field-1", "model-1", "[]",
                "2026-03-01T10:00:00Z", "42", "1", "", "false", "", "Pilot", "Field", "Model", "[]");
        StringBuilder data = new StringBuilder("<row r=\"2\">");
        for (int i = 0; i < values.size(); i++) {
            if (formula && i == 7) {
                data.append("<c r=\"H2\" t=\"n\"><f>1+1</f><v>2</v></c>");
            } else if (i == 6 || i == 7) {
                data.append("<c r=\"").append(column(i)).append("2\" t=\"n\"><v>")
                        .append(values.get(i)).append("</v></c>");
            } else if (i == 9) {
                data.append("<c r=\"").append(column(i)).append("2\" t=\"b\"><v>0</v></c>");
            } else {
                data.append(inlineCell(column(i) + "2", values.get(i)));
            }
        }
        data.append("</row>");
        String worksheet = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>"
                + header + data + "</sheetData></worksheet>";
        String contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/></Types>";
        String workbook = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"Flights\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>";
        String relationships = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" "
                + "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" "
                + "Target=\"worksheets/sheet1.xml\"/></Relationships>";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            add(zip, "[Content_Types].xml", contentTypes);
            add(zip, "_rels/.rels", relationships.replace("/worksheet\"", "/officeDocument\"")
                    .replace("worksheets/sheet1.xml", "xl/workbook.xml"));
            add(zip, "xl/workbook.xml", workbook);
            add(zip, "xl/_rels/workbook.xml.rels", relationships);
            add(zip, "xl/worksheets/sheet1.xml", worksheet);
        }
        return bytes.toByteArray();
    }

    private String inlineCell(String reference, String value) {
        return "<c r=\"" + reference + "\" t=\"inlineStr\"><is><t xml:space=\"preserve\">"
                + value.replace("&", "&amp;").replace("<", "&lt;") + "</t></is></c>";
    }

    private String column(int index) {
        return String.valueOf((char) ('A' + index));
    }

    private void add(ZipOutputStream zip, String name, String content) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private byte[] archiveWithEntries(int count) throws Exception {
        String[] names = new String[count];
        for (int index = 0; index < count; index++) {
            names[index] = "entry-" + index;
        }
        return archive(names);
    }

    private byte[] archive(String... names) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            for (String name : names) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write('x');
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private String csvRow(List<String> cells) {
        return cells.stream().map(value -> "\"" + value.replace("\"", "\"\"") + "\"")
                .collect(java.util.stream.Collectors.joining(","));
    }
}
