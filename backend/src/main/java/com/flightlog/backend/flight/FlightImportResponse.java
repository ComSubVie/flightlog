package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"flights"})
public record FlightImportResponse(FlightImportCounts flights) {
}
