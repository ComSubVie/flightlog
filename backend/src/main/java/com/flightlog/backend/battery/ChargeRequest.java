package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ChargeRequest(@NotNull Instant chargedAt, @NotNull @DecimalMin("0.01") BigDecimal capacityCharged,
        @NotEmpty List<@Valid @DecimalMin("0.01") BigDecimal> cellVoltages,
        @Schema(types = {"array", "null"},
                description = "Optional per-cell resistance readings in milliohms; "
                        + "when supplied, provide one positive value for every battery cell in cell order "
                        + "(all cells or none).")
        @ArraySchema(minItems = 1, schema = @Schema(not = NonPositiveCellResistanceSchema.class))
        List<BigDecimal> cellResistances) {

    @Schema(type = "number", maximum = "0")
    public static final class NonPositiveCellResistanceSchema {
        private NonPositiveCellResistanceSchema() {
        }
    }
}