package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.RequestSchemas;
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
        @NotNull @DecimalMin("0.01") BigDecimal cRating, @NotNull LocalDate purchaseDate,
        @DecimalMin(value = "0", inclusive = false)
        @Schema(types = {"number", "null"}, minimum = "0", exclusiveMinimum = true,
                description = "Optional battery weight in grams; must be strictly positive. Omitted or null means "
                        + "unknown and clears on update.")
        BigDecimal weightGrams) {
}