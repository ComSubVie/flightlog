package com.flightlog.backend.flight;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Test-owned schema and workbook producer, independent of production serialization. */
public final class FlightImportFixtures {
    public static final List<String> HEADERS = List.of("key", "pilotKey", "airfieldKey", "modelKey",
            "batteryKeys", "takeoffAt", "durationSeconds", "takeoffLandingCount", "event", "eventIsNull",
            "batteryConnectionMode", "pilotName", "airfieldName", "modelName", "batteryNames");
    public static final String SHEET = "xl/worksheets/sheet1.xml";
    public static final String NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/";
    private static final String REL_NS = "http://schemas.openxmlformats.org/package/2006/relationships";

    private FlightImportFixtures() {
    }

    public static byte[] csv(List<List<String>> rows, boolean bom) {
        return csv(HEADERS, rows, bom);
    }

    public static byte[] csv(List<String> headers, List<List<String>> rows, boolean bom) {
        StringBuilder text = new StringBuilder(bom ? "\uFEFF" : "");
        List<List<String>> all = new ArrayList<>();
        all.add(headers);
        all.addAll(rows);
        for (List<String> row : all) {
            text.append(row.stream().map(FlightImportFixtures::protect)
                    .map(value -> "\"" + value.replace("\"", "\"\"") + "\"")
                    .collect(java.util.stream.Collectors.joining(","))).append("\r\n");
        }
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String protect(String text) {
        return !text.isEmpty() && "'=+-@\t\r".indexOf(text.charAt(0)) >= 0 ? "'" + text : text;
    }

    public static Map<String, byte[]> workbook(List<List<String>> rows, boolean shared) {
        return workbook(HEADERS, rows, shared);
    }

    public static Map<String, byte[]> workbook(List<String> headers, List<List<String>> rows, boolean shared) {
        Map<String, byte[]> parts = new LinkedHashMap<>();
        put(parts, "[Content_Types].xml",
                "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" "
                + "ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/" + SHEET + "\" "
                + "ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "</Types>");
        put(parts, "_rels/.rels", "<Relationships xmlns=\"" + REL_NS + "\">"
                + relation("root", "officeDocument", "xl/workbook.xml") + "</Relationships>");
        put(parts, "xl/workbook.xml", "<workbook xmlns=\"" + NS + "\" xmlns:r=\"" + REL.substring(0, REL.length() - 1)
                + "\"><sheets><sheet name=\"Flights\" sheetId=\"1\" r:id=\"sheet\"/></sheets></workbook>");
        put(parts, "xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"" + REL_NS + "\">"
                + relation("sheet", "worksheet", "worksheets/sheet1.xml")
                + (shared ? relation("strings", "sharedStrings", "sharedStrings.xml") : "") + "</Relationships>");
        List<List<String>> all = new ArrayList<>();
        all.add(headers);
        all.addAll(rows);
        StringBuilder sheet = new StringBuilder("<worksheet xmlns=\"" + NS + "\"><sheetData>");
        List<String> strings = new ArrayList<>();
        int durationColumn = headers.indexOf("durationSeconds");
        int countColumn = headers.indexOf("takeoffLandingCount");
        int nullFlagColumn = headers.indexOf("eventIsNull");
        for (int row = 0; row < all.size(); row++) {
            sheet.append("<row r=\"").append(row + 1).append("\">");
            for (int column = 0; column < headers.size(); column++) {
                String value = all.get(row).get(column);
                String ref = "" + (char) ('A' + column) + (row + 1);
                sheet.append("<c r=\"").append(ref).append("\"");
                if (row > 0 && column == countColumn && !value.isEmpty()) {
                    sheet.append(" t=\"n\"><v>").append(value).append("</v>");
                } else if (row > 0 && column == durationColumn && !value.isEmpty()) {
                    sheet.append(" t=\"n\"><v>").append(value).append(".0</v>");
                } else if (row > 0 && column == nullFlagColumn) {
                    sheet.append(" t=\"b\"><v>").append("true".equals(value) ? "1" : "0").append("</v>");
                } else if (shared) {
                    sheet.append(" t=\"s\"><v>").append(strings.size()).append("</v>");
                    strings.add(value);
                } else {
                    sheet.append(" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                            .append(xml(value)).append("</t></is>");
                }
                sheet.append("</c>");
            }
            sheet.append("</row>");
        }
        put(parts, SHEET, sheet.append("</sheetData></worksheet>").toString());
        if (shared) {
            put(parts, "xl/sharedStrings.xml", "<sst xmlns=\"" + NS + "\">"
                    + strings.stream().map(value -> "<si><t xml:space=\"preserve\">" + xml(value) + "</t></si>")
                            .collect(java.util.stream.Collectors.joining()) + "</sst>");
        }
        return parts;
    }

    private static String relation(String id, String type, String target) {
        return "<Relationship Id=\"" + id + "\" Type=\"" + REL + type + "\" Target=\"" + target + "\"/>";
    }

    private static String xml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace("\r", "&#13;");
    }

    public static void put(Map<String, byte[]> parts, String name, String content) {
        parts.put(name, content.getBytes(StandardCharsets.UTF_8));
    }

    public static void replace(Map<String, byte[]> parts, String name, String from, String to) {
        put(parts, name, new String(parts.get(name), StandardCharsets.UTF_8).replace(from, to));
    }

    public static byte[] zip(Map<String, byte[]> parts) throws Exception {
        return zip(parts, 0, false);
    }

    public static byte[] zip(Map<String, byte[]> parts, long padding, boolean stored) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            for (var part : parts.entrySet()) {
                zip.putNextEntry(new ZipEntry(part.getKey()));
                zip.write(part.getValue());
                zip.closeEntry();
            }
            if (padding >= 0) {
                ZipEntry entry = new ZipEntry("ignored-padding.bin");
                byte[] block = new byte[8192];
                if (stored) {
                    CRC32 crc = new CRC32();
                    for (long left = padding; left > 0; left -= Math.min(left, block.length)) {
                        crc.update(block, 0, (int) Math.min(left, block.length));
                    }
                    entry.setMethod(ZipEntry.STORED);
                    entry.setSize(padding);
                    entry.setCrc(crc.getValue());
                }
                zip.putNextEntry(entry);
                for (long left = padding; left > 0; left -= Math.min(left, block.length)) {
                    zip.write(block, 0, (int) Math.min(left, block.length));
                }
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    public static byte[] workbookAtFileLimit() throws Exception {
        Map<String, byte[]> parts = workbook(List.of(), false);
        int overhead = zip(parts, 0, true).length;
        return zip(parts, 64L * 1024 * 1024 - overhead, true);
    }

    public static List<List<String>> readExport(byte[] bytes, String format) throws Exception {
        if ("xlsx".equals(format)) {
            try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(bytes))) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if (entry.getName().equals(SHEET)) {
                        var factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
                        factory.setNamespaceAware(true);
                        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                        var document = factory.newDocumentBuilder().parse(new java.io.ByteArrayInputStream(zip.readAllBytes()));
                        var nodes = document.getElementsByTagNameNS(NS, "row");
                        List<List<String>> result = new ArrayList<>();
                        for (int i = 0; i < nodes.getLength(); i++) {
                            var cells = ((org.w3c.dom.Element) nodes.item(i)).getElementsByTagNameNS(NS, "c");
                            List<String> row = new ArrayList<>();
                            for (int j = 0; j < cells.getLength(); j++) {
                                var cell = (org.w3c.dom.Element) cells.item(j);
                                String text = cell.getTextContent();
                                row.add("b".equals(cell.getAttribute("t")) ? ("1".equals(text) ? "true" : "false") : text);
                            }
                            result.add(row);
                        }
                        return result;
                    }
                }
            }
            throw new AssertionError("Flights worksheet missing from exported workbook");
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        List<List<String>> result = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            if (character == '"') {
                if (quoted && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (!quoted && (character == ',' || character == '\r' || character == '\n')) {
                String value = cell.toString();
                if (value.length() > 1 && value.charAt(0) == '\'' && "'=+-@\t\r".indexOf(value.charAt(1)) >= 0) {
                    value = value.substring(1);
                }
                row.add(value);
                cell.setLength(0);
                if (character != ',') {
                    if (character == '\r' && text.charAt(i + 1) == '\n') i++;
                    result.add(row);
                    row = new ArrayList<>();
                }
            } else {
                cell.append(character);
            }
        }
        if (quoted || !row.isEmpty() || !cell.isEmpty()) throw new AssertionError("Malformed exported CSV");
        return result;
    }
}
