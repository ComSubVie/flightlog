package com.flightlog.backend.model;

import com.flightlog.backend.common.persistence.BaseEntity;
import com.flightlog.backend.common.persistence.BigDecimalTextConverter;
import com.flightlog.backend.pilot.Pilot;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.JoinTable;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "models", uniqueConstraints = @UniqueConstraint(name = "uk_models_transfer_key",
        columnNames = "transfer_key"))
public class AircraftModel extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pilot_id", nullable = false)
    private Pilot pilot;

    @ManyToMany
    @JoinTable(name = "model_pilots",
            joinColumns = @JoinColumn(name = "model_id"),
            inverseJoinColumns = @JoinColumn(name = "pilot_id"),
            uniqueConstraints = @UniqueConstraint(columnNames = {"model_id", "pilot_id"}))
    private Set<Pilot> pilots = new HashSet<>();

    @Column(nullable = false, length = 120)
    private String name;

    private LocalDate buildDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ModelStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24, columnDefinition = "varchar(24) default 'OTHER' not null")
    private ModelType type;

    @Column(precision = 10, scale = 0)
    private Integer minBatteryCells;

    @Column(precision = 10, scale = 0)
    private Integer maxBatteryCells;

    @Convert(converter = BigDecimalTextConverter.class)
    @Column(columnDefinition = "text")
    private java.math.BigDecimal minBatteryCapacity;

    @Convert(converter = BigDecimalTextConverter.class)
    @Column(columnDefinition = "text")
    private java.math.BigDecimal maxBatteryCapacity;

    @Convert(converter = BigDecimalTextConverter.class)
    @Column(columnDefinition = "text")
    private java.math.BigDecimal minBatteryWeightGrams;

    @Convert(converter = BigDecimalTextConverter.class)
    @Column(columnDefinition = "text")
    private java.math.BigDecimal maxBatteryWeightGrams;

    @Column(name = "wingspan_mm")
    private Integer wingspanMm;

    @Column(name = "length_mm")
    private Integer lengthMm;

    @Convert(converter = BigDecimalTextConverter.class)
    @Column(name = "weight_grams", columnDefinition = "text")
    private java.math.BigDecimal weightGrams;

    @Column(length = ModelMetadata.MANUFACTURER_MAX_LENGTH)
    private String manufacturer;

    @Column(name = "source_url", length = ModelMetadata.SOURCE_URL_MAX_LENGTH)
    private String sourceUrl;

    @Column(length = ModelMetadata.NOTES_MAX_LENGTH)
    private String notes;

    protected AircraftModel() {
    }

    public AircraftModel(Pilot pilot, String name, LocalDate buildDate, ModelStatus status, ModelType type) {
        this.pilot = pilot;
        this.pilots.add(pilot);
        this.name = name;
        this.buildDate = buildDate;
        this.status = status;
        this.type = type;
    }

    public Pilot getPilot() {
        return pilot;
    }

    public Set<Pilot> getPilots() {
        return pilots;
    }

    public boolean hasPilot(Long pilotId) {
        return pilots.stream().anyMatch(pilot -> pilot.getId().equals(pilotId));
    }

    public boolean addPilot(Pilot pilot) {
        return pilots.add(pilot);
    }

    public boolean removePilot(Pilot pilot) {
        return pilots.removeIf(associated -> associated.getId().equals(pilot.getId()));
    }

    public void replacePilots(List<Pilot> associatedPilots) {
        pilot = associatedPilots.getFirst();
        pilots.clear();
        pilots.addAll(associatedPilots);
    }

    public String getName() {
        return name;
    }

    public LocalDate getBuildDate() {
        return buildDate;
    }

    public ModelStatus getStatus() {
        return status;
    }

    public ModelType getType() {
        return type == null ? ModelType.OTHER : type;
    }

    public BatteryCompatibilityResponse getBatteryCompatibility() {
        if (!hasBatteryCompatibility()) {
            return null;
        }
        return new BatteryCompatibilityResponse(minBatteryCells, maxBatteryCells, minBatteryCapacity,
                maxBatteryCapacity, minBatteryWeightGrams, maxBatteryWeightGrams);
    }

    public Integer getWingspanMm() {
        return wingspanMm;
    }

    public Integer getLengthMm() {
        return lengthMm;
    }

    public java.math.BigDecimal getWeightGrams() {
        return weightGrams;
    }

    public String getManufacturer() {
        return manufacturer;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public String getNotes() {
        return notes;
    }

    public void setMetadata(ModelMetadata.Values metadata) {
        wingspanMm = metadata.wingspanMm();
        lengthMm = metadata.lengthMm();
        weightGrams = metadata.weightGrams();
        manufacturer = metadata.manufacturer();
        sourceUrl = metadata.sourceUrl();
        notes = metadata.notes();
    }

    private boolean hasBatteryCompatibility() {
        return hasCellBounds() || hasCapacityBounds() || hasWeightBounds();
    }

    private boolean hasCellBounds() {
        return minBatteryCells != null || maxBatteryCells != null;
    }

    private boolean hasCapacityBounds() {
        return minBatteryCapacity != null || maxBatteryCapacity != null;
    }

    private boolean hasWeightBounds() {
        return minBatteryWeightGrams != null || maxBatteryWeightGrams != null;
    }

    public void update(String name, LocalDate buildDate, ModelStatus status, ModelType type,
            BatteryCompatibilityRequest batteryCompatibility) {
        this.name = name;
        this.buildDate = buildDate;
        this.status = status;
        this.type = type;
        setBatteryCompatibility(batteryCompatibility);
    }

    public void setBatteryCompatibility(BatteryCompatibilityRequest guide) {
        BatteryCompatibilityRequest value = guide == null || guide.hasNoBounds() ? null : guide;
        if (value == null) {
            clearBatteryCompatibility();
            return;
        }
        minBatteryCells = toInteger(value.minCells());
        maxBatteryCells = toInteger(value.maxCells());
        minBatteryCapacity = value.minCapacity();
        maxBatteryCapacity = value.maxCapacity();
        minBatteryWeightGrams = value.minWeightGrams();
        maxBatteryWeightGrams = value.maxWeightGrams();
    }

    private Integer toInteger(java.math.BigDecimal value) {
        return value == null ? null : value.intValueExact();
    }

    private void clearBatteryCompatibility() {
        minBatteryCells = null;
        maxBatteryCells = null;
        minBatteryCapacity = null;
        maxBatteryCapacity = null;
        minBatteryWeightGrams = null;
        maxBatteryWeightGrams = null;
    }

    public void setStatus(ModelStatus status) {
        this.status = status;
    }
}