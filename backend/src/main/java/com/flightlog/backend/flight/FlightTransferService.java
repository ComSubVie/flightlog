package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Produces complete, size-bounded flight-history downloads. */
@Service
public class FlightTransferService {
    private static final int PAGE_SIZE = 100;
    private static final int DURATION_SECONDS_INDEX = 6;
    private static final int EVENT_IS_NULL_INDEX = 8;
    private static final int ALPHABET_SIZE = 26;
    private static final char MIN_XML_CHARACTER = 0x20;
    private static final String FILE_SIZE_DESCRIPTION = "file size";
    private static final String XLSX_FORMAT = "xlsx";
    private static final String CSV_FORMAT = "csv";
    private static final String XLSX_MEDIA_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String XML_DECLARATION = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>";
    private static final byte[] CSV_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final List<String> HEADERS = List.of("key", "pilotKey", "airfieldKey", "modelKey",
            "batteryKeys", "takeoffAt", "durationSeconds", "event", "eventIsNull", "batteryConnectionMode",
            "pilotName", "airfieldName", "modelName", "batteryNames");
    private static final Map<Character, String> JSON_ESCAPES = Map.of(
            '"', "\\\"", '\\', "\\\\", '\b', "\\b", '\f', "\\f", '\n', "\\n", '\r', "\\r", '\t', "\\t");
    private static final Map<Character, String> XML_ESCAPES = Map.of(
            '&', "&amp;", '<', "&lt;", '>', "&gt;", '"', "&quot;", '\'', "&apos;");
    private final FlightRepository flightRepository;

    public FlightTransferService(FlightRepository flightRepository) {
        this.flightRepository = flightRepository;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Download export(FlightListParameters filters, String format, boolean bom) {
        validateFormat(format, bom);
        validateFilterIds(filters);
        List<Flight> flights = loadFlights(FlightSpecifications.from(filters), XLSX_FORMAT.equals(format));
        byte[] content = CSV_FORMAT.equals(format) ? csv(flights, bom) : xlsx(flights);
        FlightExportLimits.requireAtMost(content.length, FlightExportLimits.MAX_FILE_BYTES, FILE_SIZE_DESCRIPTION);
        return new Download(content, mediaType(format), "flight-history." + format);
    }

    private void validateFormat(String format, boolean bom) {
        if (!CSV_FORMAT.equals(format) && !XLSX_FORMAT.equals(format)) {
            throw ApiException.badRequest("format must be csv or xlsx");
        }
        if (bom && !CSV_FORMAT.equals(format)) {
            throw ApiException.badRequest("bom is supported only for csv");
        }
    }

    private void validateFilterIds(FlightListParameters filters) {
        if (isInvalidId(filters.getPilotId()) || isInvalidId(filters.getModelId())
                || isInvalidId(filters.getAirfieldId()) || isInvalidId(filters.getBatteryId())) {
            throw ApiException.badRequest("Flight filter identifiers must be positive");
        }
    }

    private boolean isInvalidId(Long id) {
        return id != null && id < 1;
    }

    private List<Flight> loadFlights(Specification<Flight> specification, boolean enforceWorksheetLimit) {
        List<Flight> flights = new ArrayList<>();
        int pageNumber = 0;
        long worksheetRows = 1;
        Page<Flight> page;
        do {
            page = flightRepository.findAll(specification,
                    PageRequest.of(pageNumber++, PAGE_SIZE, Sort.by(Sort.Direction.ASC, "id")));
            if (enforceWorksheetLimit) {
                worksheetRows = FlightExportLimits.add(worksheetRows, page.getNumberOfElements(),
                        FlightExportLimits.MAX_WORKSHEET_ROWS, "worksheet row");
            }
            List<Long> ids = page.getContent().stream().map(Flight::getId).toList();
            flights.addAll(flightRepository.findWithAssociationsByIdIn(ids));
        } while (page.hasNext());
        flights.sort(Comparator.comparing(Flight::getId));
        return flights;
    }

    private String mediaType(String format) {
        return CSV_FORMAT.equals(format) ? "text/csv; charset=UTF-8" : XLSX_MEDIA_TYPE;
    }

    private byte[] csv(List<Flight> flights, boolean bom) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (bom) {
            output.writeBytes(CSV_BOM);
        }
        appendCsvRow(output, HEADERS);
        for (Flight flight : flights) {
            appendCsvRow(output, values(flight));
        }
        return output.toByteArray();
    }

