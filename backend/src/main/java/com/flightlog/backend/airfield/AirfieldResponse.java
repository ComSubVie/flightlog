package com.flightlog.backend.airfield;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"id", "name", "latitude", "longitude"})
public record AirfieldResponse(Long id, String name, Double latitude, Double longitude) {
    public static AirfieldResponse from(Airfield airfield) {
        return new AirfieldResponse(airfield.getId(), airfield.getName(), airfield.getLatitude(),
                airfield.getLongitude());
    }
}