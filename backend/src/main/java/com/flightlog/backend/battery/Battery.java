package com.flightlog.backend.battery;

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
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "batteries", uniqueConstraints = @UniqueConstraint(name = "uk_batteries_transfer_key",
        columnNames = "transfer_key"))
public class Battery extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pilot_id", nullable = false)
    private Pilot pilot;

    @ManyToMany
    @JoinTable(name = "battery_pilots",
            joinColumns = @JoinColumn(name = "battery_id"),
            inverseJoinColumns = @JoinColumn(name = "pilot_id"),
            uniqueConstraints = @UniqueConstraint(columnNames = {"battery_id", "pilot_id"}))
    private Set<Pilot> pilots = new HashSet<>();

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false)
    private Integer cellCount;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal capacity;

    @Column(precision = 8, scale = 2)
    private BigDecimal cRating;

    @Column(name = "charge_c_rating", precision = 8, scale = 2)
    private BigDecimal chargeCRating;

    @Column(name = "max_discharge_c_rating", precision = 8, scale = 2)
    private BigDecimal maxDischargeCRating;

    @Column(columnDefinition = "text")
    private String manufacturer;

    @Column(columnDefinition = "text")
    private String batteryType;

    @Column
    private Integer cycles;

    @Column
    private LocalDate purchaseDate;

    @Convert(converter = BigDecimalTextConverter.class)
    @Column(columnDefinition = "text")
    private BigDecimal weightGrams;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BatteryStatus status;

    @Column(name = "health_score")
    private Integer healthScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "health_status", length = 16)
    private BatteryHealthStatus healthStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "health_trend", length = 16)
    private BatteryHealthTrend healthTrend;

    @Column(name = "health_algorithm_version")
    private Integer healthAlgorithmVersion;

    protected Battery() {
    }

    public Battery(Pilot pilot, String name, Integer cellCount, BigDecimal capacity, BigDecimal cRating) {
        this.pilot = pilot;
        this.pilots.add(pilot);
        this.name = name;
        this.cellCount = cellCount;
        this.capacity = capacity;
        this.cRating = cRating;
        this.cycles = 0;
        this.status = BatteryStatus.ACTIVE;
    }

    public void initializeDevelopmentState(Integer cycles, BatteryStatus status) {
        this.cycles = cycles;
        this.status = status;
    }

    public Pilot getPilot() {
        return pilot;
    }

    public Set<Pilot> getPilots() {
        return pilots;
    }

    public boolean hasPilot(Long pilotId) {
        return pilots.stream().anyMatch(associated -> associated.getId().equals(pilotId));
    }

    public boolean addPilot(Pilot associatedPilot) {
        return pilots.add(associatedPilot);
    }

    public boolean removePilot(Pilot associatedPilot) {
        boolean removed = pilots.removeIf(associated -> associated.getId().equals(associatedPilot.getId()));
        if (removed && pilot != null && pilot.getId().equals(associatedPilot.getId())) {
            pilot = lowestPilot(pilots).orElse(pilot);
        }
        return removed;
    }

    public void replacePilots(List<Pilot> associatedPilots) {
        pilot = lowestPilot(associatedPilots).orElse(pilot);
        pilots.clear();
        pilots.addAll(associatedPilots);
    }

    private java.util.Optional<Pilot> lowestPilot(java.util.Collection<Pilot> associatedPilots) {
        return associatedPilots.stream().min(Comparator.comparing(Pilot::getId));
    }

    public String getName() {
        return name;
    }

    public Integer getCellCount() {
        return cellCount;
    }

    public BigDecimal getCapacity() {
        return capacity;
    }

    public BigDecimal getCRating() {
        return cRating;
    }

    public BigDecimal getChargeCRating() {
        return chargeCRating;
    }

    public BigDecimal getMaxDischargeCRating() {
        return maxDischargeCRating;
    }

    public String getManufacturer() {
        return manufacturer;
    }

    public String getBatteryType() {
        return batteryType;
    }

    public Integer getCycles() {
        return cycles;
    }

    public LocalDate getPurchaseDate() {
        return purchaseDate;
    }

    public BatteryStatus getStatus() {
        return status;
    }

    public boolean isActive() {
        return status == BatteryStatus.ACTIVE;
    }

    public BigDecimal getWeightGrams() {
        return weightGrams;
    }

    public void update(String name, Integer cellCount, BigDecimal capacity, BigDecimal cRating) {
        this.name = name;
        this.cellCount = cellCount;
        this.capacity = capacity;
        this.cRating = cRating;
    }

    public void restoreBackupFields(BackupValues values) {
        replacePilots(values.pilots());
        this.name = values.name();
        this.cellCount = values.cellCount();
        this.capacity = values.capacity();
        this.cRating = values.cRating();
        this.weightGrams = values.weightGrams();
        this.cycles = values.cycles();
        this.purchaseDate = values.purchaseDate();
        this.status = values.status();
    }

    public void incrementCycles() {
        if (cycles != null) {
            cycles++;
        }
    }

    public void setCycles(Integer cycles) {
        this.cycles = cycles;
    }

    public void setMetadata(String manufacturer, String batteryType,
            BigDecimal chargeCRating, BigDecimal maxDischargeCRating) {
        this.manufacturer = manufacturer;
        this.batteryType = batteryType;
        this.chargeCRating = chargeCRating;
        this.maxDischargeCRating = maxDischargeCRating;
    }

    public void setPurchaseDate(LocalDate purchaseDate) {
        this.purchaseDate = purchaseDate;
    }

    public void setWeightGrams(BigDecimal weightGrams) {
        this.weightGrams = weightGrams;
    }

    public void retire() {
        status = BatteryStatus.RETIRED;
    }

    public void setStatus(BatteryStatus status) {
        this.status = status;
    }

    public Integer getHealthScore() {
        return healthScore;
    }

    public BatteryHealthStatus getHealthStatus() {
        return healthStatus;
    }

    public BatteryHealthTrend getHealthTrend() {
        return healthTrend;
    }

    public Integer getHealthAlgorithmVersion() {
        return healthAlgorithmVersion;
    }

    public void updateHealth(Integer score, BatteryHealthStatus status, BatteryHealthTrend trend,
            Integer algorithmVersion) {
        if (!java.util.Objects.equals(healthScore, score)) {
            healthScore = score;
        }
        if (!java.util.Objects.equals(healthStatus, status)) {
            healthStatus = status;
        }
        if (!java.util.Objects.equals(healthTrend, trend)) {
            healthTrend = trend;
        }
        if (!java.util.Objects.equals(healthAlgorithmVersion, algorithmVersion)) {
            healthAlgorithmVersion = algorithmVersion;
        }
    }

    public record BackupValues(List<Pilot> pilots, String name, Integer cellCount, BigDecimal capacity,
            BigDecimal cRating, BigDecimal weightGrams, Integer cycles, LocalDate purchaseDate,
            BatteryStatus status) {
    }
}