    private void appendCsvRow(ByteArrayOutputStream output, List<String> values) {
        StringBuilder row = new StringBuilder();
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                row.append(',');
            }
            row.append('"').append(protectFormula(values.get(index)).replace("\"", "\"\"")).append('"');
        }
        row.append("\r\n");
        appendBounded(output, row.toString().getBytes(StandardCharsets.UTF_8), FlightExportLimits.MAX_FILE_BYTES);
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

    private byte[] xlsx(List<Flight> flights) {
        String worksheet = worksheet(flights);
        long expandedBytes = worksheet.getBytes(StandardCharsets.UTF_8).length
                + contentTypesXml().getBytes(StandardCharsets.UTF_8).length
                + rootRelationshipsXml().getBytes(StandardCharsets.UTF_8).length
                + workbookXml().getBytes(StandardCharsets.UTF_8).length
                + workbookRelationshipsXml().getBytes(StandardCharsets.UTF_8).length;
        FlightExportLimits.requireAtMost(expandedBytes, FlightExportLimits.MAX_EXPANDED_BYTES, "expanded workbook");
        ByteArrayOutputStream bytes = new BoundedByteArrayOutputStream();
        int[] entryCount = {0};
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            addWorkbookParts(zip, bytes, entryCount);
            addEntry(zip, bytes, entryCount, "xl/worksheets/sheet1.xml", worksheet);
            zip.finish();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not build flight workbook", exception);
        }
        FlightExportLimits.requireAtMost(bytes.size(), FlightExportLimits.MAX_FILE_BYTES, FILE_SIZE_DESCRIPTION);
        return bytes.toByteArray();
    }

    private String worksheet(List<Flight> flights) {
        StringBuilder worksheet = new StringBuilder();
        int[] expandedBytes = {0};
        appendBounded(worksheet, worksheetPrefix(), expandedBytes);
        appendRow(worksheet, 1, HEADERS, expandedBytes);
        int rowNumber = 2;
        for (Flight flight : flights) {
            appendFlightRow(worksheet, rowNumber++, flight, expandedBytes);
        }
        appendBounded(worksheet, "</sheetData></worksheet>", expandedBytes);
        return worksheet.toString();
    }

    private void appendFlightRow(StringBuilder output, int row, Flight flight, int[] expandedBytes) {
        StringBuilder record = new StringBuilder("<row r=\"").append(row).append("\">");
        List<String> fields = values(flight);
        for (int column = 0; column < fields.size(); column++) {
            appendFlightCell(record, row, column, fields.get(column));
        }
        record.append("</row>");
        appendBounded(output, record, expandedBytes);
    }

    private void appendFlightCell(StringBuilder output, int row, int column, String value) {
        String reference = columnName(column + 1) + row;
        if (column == DURATION_SECONDS_INDEX) {
            output.append("<c r=\"").append(reference).append("\"><v>").append(value).append("</v></c>");
        } else if (column == EVENT_IS_NULL_INDEX) {
            output.append("<c r=\"").append(reference).append("\" t=\"b\"><v>")
                    .append(Boolean.parseBoolean(value) ? "1" : "0").append("</v></c>");
        } else {
            appendInlineCell(output, reference, value);
        }
    }

    private void appendRow(StringBuilder output, int row, List<String> values, int[] expandedBytes) {
        StringBuilder record = new StringBuilder("<row r=\"").append(row).append("\">");
        for (int column = 0; column < values.size(); column++) {
            appendInlineCell(record, columnName(column + 1) + row, values.get(column));
        }
        record.append("</row>");
        appendBounded(output, record, expandedBytes);
    }

    private void appendInlineCell(StringBuilder output, String reference, String value) {
        output.append("<c r=\"").append(reference).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                .append(xmlEscape(value)).append("</t></is></c>");
    }

    private String worksheetPrefix() {
        return XML_DECLARATION.replace("?>", " standalone=\"yes\"?>")
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>";
    }

    private void addWorkbookParts(ZipOutputStream zip, ByteArrayOutputStream archive, int[] entryCount)
            throws IOException {
        addEntry(zip, archive, entryCount, "[Content_Types].xml", contentTypesXml());
        addEntry(zip, archive, entryCount, "_rels/.rels", rootRelationshipsXml());
        addEntry(zip, archive, entryCount, "xl/workbook.xml", workbookXml());
        addEntry(zip, archive, entryCount, "xl/_rels/workbook.xml.rels", workbookRelationshipsXml());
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
                + "<sheets><sheet name=\"Flights\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>";
    }

    private String workbookRelationshipsXml() {
        return XML_DECLARATION
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" "
                + "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" "
                + "Target=\"worksheets/sheet1.xml\"/></Relationships>";
    }

    private void addEntry(ZipOutputStream zip, ByteArrayOutputStream archive, int[] entryCount,
            String name, String content) throws IOException {
        entryCount[0] = (int) FlightExportLimits.add(entryCount[0], 1,
                FlightExportLimits.MAX_ZIP_ENTRIES, "ZIP entry");
        zip.putNextEntry(new ZipEntry(name));
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        zip.write(bytes);
        zip.closeEntry();
        FlightExportLimits.requireAtMost(archive.size(), FlightExportLimits.MAX_FILE_BYTES, FILE_SIZE_DESCRIPTION);
    }

    private List<String> values(Flight flight) {
        List<String> batteryKeys = flight.getBatteries().stream()
                .sorted(Comparator.comparing(item -> item.getTransferKey()))
                .map(item -> item.getTransferKey()).toList();
        List<String> batteryNames = flight.getBatteries().stream()
                .sorted(Comparator.comparing(item -> item.getTransferKey()))
                .map(item -> item.getName()).toList();
        return List.of(flight.getTransferKey(), flight.getPilot().getTransferKey(),
                flight.getAirfield().getTransferKey(), flight.getModel().getTransferKey(),
                jsonArray(batteryKeys), flight.getTakeoffAt().atOffset(ZoneOffset.UTC).toString()
                        .replace("+00:00", "Z"),
                flight.getDurationSeconds().toString(), flight.getEvent() == null ? "" : flight.getEvent(),
                Boolean.toString(flight.getEvent() == null),
                flight.getBatteryConnectionMode() == null ? "" : flight.getBatteryConnectionMode().name(),
                flight.getPilot().getName(), flight.getAirfield().getName(), flight.getModel().getName(),
                jsonArray(batteryNames));
    }

    private String jsonArray(List<String> strings) {
        return strings.stream().map(this::jsonString).collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    private String jsonString(String value) {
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
            } else if (character == '\t' || character == '\n' || character == '\r' || character >= MIN_XML_CHARACTER) {
                escaped.append(character);
            }
        }
        return escaped.toString();
    }

    private void appendBounded(ByteArrayOutputStream output, byte[] bytes, long limit) {
        FlightExportLimits.add(output.size(), bytes.length, limit, FILE_SIZE_DESCRIPTION);
        output.writeBytes(bytes);
    }

    private void appendBounded(StringBuilder output, CharSequence content, int[] expandedBytes) {
        int contentBytes = content.toString().getBytes(StandardCharsets.UTF_8).length;
        expandedBytes[0] = (int) FlightExportLimits.add(expandedBytes[0], contentBytes,
                FlightExportLimits.MAX_EXPANDED_BYTES, "expanded workbook");
        output.append(content);
    }

    public record Download(byte[] content, String mediaType, String filename) {
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        @Override
        public synchronized void write(int value) {
            FlightExportLimits.add(count, 1, FlightExportLimits.MAX_FILE_BYTES, FILE_SIZE_DESCRIPTION);
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            FlightExportLimits.add(count, length, FlightExportLimits.MAX_FILE_BYTES, FILE_SIZE_DESCRIPTION);
            super.write(bytes, offset, length);
        }
    }
}
