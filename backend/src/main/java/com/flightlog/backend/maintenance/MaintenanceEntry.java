package com.flightlog.backend.maintenance;

import com.flightlog.backend.common.persistence.BaseEntity;
import com.flightlog.backend.model.AircraftModel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "maintenance_entries")
public class MaintenanceEntry extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "model_id", nullable = false)
    private AircraftModel model;

    @Column(nullable = false)
    private LocalDate date;

    @Column(nullable = false)
    private Boolean testEntry;

    protected MaintenanceEntry() {
    }

    public MaintenanceEntry(AircraftModel model, LocalDate date, Boolean testEntry) {
        this.model = model;
        this.date = date;
        this.testEntry = testEntry;
    }

    public AircraftModel getModel() {
        return model;
    }

    public LocalDate getDate() {
        return date;
    }

    public Boolean getTestEntry() {
        return testEntry;
    }

    public void correct(AircraftModel model, LocalDate date, Boolean testEntry) {
        this.model = model;
        this.date = date;
        this.testEntry = testEntry;
    }
}