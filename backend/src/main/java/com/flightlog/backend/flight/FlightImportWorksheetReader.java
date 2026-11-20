package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/** Counts physical worksheet rows while streaming, without materializing empty rows or an XML DOM. */
final class FlightImportWorksheetReader {
    private static final String NAMESPACE = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final int ROW_LIMIT = 1_048_576;
    private static final int DURATION_COLUMN = 6;
    private static final int TAKEOFF_LANDING_COUNT_COLUMN = 7;
    private static final int LEGACY_NULL_EVENT_COLUMN = 8;
    private static final int NULL_EVENT_COLUMN = 9;
    private static final int HEADER_ROW = 1;

    private FlightImportWorksheetReader() {
    }

    static List<List<String>> read(byte[] bytes, List<String> strings) {
        try {
            XMLInputFactory factory = XMLInputFactory.newFactory();
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
            factory.setXMLResolver((publicId, systemId, base, namespace) -> {
                throw invalid();
            });
            XMLStreamReader reader = factory.createXMLStreamReader(new ByteArrayInputStream(bytes));
            try {
                return readDocument(reader, strings);
            } finally {
                reader.close();
            }
        } catch (XMLStreamException exception) {
            throw invalid();
        }
    }

    private static List<List<String>> readDocument(XMLStreamReader reader, List<String> strings)
            throws XMLStreamException {
        List<List<String>> rows = new ArrayList<>();
        List<String> path = new ArrayList<>();
        DocumentState state = new DocumentState(rows, path);
        while (reader.hasNext()) {
            int event = reader.next();
            rejectUnsafeEvent(event);
            if (event == XMLStreamConstants.START_ELEMENT) {
                readStartElement(reader, strings, state);
            } else if (event == XMLStreamConstants.END_ELEMENT) {
                path.removeLast();
            }
        }
        return rows;
    }

    private static void readStartElement(XMLStreamReader reader, List<String> strings, DocumentState state)
            throws XMLStreamException {
        requireNamespace(reader);
        state.path().add(reader.getLocalName());
        if (state.path().size() == 1 && !"worksheet".equals(state.path().getFirst())) {
            throw invalid();
        }
        if ("row".equals(reader.getLocalName())) {
            readWorksheetRow(reader, strings, state);
        }
    }

    private static void readWorksheetRow(XMLStreamReader reader, List<String> strings, DocumentState state)
            throws XMLStreamException {
        requireRowPath(state.path());
        state.incrementRowCount();
        requireRowLimit(state.rowCount());
        List<String> row = readRow(reader, strings, state.rowCount() == HEADER_ROW, state.legacy());
        if (state.rowCount() == HEADER_ROW) {
            state.setLegacy(isLegacyHeader(row));
        }
        retainRow(state.rows(), row, state.rowCount());
        state.path().removeLast();
    }

    private static void requireRowLimit(int count) {
        if (count > ROW_LIMIT) {
            throw ApiException.badRequest("Worksheet exceeds the 1,048,576-row limit");
        }
    }

    private static void retainRow(List<List<String>> rows, List<String> row, int count) {
        if (count == HEADER_ROW || !row.stream().allMatch(String::isEmpty)) {
            rows.add(row);
        }
    }

    private static void requireRowPath(List<String> path) {
        if (!path.equals(List.of("worksheet", "sheetData", "row"))) {
            throw invalid();
        }
    }

    private static List<String> readRow(XMLStreamReader reader, List<String> strings, boolean header, boolean legacy)
            throws XMLStreamException {
        List<CellText> cells = new ArrayList<>(Collections.nCopies(FlightImportParser.HEADERS.size(), null));
        boolean[] seen = new boolean[cells.size()];
        while (reader.hasNext()) {
            int event = reader.next();
            rejectUnsafeEvent(event);
            if (event == XMLStreamConstants.END_ELEMENT) {
                return rowValues(cells, strings, header, legacy);
            }
            if (event == XMLStreamConstants.START_ELEMENT) {
                requireNamespace(reader);
                if (!"c".equals(reader.getLocalName())) {
                    throw invalid();
                }
                int column = columnIndex(reader.getAttributeValue(null, "r"));
                requireColumn(column, seen);
                seen[column] = true;
                cells.set(column, readCell(reader));
            }
        }
        throw invalid();
    }

    private static List<String> rowValues(List<CellText> cells, List<String> strings, boolean header,
            boolean legacy) {
        if (!header && cells.stream().allMatch(cell -> cell == null || cell.content.isEmpty())) {
            return Collections.nCopies(cells.size(), "");
        }
        List<String> values = new ArrayList<>();
        for (int column = 0; column < cells.size(); column++) {
            CellText cell = cells.get(column);
            values.add(cell == null ? "" : cell.value(strings, header, column, legacy));
        }
        return values;
    }

    private static boolean isLegacyHeader(List<String> row) {
        return row.size() == FlightImportParser.HEADERS.size() && row.getLast().isEmpty()
                && row.subList(0, row.size() - 1).equals(FlightImportParser.LEGACY_HEADERS);
    }

