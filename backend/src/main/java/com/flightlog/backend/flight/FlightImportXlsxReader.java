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
    private static final int BUFFER_SIZE = 8192;
    private static final String SHEET_NAMESPACE = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL_NAMESPACE = "http://schemas.openxmlformats.org/package/2006/relationships";

    private FlightImportXlsxReader() {
    }

    static List<List<String>> read(byte[] bytes) {
        Map<String, byte[]> entries = readArchive(bytes);
        validateArchive(entries);
        String target = findFlightsWorksheet(entries);
        List<String> sharedStrings = readSharedStrings(entries.get("xl/sharedStrings.xml"));
        List<List<String>> rows = FlightImportWorksheetReader.read(entries.get(target), sharedStrings);
        return validateHeaders(rows);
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
                entries.put(name, size.read(zip, name.endsWith(".xml") || name.endsWith(".rels")));
            }
        } catch (IOException exception) {
            throw ApiException.badRequest("Workbook archive is corrupt");
        }
        FlightImportZipDirectory.validate(bytes, entries.keySet());
        return entries;
    }

    private static void validateArchive(Map<String, byte[]> entries) {
        boolean hasUnsupportedContent = entries.keySet().stream().anyMatch(FlightImportXlsxReader::isMacroOrOle);
        Element contentTypes = documentRoot(entries.get("[Content_Types].xml"),
                "http://schemas.openxmlformats.org/package/2006/content-types", "Types");
        if (hasUnsupportedContent || unsupportedContentTypes(contentTypes)) {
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

    private static boolean unsupportedContentTypes(Element types) {
        NodeList children = types.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            if (children.item(index) instanceof Element child) {
                String type = child.getAttribute("ContentType").toLowerCase(java.util.Locale.ROOT);
                if (type.contains("macroenabled") || type.contains("oleobject") || type.contains("vbaproject")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String findFlightsWorksheet(Map<String, byte[]> entries) {
        Map<String, Relationship> roots = readRelationships(entries.get("_rels/.rels"));
        boolean validRoot = roots.values().stream().anyMatch(relation ->
                relation.type().endsWith("/officeDocument") && "xl/workbook.xml".equals(relation.target()));
        if (!validRoot) {
            throw ApiException.badRequest("The workbook package relationship is missing");
        }
        Element workbook = documentRoot(entries.get("xl/workbook.xml"), SHEET_NAMESPACE, "workbook");
        Map<String, Relationship> targets = readRelationships(entries.get("xl/_rels/workbook.xml.rels"));
        validateTargets(entries, targets);
        NodeList sheets = workbook.getElementsByTagNameNS(SHEET_NAMESPACE, "sheet");
        String target = null;
        for (int index = 0; index < sheets.getLength(); index++) {
            Element sheet = (Element) sheets.item(index);
            if ("Flights".equals(sheet.getAttribute("name"))) {
                if (target != null) {
                    throw ApiException.badRequest("The Flights worksheet is duplicated");
                }
                target = worksheetTarget(sheet, targets, entries);
            }
        }
        if (target == null) {
            throw ApiException.badRequest("The Flights worksheet or its relationship is missing");
        }
        return target;
    }

    private static void validateTargets(Map<String, byte[]> entries, Map<String, Relationship> targets) {
        for (Relationship relation : targets.values()) {
            if (!entries.containsKey(relation.target())) {
                throw ApiException.badRequest("A workbook relationship target is missing");
            }
        }
        boolean hasSharedStrings = targets.values().stream().anyMatch(relation ->
                relation.type().endsWith("/sharedStrings") && "xl/sharedStrings.xml".equals(relation.target()));
        if (entries.containsKey("xl/sharedStrings.xml") && !hasSharedStrings) {
            throw ApiException.badRequest("The shared strings relationship is missing");
        }
    }

    private static Map<String, Relationship> readRelationships(byte[] bytes) {
        Element relationships = documentRoot(bytes, REL_NAMESPACE, "Relationships");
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
        String id = relationship.getAttribute("Id");
        String type = relationship.getAttribute("Type");
        if (id.isEmpty() || type.isEmpty() || targets.containsKey(id)) {
            throw ApiException.badRequest("Workbook relationship identity or type is invalid");
        }
        targets.put(id, new Relationship(type, normalizeWorksheetTarget(target)));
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
        NodeList items = documentRoot(bytes, SHEET_NAMESPACE, "sst").getElementsByTagNameNS(SHEET_NAMESPACE, "si");
        List<String> strings = new ArrayList<>();
        for (int index = 0; index < items.getLength(); index++) {
            strings.add(textOf(items.item(index)));
        }
        return strings;
    }

    private static List<List<String>> validateHeaders(List<List<String>> rows) {
        if (rows.isEmpty()) {
            throw ApiException.badRequest("Flights worksheet header does not match the documented schema");
        }
        List<String> header = rows.getFirst();
        boolean legacy = isLegacyHeader(header);
        if (!FlightImportParser.HEADERS.equals(header) && !legacy) {
            throw ApiException.badRequest("Flights worksheet header does not match the documented schema");
        }
        List<List<String>> result = new ArrayList<>();
        result.add(legacy ? List.copyOf(header.subList(0, header.size() - 1)) : header);
        for (List<String> row : rows.subList(1, rows.size())) {
            addDataRow(result, row, legacy);
        }
        return List.copyOf(result);
    }

    private static boolean isLegacyHeader(List<String> header) {
        return header.size() == FlightImportParser.HEADERS.size()
                && header.getLast().isEmpty()
                && header.subList(0, header.size() - 1).equals(FlightImportParser.LEGACY_HEADERS);
    }

    private static void addDataRow(List<List<String>> result, List<String> row, boolean legacy) {
        if (legacy && !row.getLast().isEmpty()) {
            throw ApiException.badRequest("Legacy flight worksheet has an unexpected extra column");
        }
        if (row.stream().allMatch(String::isEmpty)) {
            return;
        }
        result.add(legacy ? List.copyOf(row.subList(0, row.size() - 1)) : row);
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

    private static Element documentRoot(byte[] bytes, String namespace, String name) {
        Element root = parseXml(bytes).getDocumentElement();
        if (!namespace.equals(root.getNamespaceURI()) || !name.equals(root.getLocalName())) {
            throw ApiException.badRequest("Workbook XML schema is invalid");
        }
        return root;
    }

    private static boolean unsafeEntryName(String name) {
        String checkedName = name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
        return name.startsWith("/") || name.contains(":") || name.contains("\\")
                || java.util.Arrays.stream(checkedName.split("/", -1))
                        .anyMatch(part -> part.equals("..") || part.equals(".") || part.isEmpty());
    }

    private static boolean safeRelationshipTarget(String target) {
        return !target.startsWith("/") && !target.contains(":") && !target.contains("\\")
                && java.util.Arrays.stream(target.split("/", -1))
                        .noneMatch(part -> part.equals("..") || part.equals(".") || part.isEmpty());
    }

    private static String normalizeWorksheetTarget(String target) {
        return target.startsWith("xl/") ? target : "xl/" + target;
    }

    private record Relationship(String type, String target) {
    }

    private static final class ArchiveSize {
        private long expandedBytes;

        private byte[] read(ZipInputStream zip, boolean retain) throws IOException {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = zip.read(buffer)) != -1) {
                expandedBytes += read;
                if (expandedBytes > EXPANDED_LIMIT) {
                    throw ApiException.badRequest("Workbook exceeds the 128 MiB expanded-content limit");
                }
                if (retain) {
                    output.write(buffer, 0, read);
                }
            }
            return output.toByteArray();
        }
    }
}
