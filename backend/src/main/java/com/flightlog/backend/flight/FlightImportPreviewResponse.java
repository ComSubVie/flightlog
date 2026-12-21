package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"previewToken", "mode", "scope", "flights"})
public record FlightImportPreviewResponse(String previewToken,
        @Schema(allowableValues = {"merge", "replace"}) String mode,
        @Schema(nullable = true) FlightImportScope scope,
        FlightImportCounts flights) {
    public FlightImportPreviewResponse(String previewToken, FlightImportCounts flights) {
        this(previewToken, "merge", null, flights);
    }
}
