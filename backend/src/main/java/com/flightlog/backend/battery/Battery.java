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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "batteries", uniqueConstraints = @UniqueConstraint(name = "uk_batteries_transfer_key",
        columnNames = "transfer_key"))
public class Battery extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pilot_id", nullable = false)
    private Pilot pilot;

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

    protected Battery() {
    }

    public Battery(Pilot pilot, String name, Integer cellCount, BigDecimal capacity, BigDecimal cRating) {
        this.pilot = pilot;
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

    public BigDecimal getWeightGrams() {
        return weightGrams;
    }

    public void update(String name, Integer cellCount, BigDecimal capacity, BigDecimal cRating) {
        this.name = name;
        this.cellCount = cellCount;
        this.capacity = capacity;
        this.cRating = cRating;
    }

    public void updateLegacyFields(Pilot pilot, LegacyValues values) {
        this.pilot = pilot;
        this.name = values.name();
        this.cellCount = values.cellCount();
        this.capacity = values.capacity();
        this.cRating = values.cRating();
        this.cycles = values.cycles();
        this.purchaseDate = values.purchaseDate();
        this.status = values.status();
    }

    public void restoreBackupFields(BackupValues values) {
        this.pilot = values.pilot();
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

    public record LegacyValues(String name, Integer cellCount, BigDecimal capacity, BigDecimal cRating,
            Integer cycles, LocalDate purchaseDate, BatteryStatus status) {
    }

    public record BackupValues(Pilot pilot, String name, Integer cellCount, BigDecimal capacity, BigDecimal cRating,
            BigDecimal weightGrams, Integer cycles, LocalDate purchaseDate, BatteryStatus status) {
    }
}