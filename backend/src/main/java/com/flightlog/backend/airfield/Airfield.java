package com.flightlog.backend.airfield;

import com.flightlog.backend.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "airfields", uniqueConstraints = @UniqueConstraint(name = "uk_airfields_transfer_key",
        columnNames = "transfer_key"))
public class Airfield extends BaseEntity {
    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    @Column(name = "elevation_meters")
    private Double elevationMeters;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "airfield_types", joinColumns = @JoinColumn(name = "airfield_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "airfield_type", nullable = false, length = 32)
    private Set<AirfieldType> types = new LinkedHashSet<>();

    @Column(name = "website_url", length = AirfieldMetadata.WEBSITE_URL_MAX_LENGTH)
    private String websiteUrl;

    @Column(name = "madb_id", length = AirfieldMetadata.MADB_ID_MAX_LENGTH)
    private String madbId;

    protected Airfield() {
    }

    public Airfield(String name, Double latitude, Double longitude) {
        this(name, latitude, longitude, new AirfieldMetadata.Values(null, Set.of(), null, null));
    }

    public Airfield(String name, Double latitude, Double longitude, AirfieldMetadata.Values metadata) {
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.elevationMeters = metadata.elevationMeters();
        this.types = new LinkedHashSet<>(metadata.types());
        this.websiteUrl = metadata.websiteUrl();
        this.madbId = metadata.madbId();
    }

    public String getName() {
        return name;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public Double getElevationMeters() {
        return elevationMeters;
    }

    public Set<AirfieldType> getTypes() {
        return Set.copyOf(types);
    }

    public String getWebsiteUrl() {
        return websiteUrl;
    }

    public String getMadbId() {
        return madbId;
    }

    public void update(String name, Double latitude, Double longitude) {
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public void update(String name, Double latitude, Double longitude, AirfieldMetadata.Values metadata) {
        update(name, latitude, longitude);
        this.elevationMeters = metadata.elevationMeters();
        this.types = new LinkedHashSet<>(metadata.types());
        this.websiteUrl = metadata.websiteUrl();
        this.madbId = metadata.madbId();
    }
}