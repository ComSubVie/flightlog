package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

@Schema(requiredProperties = {"id", "name", "cellCount", "capacity", "cycles", "status", "pilots", "charges"})
public record BatteryHealthBatteryResponse(Long id, String name,
        @Schema(minimum = "1", maximum = "2147483647", format = "int32") Integer cellCount,
        @Schema(minimum = "0.01") BigDecimal capacity,
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "0", maximum = "2147483647")
        Integer cycles,
        BatteryStatus status, List<BatteryPilotResponse> pilots, List<ChargeResponse> charges) {
    public static BatteryHealthBatteryResponse from(Battery battery, List<ChargeResponse> charges) {
        List<BatteryPilotResponse> pilots = battery.getPilots().stream()
                .map(BatteryPilotResponse::from)
                .sorted(Comparator.comparing(BatteryPilotResponse::id))
                .toList();
        return new BatteryHealthBatteryResponse(battery.getId(), battery.getName(), battery.getCellCount(),
                battery.getCapacity(), battery.getCycles(), battery.getStatus(), pilots, charges);
    }
}
