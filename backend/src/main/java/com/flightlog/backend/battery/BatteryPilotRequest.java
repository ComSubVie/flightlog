package com.flightlog.backend.battery;

import jakarta.validation.constraints.NotNull;

public record BatteryPilotRequest(@NotNull Long pilotId) {
}
