package com.flightlog.backend.battery;

import com.flightlog.backend.common.persistence.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "charges", uniqueConstraints = @UniqueConstraint(name = "uk_charges_transfer_key",
        columnNames = "transfer_key"))
public class Charge extends BaseEntity {
    @Column(name = "battery_id", nullable = false)
    private Long batteryId;

    @Column(nullable = false)
    private Instant chargedAt;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal capacityCharged;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "charge_cell_voltages", joinColumns = @JoinColumn(name = "charge_id"))
    @Column(name = "voltage", nullable = false, precision = 5, scale = 3)
    @OrderColumn(name = "cell_index")
    private List<BigDecimal> cellVoltages = new ArrayList<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "charge_cell_resistances", joinColumns = @JoinColumn(name = "charge_id"))
    @Column(name = "resistance_milliohms", nullable = false, precision = 19, scale = 9)
    @OrderColumn(name = "cell_index")
    private List<BigDecimal> cellResistances;

    protected Charge() {
    }

    public Charge(Long batteryId, Instant chargedAt, BigDecimal capacityCharged, List<BigDecimal> cellVoltages,
            List<BigDecimal> cellResistances) {
        this.batteryId = batteryId;
        this.chargedAt = chargedAt;
        this.capacityCharged = capacityCharged;
        this.cellVoltages = new ArrayList<>(cellVoltages);
        this.cellResistances = cellResistances == null ? null : new ArrayList<>(cellResistances);
    }

    public Long getBatteryId() {
        return batteryId;
    }

    public Instant getChargedAt() {
        return chargedAt;
    }

    public BigDecimal getCapacityCharged() {
        return capacityCharged;
    }

    public List<BigDecimal> getCellVoltages() {
        return List.copyOf(cellVoltages);
    }

    public List<BigDecimal> getCellResistances() {
        return cellResistances == null || cellResistances.isEmpty() ? null : List.copyOf(cellResistances);
    }

    public void restoreBackupFields(Long batteryId, Instant chargedAt, BigDecimal capacityCharged,
            List<BigDecimal> cellVoltages, List<BigDecimal> cellResistances) {
        this.batteryId = batteryId;
        this.chargedAt = chargedAt;
        this.capacityCharged = capacityCharged;
        this.cellVoltages = new ArrayList<>(cellVoltages);
        this.cellResistances = cellResistances == null ? null : new ArrayList<>(cellResistances);
    }
}