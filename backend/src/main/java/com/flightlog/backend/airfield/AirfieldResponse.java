package com.flightlog.backend.airfield;

public record AirfieldResponse(Long id, String name, String location) {
    public static AirfieldResponse from(Airfield airfield) {
        return new AirfieldResponse(airfield.getId(), airfield.getName(), airfield.getLocation());
    }
}