package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(requiredProperties = {"id", "pilotId", "name", "cellCount", "capacity", "cRating", "chargeCRating",
        "maxDischargeCRating", "manufacturer", "batteryType", "cycles", "purchaseDate", "status", "weightGrams"})
public record BatteryResponse(Long id, Long pilotId, String name, Integer cellCount, BigDecimal capacity,
        @Schema(types = {"number", "null"}, minimum = "0.01", description = "Continuous discharge rating in C.")
        BigDecimal cRating,
        @Schema(types = {"number", "null"}, minimum = "0.01", description = "Charge rating in C.")
        BigDecimal chargeCRating,
        @Schema(types = {"number", "null"}, minimum = "0.01", description = "Maximum discharge rating in C.")
        BigDecimal maxDischargeCRating,
        @Schema(types = {"string", "null"}, description = "Trimmed manufacturer; blank means unknown.")
        String manufacturer,
        @Schema(types = {"string", "null"}, description = "Trimmed free-text type; blank means unknown.")
        String batteryType,
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "0", maximum = "2147483647")
        Integer cycles,
        @Schema(types = {"string", "null"}, format = "date") LocalDate purchaseDate, BatteryStatus status,
        @Schema(types = {"number", "null"}, minimum = "0", exclusiveMinimum = true) BigDecimal weightGrams) {
    public static BatteryResponse from(Battery battery) {
        return new BatteryResponse(battery.getId(), battery.getPilot().getId(), battery.getName(),
                battery.getCellCount(), battery.getCapacity(), battery.getCRating(), battery.getChargeCRating(),
                battery.getMaxDischargeCRating(), battery.getManufacturer(), battery.getBatteryType(), battery.getCycles(),
                battery.getPurchaseDate(), battery.getStatus(), battery.getWeightGrams());
    }
}