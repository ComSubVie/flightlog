package com.flightlog.backend.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(requiredProperties = {"minCells", "maxCells", "minCapacity", "maxCapacity",
        "minWeightGrams", "maxWeightGrams"})
public record BatteryCompatibilityResponse(
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "1", maximum = "2147483647")
        Integer minCells,
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "1", maximum = "2147483647")
        Integer maxCells,
        @Schema(types = {"number", "null"}, minimum = "0.01") BigDecimal minCapacity,
        @Schema(types = {"number", "null"}, minimum = "0.01") BigDecimal maxCapacity,
        @Schema(types = {"number", "null"}, minimum = "0", exclusiveMinimum = true,
                description = "Must be strictly greater than zero when present.")
        BigDecimal minWeightGrams,
        @Schema(types = {"number", "null"}, minimum = "0", exclusiveMinimum = true,
                description = "Must be strictly greater than zero when present.")
        BigDecimal maxWeightGrams) {
}
