package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"counts"})
public record BatteryImportResponse(BatteryImportCounts counts) {
}
