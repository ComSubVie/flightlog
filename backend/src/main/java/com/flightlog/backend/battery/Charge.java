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
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "charges")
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

    protected Charge() {
    }

    public Charge(Long batteryId, Instant chargedAt, BigDecimal capacityCharged, List<BigDecimal> cellVoltages) {
        this.batteryId = batteryId;
        this.chargedAt = chargedAt;
        this.capacityCharged = capacityCharged;
        this.cellVoltages = new ArrayList<>(cellVoltages);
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
}