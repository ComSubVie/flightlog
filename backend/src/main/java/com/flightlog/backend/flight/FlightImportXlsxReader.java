package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/** Reads the Flights sheet of a bounded, macro-free Open XML workbook. */
final class FlightImportXlsxReader {
    private static final long EXPANDED_LIMIT = 128L * 1024 * 1024;
    private static final int ENTRY_LIMIT = 256;
    private static final int ROW_LIMIT = 1_048_576;
    private static final int BUFFER_SIZE = 8192;
    private static final int COLUMN_BASE = 26;
    private static final int DURATION_COLUMN = 6;
    private static final int NULL_EVENT_COLUMN = 8;

    private FlightImportXlsxReader() {
    }

    static List<List<String>> read(byte[] bytes, List<String> headers) {
        Map<String, byte[]> entries = readArchive(bytes);
        validateArchive(entries);
        String target = findFlightsWorksheet(entries);
        List<String> sharedStrings = readSharedStrings(entries.get("xl/sharedStrings.xml"));
        List<List<String>> rows = readWorksheet(entries.get(target), sharedStrings);
        validateHeaders(rows, headers);
        return rows.subList(1, rows.size()).stream().filter(row -> !row.stream().allMatch(String::isEmpty)).toList();
    }

    private static Map<String, byte[]> readArchive(byte[] bytes) {
        Map<String, byte[]> entries = new HashMap<>();
        ArchiveSize size = new ArchiveSize();
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                count++;
                if (count > ENTRY_LIMIT) {
                    throw ApiException.badRequest("Workbook exceeds the 256 ZIP-entry limit");
                }
                String name = entry.getName();
                if (unsafeEntryName(name) || entries.containsKey(name)) {
                    throw ApiException.badRequest("Workbook contains an unsafe or duplicate ZIP entry");
                }
                entries.put(name, size.read(zip));
            }
        } catch (IOException exception) {
            throw ApiException.badRequest("Workbook archive is corrupt");
        }
        return entries;
    }

    private static void validateArchive(Map<String, byte[]> entries) {
        boolean hasUnsupportedContent = entries.keySet().stream().anyMatch(FlightImportXlsxReader::isMacroOrOle);
        String contentTypes = readText(entries.get("[Content_Types].xml")).toLowerCase(java.util.Locale.ROOT);
        if (hasUnsupportedContent || contentTypes.contains("macroenabled")) {
            throw ApiException.badRequest("Macros and OLE content are not supported");
        }
        if (!entries.containsKey("[Content_Types].xml") || !entries.containsKey("xl/workbook.xml")
                || !entries.containsKey("xl/_rels/workbook.xml.rels")) {
            throw ApiException.badRequest("A valid Open XML workbook and its relationships are required");
        }
    }

    private static boolean isMacroOrOle(String name) {
        String lowerName = name.toLowerCase(java.util.Locale.ROOT);
        return lowerName.endsWith(".ole") || lowerName.endsWith("vbaproject.bin")
                || lowerName.startsWith("xl/embeddings/") || lowerName.contains("oleobject");
    }

    private static String readText(byte[] bytes) {
        return bytes == null ? "" : new String(bytes, StandardCharsets.UTF_8);
    }

    private static String findFlightsWorksheet(Map<String, byte[]> entries) {
        Element workbook = parseXml(entries.get("xl/workbook.xml")).getDocumentElement();
        Map<String, Relationship> targets = readRelationships(entries.get("xl/_rels/workbook.xml.rels"));
        NodeList sheets = workbook.getElementsByTagNameNS("*", "sheet");
        for (int index = 0; index < sheets.getLength(); index++) {
            Element sheet = (Element) sheets.item(index);
            if ("Flights".equals(sheet.getAttribute("name"))) {
                return worksheetTarget(sheet, targets, entries);
            }
        }
        throw ApiException.badRequest("The Flights worksheet or its relationship is missing");
    }

    private static Map<String, Relationship> readRelationships(byte[] bytes) {
        Element relationships = parseXml(bytes).getDocumentElement();
        NodeList nodes = relationships.getElementsByTagNameNS("*", "Relationship");
        Map<String, Relationship> targets = new HashMap<>();
        for (int index = 0; index < nodes.getLength(); index++) {
            Element relationship = (Element) nodes.item(index);
            addRelationship(relationship, targets);
        }
        return targets;
    }

    private static void addRelationship(Element relationship, Map<String, Relationship> targets) {
        if ("External".equalsIgnoreCase(relationship.getAttribute("TargetMode"))) {
            throw ApiException.badRequest("External workbook relationships are not supported");
        }
        String target = relationship.getAttribute("Target");
        if (!safeRelationshipTarget(target)) {
            throw ApiException.badRequest("Workbook relationship target is invalid");
        }
        targets.put(relationship.getAttribute("Id"),
                new Relationship(relationship.getAttribute("Type"), normalizeWorksheetTarget(target)));
    }

    private static String worksheetTarget(Element sheet, Map<String, Relationship> targets,
            Map<String, byte[]> entries) {
        String relationshipId = sheet.getAttributeNS(
                "http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id");
        Relationship relation = targets.get(relationshipId);
        if (relation == null || !relation.type().endsWith("/worksheet") || !entries.containsKey(relation.target())) {
            throw ApiException.badRequest("The Flights worksheet or its relationship is missing");
        }
        return relation.target();
    }

    private static List<String> readSharedStrings(byte[] bytes) {
        if (bytes == null) {
            return List.of();
        }
        NodeList items = parseXml(bytes).getElementsByTagNameNS("*", "si");
        List<String> strings = new ArrayList<>();
        for (int index = 0; index < items.getLength(); index++) {
            strings.add(textOf(items.item(index)));
        }
        return strings;
    }

    private static List<List<String>> readWorksheet(byte[] bytes, List<String> sharedStrings) {
        Element worksheet = parseXml(bytes).getDocumentElement();
        NodeList rowNodes = worksheet.getElementsByTagNameNS("*", "row");
        if (rowNodes.getLength() > ROW_LIMIT) {
            throw ApiException.badRequest("Worksheet exceeds the 1,048,576-row limit");
        }
        List<List<String>> rows = new ArrayList<>();
        for (int index = 0; index < rowNodes.getLength(); index++) {
            rows.add(readWorksheetRow((Element) rowNodes.item(index), sharedStrings, index == 0));
        }
        return rows;
    }

    private static List<String> readWorksheetRow(Element row, List<String> sharedStrings, boolean header) {
        List<String> values = new ArrayList<>(java.util.Collections.nCopies(
                FlightImportParser.HEADERS.size(), ""));
        boolean[] seenColumns = new boolean[FlightImportParser.HEADERS.size()];
        NodeList cells = row.getElementsByTagNameNS("*", "c");
        for (int index = 0; index < cells.getLength(); index++) {
            readWorksheetCell((Element) cells.item(index), sharedStrings, header, values, seenColumns);
        }
        return values;
    }

    private static void readWorksheetCell(Element cell, List<String> sharedStrings, boolean header,
            List<String> values, boolean[] seenColumns) {
        rejectFormula(cell);
        int column = columnIndex(cell.getAttribute("r"));
        if (column < 0 || column >= values.size() || seenColumns[column]) {
            throw ApiException.badRequest("Worksheet contains invalid or duplicate cells");
        }
        seenColumns[column] = true;
        values.set(column, readCellValue(cell, sharedStrings, header, column));
    }

    private static void rejectFormula(Element cell) {
        if (cell.getElementsByTagNameNS("*", "f").getLength() > 0) {
            throw ApiException.badRequest("Formula cells are not supported in flight imports");
        }
    }

    private static String readCellValue(Element cell, List<String> sharedStrings, boolean header, int column) {
        String type = cell.getAttribute("t");
        validateCellType(type, header, column);
        if ("inlineStr".equals(type)) {
            return textOf(firstChild(cell, "is"));
        }
        if ("s".equals(type)) {
            return sharedString(cell, sharedStrings);
        }
        return readTypedValue(cell, type, header, column);
    }

    private static void validateCellType(String type, boolean header, int column) {
        if (header) {
            return;
        }
        if (column == DURATION_COLUMN && !type.isEmpty() && !"n".equals(type)) {
            throw ApiException.badRequest("Duration cells must be numeric");
        }
        if (column == NULL_EVENT_COLUMN && !"b".equals(type)) {
            throw ApiException.badRequest("Event null flag cells must be boolean");
        }
    }

    private static String sharedString(Element cell, List<String> sharedStrings) {
        String index = textOf(firstChild(cell, "v"));
        try {
            return sharedStrings.get(Integer.parseInt(index));
        } catch (RuntimeException exception) {
            throw ApiException.badRequest("Workbook has an invalid shared string reference");
        }
    }

    private static String readTypedValue(Element cell, String type, boolean header, int column) {
        String value = cellValue(cell);
        if (header) {
            return value;
        }
        if (column == DURATION_COLUMN) {
            return numericValue(type, value);
        }
        if (column == NULL_EVENT_COLUMN) {
            return booleanValue(type, value);
        }
        if (!value.isEmpty()) {
            throw ApiException.badRequest("Text cells must use shared or inline strings");
        }
        return value;
    }

    private static String numericValue(String type, String value) {
        if (!type.isEmpty() && !"n".equals(type)) {
            throw ApiException.badRequest("Duration cells must be numeric");
        }
        return value;
    }

    private static String booleanValue(String type, String value) {
        if (!"b".equals(type) || !("0".equals(value) || "1".equals(value))) {
            throw ApiException.badRequest("Event null flag cells must be boolean");
        }
        return "1".equals(value) ? "true" : "false";
    }

    private static String cellValue(Element cell) {
        NodeList valueNodes = cell.getElementsByTagNameNS("*", "v");
        return valueNodes.getLength() == 0 ? "" : valueNodes.item(0).getTextContent();
    }

    private static void validateHeaders(List<List<String>> rows, List<String> headers) {
        if (rows.isEmpty() || !headers.equals(rows.getFirst())) {
            throw ApiException.badRequest("Flights worksheet header does not match the documented schema");
        }
    }

    private static Element firstChild(Element parent, String localName) {
        NodeList nodes = parent.getElementsByTagNameNS("*", localName);
        if (nodes.getLength() == 0) {
            throw ApiException.badRequest("Workbook cell is missing its value");
        }
        return (Element) nodes.item(0);
    }

    private static String textOf(Node node) {
        NodeList textNodes = ((Element) node).getElementsByTagNameNS("*", "t");
        if (textNodes.getLength() > 0) {
            StringBuilder result = new StringBuilder();
            for (int index = 0; index < textNodes.getLength(); index++) {
                result.append(textNodes.item(index).getTextContent());
            }
            return result.toString();
        }
        return node.getTextContent();
    }

    private static org.w3c.dom.Document parseXml(byte[] bytes) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory.newDocumentBuilder().parse(new InputSource(new ByteArrayInputStream(bytes)));
        } catch (Exception exception) {
            throw ApiException.badRequest("Workbook XML is malformed or unsafe");
        }
    }

    private static boolean unsafeEntryName(String name) {
        String checkedName = name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
        return name.startsWith("/") || name.startsWith("\\") || name.contains("\\")
                || java.util.Arrays.stream(checkedName.split("/", -1))
                        .anyMatch(part -> part.equals("..") || part.isEmpty());
    }

    private static boolean safeRelationshipTarget(String target) {
        return !target.startsWith("/") && !target.contains("\\")
                && java.util.Arrays.stream(target.split("/", -1))
                        .noneMatch(part -> part.equals("..") || part.isEmpty());
    }

    private static String normalizeWorksheetTarget(String target) {
        return target.startsWith("xl/") ? target : "xl/" + target;
    }

    private static int columnIndex(String reference) {
        int value = 0;
        int index = 0;
        while (index < reference.length() && Character.isLetter(reference.charAt(index))) {
            value = value * COLUMN_BASE + Character.toUpperCase(reference.charAt(index)) - 'A' + 1;
            index++;
        }
        if (value == 0 || index == reference.length()
                || !reference.substring(index).chars().allMatch(Character::isDigit)) {
            return -1;
        }
        return value - 1;
    }

    private record Relationship(String type, String target) {
    }

    private static final class ArchiveSize {
        private long expandedBytes;

        private byte[] read(ZipInputStream zip) throws IOException {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = zip.read(buffer)) != -1) {
                expandedBytes += read;
                if (expandedBytes > EXPANDED_LIMIT) {
                    throw ApiException.badRequest("Workbook exceeds the 128 MiB expanded-content limit");
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }
}
