package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"create", "update", "noOp"})
public record FlightImportCounts(int create, int update, int noOp) {
}
