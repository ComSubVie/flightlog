package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(requiredProperties = {"id", "batteryId", "chargedAt", "capacityCharged", "cellVoltages"})
public record ChargeResponse(Long id, Long batteryId, Instant chargedAt, BigDecimal capacityCharged,
        List<BigDecimal> cellVoltages) {
    public static ChargeResponse from(Charge charge) {
        return new ChargeResponse(charge.getId(), charge.getBatteryId(), charge.getChargedAt(),
                charge.getCapacityCharged(), charge.getCellVoltages());
    }
}