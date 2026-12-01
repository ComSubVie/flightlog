package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.RequestSchemas;
import tools.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record BatteryRequest(@NotNull Long pilotId,
        @NotBlank @Size(min = 1, max = 120) @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK) String name,
        @NotNull @Positive @Schema(minimum = "1") Integer cellCount, @NotNull @DecimalMin("0.01") BigDecimal capacity,
        @DecimalMin("0.01")
        @Schema(types = {"number", "null"}, minimum = "0.01",
                description = "Continuous discharge rating in C; omission or null means unknown on create "
                        + "and clears on update.")
        BigDecimal cRating,
        @DecimalMin("0.01")
        @Schema(types = {"number", "null"}, minimum = "0.01",
                description = "Independent charge rating in C; omission or null means unknown on create "
                        + "and clears on update.")
        BigDecimal chargeCRating,
        @DecimalMin("0.01")
        @Schema(types = {"number", "null"}, minimum = "0.01",
                description = "Maximum discharge rating in C; omission or null means unknown on create "
                        + "and clears on update.")
        BigDecimal maxDischargeCRating,
        @Schema(types = {"string", "null"},
                description = "Optional manufacturer; trimmed, blank means null. Omission or null means unknown "
                        + "on create and clears on update.")
        String manufacturer,
        @Schema(types = {"string", "null"},
                description = "Optional free-text battery type; trimmed, blank means null. "
                        + "Omission or null means unknown on create and clears on update.")
        String batteryType,
        @Schema(implementation = Integer.class, types = {"integer", "null"}, format = "int32",
                minimum = "0", maximum = "2147483647",
                description = "Lifetime cycles. On create omission defaults to zero; on update omission preserves "
                        + "the current value. Explicit null means unknown.")
        JsonNode cycles,
        @Schema(types = {"string", "null"}, format = "date",
                description = "Optional purchase date; omission or null means unknown on create and clears on update.")
        LocalDate purchaseDate,
        @DecimalMin(value = "0", inclusive = false)
        @Schema(types = {"number", "null"}, minimum = "0", exclusiveMinimum = true,
                description = "Optional battery weight in grams; must be strictly positive. Omitted or null means "
                        + "unknown and clears on update.")
        BigDecimal weightGrams) {
}