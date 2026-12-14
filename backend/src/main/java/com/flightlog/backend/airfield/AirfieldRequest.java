package com.flightlog.backend.airfield;

import com.flightlog.backend.common.web.RequestSchemas;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Set;

@Schema(requiredProperties = {"name", "latitude", "longitude"})
public class AirfieldRequest {
    @NotBlank
    @Size(min = 1, max = 120)
    @Schema(minLength = 1, maxLength = 120, pattern = RequestSchemas.NONBLANK)
    private String name;

    @NotNull
    @DecimalMin(value = "-90", inclusive = true)
    @DecimalMax(value = "90", inclusive = true)
    private Double latitude;

    @NotNull
    @DecimalMin(value = "-180", inclusive = true)
    @DecimalMax(value = "180", inclusive = true)
    private Double longitude;

    @Schema(types = {"number", "null"}, minimum = "-100000", maximum = "100000",
            description = "Optional elevation above sea level in metres.")
    private Double elevationMeters;

    @Schema(types = {"array", "null"}, description = "Optional independently selectable flying types.")
    private Set<AirfieldType> types;

    @Size(max = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH)
    @Schema(types = {"string", "null"}, maxLength = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH,
            format = "uri", description = "Optional absolute HTTP(S) URL with a domain-name host, no credentials. "
                    + "IPv4 and IPv6 hosts are rejected with 400. After surrounding-whitespace trim, "
                    + "a blank or null value clears the website; omission on update keeps the stored value.")
    private String websiteUrl;

    @Size(max = AirfieldMetadata.MADB_ID_MAX_LENGTH)
    @Schema(types = {"string", "null"}, maxLength = AirfieldMetadata.MADB_ID_MAX_LENGTH,
            pattern = AirfieldMetadata.MADB_ID_REQUEST_PATTERN,
            description = "Optional manually entered MA-DB reference. After surrounding-whitespace trim, "
                    + "accepts a numeric ID, an ASCII two-letter country code plus decimal ID, or "
                    + "https://ma-db.com/airfield/<decimal-id>; blank means clear. "
                    + "No MA-DB data is fetched.")
    private String madbId;

    @Schema(types = {"integer", "null"}, minimum = "1",
            description = "Owner pilot profile; administrators may clear the owner.")
    @Positive
    private Long ownerPilotId;

    @Schema(description = "PRIVATE or PUBLIC. Omission selects the creator-specific default on create and keeps "
            + "the stored value on update. An Aeroclub-linked airfield is always PUBLIC: an update that would "
            + "leave it PRIVATE is rejected with 400.")
    private AirfieldVisibility visibility;

    private boolean elevationMetersPresent;
    private boolean typesPresent;
    private boolean websiteUrlPresent;
    private boolean madbIdPresent;
    private boolean ownerPilotIdPresent;
    private boolean visibilityPresent;

    @JsonProperty("name")
    public String name() {
        return name;
    }

    @JsonProperty("latitude")
    public Double latitude() {
        return latitude;
    }

    @JsonProperty("longitude")
    public Double longitude() {
        return longitude;
    }

    @JsonProperty("elevationMeters")
    public Double elevationMeters() {
        return elevationMeters;
    }

    @JsonProperty("types")
    public Set<AirfieldType> types() {
        return types;
    }

    @JsonProperty("websiteUrl")
    public String websiteUrl() {
        return websiteUrl;
    }

    @JsonProperty("madbId")
    public String madbId() {
        return madbId;
    }

    @JsonProperty("ownerPilotId")
    public Long ownerPilotId() {
        return ownerPilotId;
    }

    @JsonProperty("visibility")
    public AirfieldVisibility visibility() {
        return visibility;
    }

    public boolean elevationMetersPresent() {
        return elevationMetersPresent;
    }

    public boolean typesPresent() {
        return typesPresent;
    }

    public boolean websiteUrlPresent() {
        return websiteUrlPresent;
    }

    public boolean madbIdPresent() {
        return madbIdPresent;
    }

    public boolean ownerPilotIdPresent() {
        return ownerPilotIdPresent;
    }

    public boolean visibilityPresent() {
        return visibilityPresent;
    }

    @JsonSetter("elevationMeters")
    public void setElevationMeters(Double value) {
        elevationMetersPresent = true;
        elevationMeters = value;
    }

    @JsonSetter("types")
    public void setTypes(Set<AirfieldType> value) {
        typesPresent = true;
        types = value;
    }

    @JsonSetter("websiteUrl")
    public void setWebsiteUrl(String value) {
        websiteUrlPresent = true;
        websiteUrl = value;
    }

    @JsonSetter("madbId")
    public void setMadbId(String value) {
        madbIdPresent = true;
        madbId = value;
    }

    @JsonSetter("ownerPilotId")
    public void setOwnerPilotId(Long value) {
        ownerPilotIdPresent = true;
        ownerPilotId = value;
    }

    @JsonSetter("visibility")
    public void setVisibility(AirfieldVisibility value) {
        visibilityPresent = true;
        visibility = value;
    }

    public void setName(String value) {
        name = value;
    }

    public void setLatitude(Double value) {
        latitude = value;
    }

    public void setLongitude(Double value) {
        longitude = value;
    }
}
