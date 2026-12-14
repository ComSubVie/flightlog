package com.flightlog.backend.airfield;

import com.flightlog.backend.common.web.RequestSchemas;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Confirmed Aeroclub source link, allow-listed identifiers, candidate links, and the "
        + "last-synchronized field state. Null when the airfield is not linked.",
        requiredProperties = {"clubId", "vereinsnummer", "zvr", "odaLink", "homepage", "baseline"})
public record AeroclubSourceResponse(
        @Schema(minLength = 1, maxLength = AeroclubSource.FIELD_MAX_LENGTH,
                description = "Source club identifier string; leading zeros are preserved.")
        String clubId,
        @Schema(types = {"string", "null"}, maxLength = AeroclubSource.FIELD_MAX_LENGTH) String vereinsnummer,
        @Schema(types = {"string", "null"}, maxLength = AeroclubSource.FIELD_MAX_LENGTH) String zvr,
        @Schema(types = {"string", "null"}, maxLength = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH, format = "uri")
        String odaLink,
        @Schema(types = {"string", "null"}, maxLength = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH, format = "uri")
        String homepage,
        Baseline baseline) {

    @Schema(name = "AeroclubBaselineResponse",
            description = "Last-synchronized source values. The website is the selected URL and is null or "
            + "equal to one of the candidate links.",
            requiredProperties = {"name", "latitude", "longitude", "websiteUrl"})
    public record Baseline(
            @Schema(minLength = 1, maxLength = 120, pattern = RequestSchemas.NONBLANK) String name,
            @Schema(minimum = "-90", maximum = "90") Double latitude,
            @Schema(minimum = "-180", maximum = "180") Double longitude,
            @Schema(types = {"string", "null"}, maxLength = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH,
                    format = "uri") String websiteUrl) {
    }

    public static AeroclubSourceResponse from(AeroclubSource source) {
        if (source == null) {
            return null;
        }
        return new AeroclubSourceResponse(source.getClubId(), source.getVereinsnummer(), source.getZvr(),
                source.getOdaLink(), source.getHomepage(), new Baseline(source.getBaselineName(),
                        source.getBaselineLatitude(), source.getBaselineLongitude(),
                        source.getBaselineWebsiteUrl()));
    }
}
