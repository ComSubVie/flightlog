package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"batteries", "charges"})
public record BatteryImportCounts(ActionCounts batteries, ActionCounts charges) {
    @Schema(name = "BatteryImportActionCounts", requiredProperties = {"create", "update", "noOp"})
    public record ActionCounts(@Schema(minimum = "0") int create, @Schema(minimum = "0") int update,
            @Schema(minimum = "0") int noOp) {
    }
}
