package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(requiredProperties = {"id", "batteryId", "chargedAt", "capacityCharged", "cellVoltages",
        "cellResistances", "healthScore"})
public record ChargeResponse(Long id, Long batteryId, Instant chargedAt, BigDecimal capacityCharged,
        List<BigDecimal> cellVoltages,
        @Schema(types = {"array", "null"},
                description = "Positive per-cell resistance readings in milliohms, ordered by cell index; null when not recorded.")
        @ArraySchema(minItems = 1, schema = @Schema(not = ChargeRequest.NonPositiveCellResistanceSchema.class))
        List<BigDecimal> cellResistances,
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "0", maximum = "100",
                description = "Calculated health score from 0 to 100 for this charge; null before calculation.")
        Integer healthScore) {
    public ChargeResponse {
        if (healthScore == null && cellVoltages instanceof Charge.ScoredVoltages scored) {
            healthScore = scored.healthScore();
        }
        if (cellVoltages != null) {
            cellVoltages = List.copyOf(cellVoltages);
        }
    }

    @SuppressWarnings("unchecked")
    public ChargeResponse(Long id, Long batteryId, Instant chargedAt, BigDecimal capacityCharged,
            Object... values) {
        this(id, batteryId, chargedAt, capacityCharged,
                values.length > 0 ? (List<BigDecimal>) values[0] : null,
                values.length > 1 ? (List<BigDecimal>) values[1] : null,
                null);
    }

    public static ChargeResponse from(Charge charge) {
        return new ChargeResponse(charge.getId(), charge.getBatteryId(), charge.getChargedAt(),
                charge.getCapacityCharged(), charge.getCellVoltages(), charge.getCellResistances(),
                charge.getHealthScore());
    }
}