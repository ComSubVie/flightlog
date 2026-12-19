package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(requiredProperties = {"batteries"})
public record BatteryHealthResponse(List<BatteryHealthBatteryResponse> batteries) {
}
