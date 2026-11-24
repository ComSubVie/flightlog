package com.flightlog.backend.airfield;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"pilotId"})
public record AirfieldShareRequest(@Schema(nullable = false) Long pilotId) {
}
