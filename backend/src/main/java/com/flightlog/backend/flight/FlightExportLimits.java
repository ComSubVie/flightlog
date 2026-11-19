package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;

final class FlightExportLimits {
    static final long MAX_FILE_BYTES = 64L * 1024 * 1024;
    static final long MAX_EXPANDED_BYTES = 128L * 1024 * 1024;
    static final long MAX_ZIP_ENTRIES = 256;
    static final long MAX_WORKSHEET_ROWS = 1_048_576;
    static final Budget PRODUCTION = new Budget(
            MAX_FILE_BYTES, MAX_EXPANDED_BYTES, MAX_ZIP_ENTRIES, MAX_WORKSHEET_ROWS);

    private FlightExportLimits() {
    }

    static long add(long current, long amount, long maximum, String description) {
        if (current < 0 || amount < 0 || current > maximum - amount) {
            throw ApiException.badRequest("Flight export exceeds the " + description + " limit");
        }
        return current + amount;
    }

    record Budget(long fileBytes, long expandedBytes, long zipEntries, long worksheetRows) {
    }
}
