package com.flightlog.backend.airfield;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.Arrays;
import java.util.List;

/**
 * Operator-confirmed link between an airfield and one Aeroclub club entry, with the last-synchronized
 * field state. It contains only the allow-listed source identifiers, candidate links, and baseline.
 */
@Embeddable
public class AeroclubSource {
    public static final int FIELD_MAX_LENGTH = 64;

    @Column(name = "aeroclub_club_id", length = FIELD_MAX_LENGTH)
    private String clubId;

    @Column(name = "aeroclub_vereinsnummer", length = FIELD_MAX_LENGTH)
    private String vereinsnummer;

    @Column(name = "aeroclub_zvr", length = FIELD_MAX_LENGTH)
    private String zvr;

    @Column(name = "aeroclub_oda_link", length = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH)
    private String odaLink;

    @Column(name = "aeroclub_homepage", length = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH)
    private String homepage;

    @Column(name = "aeroclub_baseline_name", length = 120)
    private String baselineName;

    @Column(name = "aeroclub_baseline_latitude")
    private Double baselineLatitude;

    @Column(name = "aeroclub_baseline_longitude")
    private Double baselineLongitude;

    @Column(name = "aeroclub_baseline_website_url", length = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH)
    private String baselineWebsiteUrl;

    protected AeroclubSource() {
    }

    public AeroclubSource(Identifiers identifiers, Links links, Baseline baseline) {
        clubId = identifiers.clubId();
        vereinsnummer = identifiers.vereinsnummer();
        zvr = identifiers.zvr();
        odaLink = links.odaLink();
        homepage = links.homepage();
        baselineName = baseline.name();
        baselineLatitude = baseline.latitude();
        baselineLongitude = baseline.longitude();
        baselineWebsiteUrl = baseline.websiteUrl();
    }

    public String getClubId() {
        return clubId;
    }

    public String getVereinsnummer() {
        return vereinsnummer;
    }

    public String getZvr() {
        return zvr;
    }

    public String getOdaLink() {
        return odaLink;
    }

    public String getHomepage() {
        return homepage;
    }

    public String getBaselineName() {
        return baselineName;
    }

    public Double getBaselineLatitude() {
        return baselineLatitude;
    }

    public Double getBaselineLongitude() {
        return baselineLongitude;
    }

    public String getBaselineWebsiteUrl() {
        return baselineWebsiteUrl;
    }

    private List<Object> values() {
        return Arrays.asList(clubId, vereinsnummer, zvr, odaLink, homepage, baselineName, baselineLatitude,
                baselineLongitude, baselineWebsiteUrl);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof AeroclubSource value && values().equals(value.values());
    }

    @Override
    public int hashCode() {
        return values().hashCode();
    }

    public record Identifiers(String clubId, String vereinsnummer, String zvr) {
    }

    public record Links(String odaLink, String homepage) {
    }

    public record Baseline(String name, Double latitude, Double longitude, String websiteUrl) {
    }
}
