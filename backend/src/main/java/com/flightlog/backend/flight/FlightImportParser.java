package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import java.util.List;

/** Dispatches bounded CSV and XLSX flight-history inputs. */
final class FlightImportParser {
    static final long FILE_LIMIT = 64L * 1024 * 1024;
    static final List<String> HEADERS = List.of("key", "pilotKey", "airfieldKey", "modelKey",
            "batteryKeys", "takeoffAt", "durationSeconds", "takeoffLandingCount", "event", "eventIsNull",
            "batteryConnectionMode", "pilotName", "airfieldName", "modelName", "batteryNames");
    static final List<String> LEGACY_HEADERS = List.of("key", "pilotKey", "airfieldKey", "modelKey",
            "batteryKeys", "takeoffAt", "durationSeconds", "event", "eventIsNull", "batteryConnectionMode",
            "pilotName", "airfieldName", "modelName", "batteryNames");

    private static final int COUNT_COLUMN = 7;

    private FlightImportParser() {
    }

    static List<List<String>> parse(byte[] bytes, String format) {
        if (bytes.length > FILE_LIMIT) {
            throw ApiException.badRequest("Flight import exceeds the 64 MiB file limit");
        }
        List<List<String>> rows = "csv".equals(format)
                ? FlightImportCsvReader.read(bytes) : FlightImportXlsxReader.read(bytes);
        return normalizeLegacyRows(rows);
    }

    private static List<List<String>> normalizeLegacyRows(List<List<String>> rows) {
        if (rows.isEmpty()) {
            return rows;
        }
        if (rows.getFirst().size() == HEADERS.size() && HEADERS.equals(rows.getFirst())) {
            return rows.subList(1, rows.size());
        }
        if (rows.getFirst().size() == LEGACY_HEADERS.size() && LEGACY_HEADERS.equals(rows.getFirst())) {
            return rows.subList(1, rows.size()).stream().map(FlightImportParser::insertDefaultCount).toList();
        }
        throw com.flightlog.backend.common.web.ApiException.badRequest(
                "Flight import header does not match the documented schema");
    }

    private static List<String> insertDefaultCount(List<String> row) {
        if (row.size() != LEGACY_HEADERS.size()) {
            throw com.flightlog.backend.common.web.ApiException.badRequest(
                    "Flight import row does not match the documented schema");
        }
        java.util.ArrayList<String> normalized = new java.util.ArrayList<>(HEADERS.size());
        normalized.addAll(row.subList(0, COUNT_COLUMN));
        normalized.add("1");
        normalized.addAll(row.subList(COUNT_COLUMN, row.size()));
        return List.copyOf(normalized);
    }
}
