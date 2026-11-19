package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"create", "update", "noOp"})
public record FlightImportCounts(@Schema(minimum = "0") int create, @Schema(minimum = "0") int update,
        @Schema(minimum = "0") int noOp) {
}
