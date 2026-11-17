package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(requiredProperties = {"id", "pilotId", "name", "cellCount", "capacity", "cRating", "cycles",
        "purchaseDate", "status", "weightGrams"})
public record BatteryResponse(Long id, Long pilotId, String name, Integer cellCount, BigDecimal capacity,
        BigDecimal cRating, Integer cycles, LocalDate purchaseDate, BatteryStatus status,
        @Schema(types = {"number", "null"}, minimum = "0", exclusiveMinimum = true) BigDecimal weightGrams) {
    public static BatteryResponse from(Battery battery) {
        return new BatteryResponse(battery.getId(), battery.getPilot().getId(), battery.getName(),
                battery.getCellCount(), battery.getCapacity(), battery.getCRating(), battery.getCycles(),
                battery.getPurchaseDate(), battery.getStatus(), battery.getWeightGrams());
    }
}