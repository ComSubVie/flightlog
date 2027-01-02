package com.flightlog.backend.weather;

import java.time.Instant;
import java.time.OffsetDateTime;

final class GeoSphereTimestamps {
    private GeoSphereTimestamps() {
    }

    // GeoSphere timestamps carry an explicit offset and can omit seconds, which Instant.parse rejects.
    static Instant parse(String text) {
        return OffsetDateTime.parse(text).toInstant();
    }
}
