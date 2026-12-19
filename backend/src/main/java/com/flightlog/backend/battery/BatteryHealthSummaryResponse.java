package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"score", "status", "trend"})
public record BatteryHealthSummaryResponse(
        @Schema(types = {"integer", "null"}, format = "int32", minimum = "0", maximum = "100",
                description = "Current battery health score from 0 to 100; null when no charge has a score.")
        Integer score,
        @Schema(description = "Current battery health status; UNKNOWN when no charge has a score.")
        BatteryHealthStatus status,
        @Schema(description = "Battery health trend from the latest scored charge to the previous one; "
                + "UNKNOWN with fewer than two scored charges.")
        BatteryHealthTrend trend) {
    public static BatteryHealthSummaryResponse from(Battery battery) {
        if (battery.getHealthScore() == null) {
            return new BatteryHealthSummaryResponse(null, BatteryHealthStatus.UNKNOWN, BatteryHealthTrend.UNKNOWN);
        }
        BatteryHealthStatus status = battery.getHealthStatus() == null
                ? BatteryHealthStatus.UNKNOWN : battery.getHealthStatus();
        BatteryHealthTrend trend = battery.getHealthTrend() == null
                ? BatteryHealthTrend.UNKNOWN : battery.getHealthTrend();
        return new BatteryHealthSummaryResponse(battery.getHealthScore(), status, trend);
    }
}
