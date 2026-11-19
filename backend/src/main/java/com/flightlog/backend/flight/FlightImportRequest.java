package com.flightlog.backend.flight;

/** Binds one import operation and its confirmation state. */
record FlightImportRequest(String format, String mode, FlightImportScope scope,
        String previewToken, boolean confirmReplace) {
    static final String MODE_REPLACE = "replace";
    static final String MODE_MERGE = "merge";
}
