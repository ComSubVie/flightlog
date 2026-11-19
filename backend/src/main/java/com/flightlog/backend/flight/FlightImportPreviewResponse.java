package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"previewToken", "flights"})
public record FlightImportPreviewResponse(String previewToken, FlightImportCounts flights) {
}
