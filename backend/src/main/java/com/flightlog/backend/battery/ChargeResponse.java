package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(requiredProperties = {"id", "batteryId", "chargedAt", "capacityCharged", "cellVoltages",
        "cellResistances"})
public record ChargeResponse(Long id, Long batteryId, Instant chargedAt, BigDecimal capacityCharged,
        List<BigDecimal> cellVoltages,
        @Schema(types = {"array", "null"},
                description = "Positive per-cell resistance readings in milliohms, ordered by cell index; null when not recorded.")
        @ArraySchema(minItems = 1, schema = @Schema(not = ChargeRequest.NonPositiveCellResistanceSchema.class))
        List<BigDecimal> cellResistances) {
    public static ChargeResponse from(Charge charge) {
        return new ChargeResponse(charge.getId(), charge.getBatteryId(), charge.getChargedAt(),
                charge.getCapacityCharged(), charge.getCellVoltages(), charge.getCellResistances());
    }
}