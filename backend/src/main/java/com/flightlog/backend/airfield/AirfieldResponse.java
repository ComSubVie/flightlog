package com.flightlog.backend.airfield;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

@Schema(requiredProperties = {
        "id", "name", "latitude", "longitude", "elevationMeters", "types", "websiteUrl", "madbId",
        "ownerPilotId", "visibility", "canEdit", "aeroclub", "flightCount", "lastFlightDate"
})
public record AirfieldResponse(Long id, String name, Double latitude, Double longitude,
        @Schema(types = {"number", "null"}, minimum = "-100000", maximum = "100000")
        Double elevationMeters,
        List<AirfieldType> types,
        @Schema(types = {"string", "null"}, maxLength = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH, format = "uri")
        String websiteUrl,
        @Schema(types = {"string", "null"}, maxLength = AirfieldMetadata.MADB_ID_MAX_LENGTH,
                pattern = AirfieldMetadata.MADB_ID_PATTERN,
                description = "Trimmed nonblank MA-DB reference: numeric ID, two-letter country-code plus "
                        + "decimal ID, or canonical https://ma-db.com/airfield/<decimal-id> URL.")
        String madbId,
        @Schema(types = {"integer", "null"}) Long ownerPilotId,
        AirfieldVisibility visibility,
        boolean canEdit,
        @Schema(types = {"object", "null"}, implementation = AeroclubSourceResponse.class,
                description = "Read-only Aeroclub source link and synchronized baseline; null when unlinked.")
        AeroclubSourceResponse aeroclub,
        @Schema(format = "int64", minimum = "0",
                description = "Total number of recorded flights at this airfield; 0 when none exist.")
        Long flightCount,
        @Schema(types = {"string", "null"}, format = "date",
                description = "Date of the latest recorded flight at this airfield in the caller's preferred "
                        + "timezone, or null when the airfield has no recorded flights.")
        LocalDate lastFlightDate) {
    public static AirfieldResponse from(Airfield airfield, boolean canEdit, AirfieldListSort.Metrics metrics) {
        return new AirfieldResponse(airfield.getId(), airfield.getName(), airfield.getLatitude(),
                airfield.getLongitude(), airfield.getElevationMeters(),
                airfield.getTypes().stream().sorted().toList(), airfield.getWebsiteUrl(), airfield.getMadbId(),
                airfield.getOwnerPilot() == null ? null : airfield.getOwnerPilot().getId(),
                airfield.getVisibility(), canEdit, AeroclubSourceResponse.from(airfield.getAeroclub()),
                metrics.flightCount(), metrics.lastFlightDate());
    }
}