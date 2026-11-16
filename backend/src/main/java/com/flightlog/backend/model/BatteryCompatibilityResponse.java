package com.flightlog.backend.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(requiredProperties = {"minCells", "maxCells", "minCapacity", "maxCapacity",
        "minWeightGrams", "maxWeightGrams"})
public record BatteryCompatibilityResponse(
        @Schema(types = {"integer", "null"}) Integer minCells,
        @Schema(types = {"integer", "null"}) Integer maxCells,
        @Schema(types = {"number", "null"}) BigDecimal minCapacity,
        @Schema(types = {"number", "null"}) BigDecimal maxCapacity,
        @Schema(types = {"number", "null"}) BigDecimal minWeightGrams,
        @Schema(types = {"number", "null"}) BigDecimal maxWeightGrams) {
}
