package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Schema(requiredProperties = {"id", "pilots", "name", "cellCount", "capacity", "cRating", "chargeCRating",
        "maxDischargeCRating", "manufacturer", "batteryType", "cycles", "purchaseDate", "status", "weightGrams",
        "health"})
public record BatteryResponse(Long id, List<BatteryPilotResponse> pilots, String name, Integer cellCount,
        BigDecimal capacity,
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
        @Schema(types = {"number", "null"}, minimum = "0", exclusiveMinimum = true) BigDecimal weightGrams,
        @Schema(description = "Current battery health summary.")
        BatteryHealthSummaryResponse health) {
    public static BatteryResponse from(Battery battery) {
        List<BatteryPilotResponse> pilots = battery.getPilots().stream()
                .map(BatteryPilotResponse::from)
                .sorted(Comparator.comparing(BatteryPilotResponse::id))
                .toList();
        return new BatteryResponse(battery.getId(), pilots, battery.getName(),
                battery.getCellCount(), battery.getCapacity(), battery.getCRating(), battery.getChargeCRating(),
                battery.getMaxDischargeCRating(), battery.getManufacturer(), battery.getBatteryType(), battery.getCycles(),
                battery.getPurchaseDate(), battery.getStatus(), battery.getWeightGrams(),
                BatteryHealthSummaryResponse.from(battery));
    }
}
