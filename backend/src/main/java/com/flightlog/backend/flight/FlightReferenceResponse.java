package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"key", "name", "context", "writeEligible"})
public record FlightReferenceResponse(String key, String name, String context, boolean writeEligible) {
}
