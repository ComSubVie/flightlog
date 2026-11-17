package com.flightlog.backend.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

@Schema(description = "Optional inclusive battery-combination guide; it is advisory, never overrides resource "
        + "eligibility or authorization, and an unknown selected weight makes the full weight check unknown. "
        + "For each of cells, capacity, and combined weight, when both minimum and maximum are supplied, "
        + "the minimum must not exceed the maximum.")
public record BatteryCompatibilityRequest(
        @Positive @Max(2_147_483_647) @Digits(integer = 10, fraction = 0)
        @Schema(implementation = Integer.class, types = {"integer", "null"}, format = "int32",
                minimum = "1", maximum = "2147483647") BigDecimal minCells,
        @Positive @Max(2_147_483_647) @Digits(integer = 10, fraction = 0)
        @Schema(implementation = Integer.class, types = {"integer", "null"}, format = "int32",
                minimum = "1", maximum = "2147483647") BigDecimal maxCells,
        @DecimalMin("0.01") @Schema(types = {"number", "null"}, minimum = "0.01") BigDecimal minCapacity,
        @DecimalMin("0.01") @Schema(types = {"number", "null"}, minimum = "0.01") BigDecimal maxCapacity,
        @DecimalMin(value = "0", inclusive = false)
        @Schema(types = {"number", "null"}, minimum = "0", exclusiveMinimum = true,
                description = "Must be strictly greater than zero.")
        BigDecimal minWeightGrams,
        @DecimalMin(value = "0", inclusive = false)
        @Schema(types = {"number", "null"}, minimum = "0", exclusiveMinimum = true,
                description = "Must be strictly greater than zero.")
        BigDecimal maxWeightGrams) {
    public boolean hasNoBounds() {
        return hasNoCellBounds() && hasNoCapacityBounds() && hasNoWeightBounds();
    }

    private boolean hasNoCellBounds() {
        return minCells == null && maxCells == null;
    }

    private boolean hasNoCapacityBounds() {
        return minCapacity == null && maxCapacity == null;
    }

    private boolean hasNoWeightBounds() {
        return minWeightGrams == null && maxWeightGrams == null;
    }
}
