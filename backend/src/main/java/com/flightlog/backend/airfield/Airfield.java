package com.flightlog.backend.airfield;

import com.flightlog.backend.common.persistence.BaseEntity;
import com.flightlog.backend.pilot.Pilot;
import jakarta.persistence.Column;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.JoinTable;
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

    @Embedded
    private AeroclubSource aeroclub;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_pilot_id")
    private Pilot ownerPilot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, columnDefinition = "varchar(16) default 'PUBLIC'")
    private AirfieldVisibility visibility = AirfieldVisibility.PUBLIC;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "airfield_shared_pilots",
            joinColumns = @JoinColumn(name = "airfield_id"),
            inverseJoinColumns = @JoinColumn(name = "pilot_id"),
            uniqueConstraints = @UniqueConstraint(name = "uk_airfield_shared_pilot",
                    columnNames = {"airfield_id", "pilot_id"}))
    private Set<Pilot> sharedPilots = new LinkedHashSet<>();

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

    public AeroclubSource getAeroclub() {
        return aeroclub;
    }

    public void setAeroclub(AeroclubSource value) {
        aeroclub = value;
    }

    public Pilot getOwnerPilot() {
        return ownerPilot;
    }

    public AirfieldVisibility getVisibility() {
        return visibility;
    }

    public Set<Pilot> getSharedPilots() {
        return Set.copyOf(sharedPilots);
    }

    public boolean sharesWith(Long pilotId) {
        return sharedPilots.stream().anyMatch(pilot -> pilot.getId().equals(pilotId));
    }

    public boolean addShare(Pilot pilot) {
        return sharedPilots.add(pilot);
    }

    public boolean removeShare(Long pilotId) {
        return sharedPilots.removeIf(pilot -> pilot.getId().equals(pilotId));
    }

    public void replaceShares(Set<Pilot> pilots) {
        sharedPilots.clear();
        sharedPilots.addAll(pilots);
    }

    public void updatePrivacy(Pilot owner, AirfieldVisibility nextVisibility) {
        ownerPilot = owner;
        visibility = nextVisibility;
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