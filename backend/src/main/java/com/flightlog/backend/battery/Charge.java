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

    @Column(name = "health_score")
    private Integer healthScore;

    @Column(name = "health_algorithm_version")
    private Integer healthAlgorithmVersion;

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
        if (healthScore != null) {
            return new ScoredVoltages(cellVoltages, healthScore);
        }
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

    public Integer getHealthScore() {
        return healthScore;
    }

    public Integer getHealthAlgorithmVersion() {
        return healthAlgorithmVersion;
    }

    public void updateHealth(Integer score, Integer algorithmVersion) {
        if (!java.util.Objects.equals(healthScore, score)) {
            healthScore = score;
        }
        if (!java.util.Objects.equals(healthAlgorithmVersion, algorithmVersion)) {
            healthAlgorithmVersion = algorithmVersion;
        }
    }

    static final class ScoredVoltages extends java.util.AbstractList<BigDecimal> {
        private final List<BigDecimal> values;
        private final Integer healthScore;

        ScoredVoltages(List<BigDecimal> values, Integer healthScore) {
            this.values = List.copyOf(values);
            this.healthScore = healthScore;
        }

        Integer healthScore() {
            return healthScore;
        }

        @Override
        public BigDecimal get(int index) {
            return values.get(index);
        }

        @Override
        public int size() {
            return values.size();
        }
    }
}