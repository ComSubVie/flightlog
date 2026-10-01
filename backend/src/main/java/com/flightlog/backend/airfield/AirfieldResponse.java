package com.flightlog.backend.airfield;

import io.swagger.v3.oas.annotations.media.Schema;

public record AirfieldResponse(Long id, String name,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Double latitude,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Double longitude) {
    public static AirfieldResponse from(Airfield airfield) {
        return new AirfieldResponse(airfield.getId(), airfield.getName(), airfield.getLatitude(),
                airfield.getLongitude());
    }
}