    private static void requireColumn(int column, boolean[] seen) {
        if (column < 0 || column >= seen.length || seen[column]) {
            throw invalid();
        }
    }

    private static CellText readCell(XMLStreamReader reader) throws XMLStreamException {
        String type = reader.getAttributeValue(null, "t");
        CellText text = new CellText(type == null ? "" : type);
        while (reader.hasNext()) {
            int event = reader.next();
            rejectUnsafeEvent(event);
            if (event == XMLStreamConstants.START_ELEMENT) {
                requireNamespace(reader);
                text.open(reader.getLocalName());
            } else if (event == XMLStreamConstants.END_ELEMENT) {
                if ("c".equals(reader.getLocalName())) {
                    return text;
                }
                text.close();
            } else if (reader.isCharacters()) {
                text.append(reader.getText());
            }
        }
        throw invalid();
    }

    private static void requireNamespace(XMLStreamReader reader) {
        if (!NAMESPACE.equals(reader.getNamespaceURI())) {
            throw invalid();
        }
    }

    private static void rejectUnsafeEvent(int event) {
        if (event == XMLStreamConstants.DTD || event == XMLStreamConstants.ENTITY_REFERENCE) {
            throw invalid();
        }
    }

    private static int columnIndex(String reference) {
        if (reference == null || !reference.matches("[A-O][1-9][0-9]*")) {
            return -1;
        }
        return reference.charAt(0) - 'A';
    }

    private static ApiException invalid() {
        return ApiException.badRequest("Worksheet XML, schema, or cell value is invalid or unsafe");
    }

    private static final class CellText {
        private final String type;
        private final List<String> path = new ArrayList<>();
        private final StringBuilder content = new StringBuilder();
        private boolean scalar;

        private CellText(String type) {
            this.type = type;
        }

        private void open(String name) {
            path.add(name);
            if ("f".equals(name)) {
                throw ApiException.badRequest("Formula cells are not supported in flight imports");
            }
            if ("v".equals(name)) {
                if (scalar || path.size() != 1) {
                    throw invalid();
                }
                scalar = true;
            }
            String position = String.join("/", path);
            if (!position.startsWith("is/r/rPr")
                    && !List.of("v", "is", "is/t", "is/r", "is/r/t").contains(position)) {
                throw invalid();
            }
        }

        private void close() {
            path.removeLast();
        }

        private void append(String value) {
            if (!path.isEmpty() && ("v".equals(path.getLast()) || "t".equals(path.getLast()))) {
                content.append(value);
            }
        }

        private String value(List<String> strings, boolean header, int column, boolean legacy) {
            String value = content.toString();
            if (value.isEmpty() && type.isEmpty()) {
                return value;
            }
            if (header) {
                return text(value, strings);
            }
            if (isNumericColumn(column, legacy)) {
                return numericValue(value, column, legacy);
            }
            if (isNullEventColumn(column, legacy)) {
                return bool(value);
            }
            return text(value, strings);
        }

        private boolean isNumericColumn(int column, boolean legacy) {
            return column == DURATION_COLUMN || !legacy && column == TAKEOFF_LANDING_COUNT_COLUMN;
        }

        private String numericValue(String value, int column, boolean legacy) {
            if (!legacy && column == TAKEOFF_LANDING_COUNT_COLUMN && value.isEmpty()) {
                return value;
            }
            return numeric(value);
        }

        private boolean isNullEventColumn(int column, boolean legacy) {
            return legacy ? column == LEGACY_NULL_EVENT_COLUMN : column == NULL_EVENT_COLUMN;
        }

        private String numeric(String value) {
            if (!type.isEmpty() && !"n".equals(type)) {
                throw invalid();
            }
            try {
                return Integer.toString(new java.math.BigDecimal(value).intValueExact());
            } catch (NumberFormatException | ArithmeticException exception) {
                throw invalid();
            }
        }

        private String bool(String value) {
            if (!"b".equals(type) || !List.of("0", "1").contains(value)) {
                throw invalid();
            }
            return "1".equals(value) ? "true" : "false";
        }

        private String text(String value, List<String> strings) {
            if ("inlineStr".equals(type) && !scalar) {
                return value;
            }
            if ("s".equals(type) && scalar) {
                return sharedString(value, strings);
            }
            if (type.isEmpty() && value.isEmpty()) {
                return value;
            }
            throw invalid();
        }

        private String sharedString(String value, List<String> strings) {
            try {
                return strings.get(Integer.parseInt(value));
            } catch (RuntimeException exception) {
                throw invalid();
            }
        }
    }

    private static final class DocumentState {
        private final List<List<String>> rows;
        private final List<String> path;
        private int rowCount;
        private boolean legacy;

        private DocumentState(List<List<String>> rows, List<String> path) {
            this.rows = rows;
            this.path = path;
        }

        private List<List<String>> rows() {
            return rows;
        }

        private List<String> path() {
            return path;
        }

        private int rowCount() {
            return rowCount;
        }

        private void incrementRowCount() {
            rowCount++;
        }

        private boolean legacy() {
            return legacy;
        }

        private void setLegacy(boolean value) {
            legacy = value;
        }
    }
}
