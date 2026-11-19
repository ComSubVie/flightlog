package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import java.util.List;

/** Dispatches bounded CSV and XLSX flight-history inputs. */
final class FlightImportParser {
    static final long FILE_LIMIT = 64L * 1024 * 1024;
    static final List<String> HEADERS = List.of("key", "pilotKey", "airfieldKey", "modelKey",
            "batteryKeys", "takeoffAt", "durationSeconds", "event", "eventIsNull", "batteryConnectionMode",
            "pilotName", "airfieldName", "modelName", "batteryNames");

    private FlightImportParser() {
    }

    static List<List<String>> parse(byte[] bytes, String format) {
        if (bytes.length > FILE_LIMIT) {
            throw ApiException.badRequest("Flight import exceeds the 64 MiB file limit");
        }
        return "csv".equals(format)
                ? FlightImportCsvReader.read(bytes, HEADERS) : FlightImportXlsxReader.read(bytes, HEADERS);
    }
}
