package com.flightlog.backend.model;

import com.flightlog.backend.common.persistence.BaseEntity;
import com.flightlog.backend.pilot.Pilot;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "models")
public class AircraftModel extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pilot_id", nullable = false)
    private Pilot pilot;

    @Column(nullable = false, length = 120)
    private String name;

    private LocalDate buildDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ModelStatus status;

    protected AircraftModel() {
    }

    public AircraftModel(Pilot pilot, String name, LocalDate buildDate, ModelStatus status) {
        this.pilot = pilot;
        this.name = name;
        this.buildDate = buildDate;
        this.status = status;
    }

    public Pilot getPilot() {
        return pilot;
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

    public void update(String name, LocalDate buildDate, ModelStatus status) {
        this.name = name;
        this.buildDate = buildDate;
        this.status = status;
    }

    public void setStatus(ModelStatus status) {
        this.status = status;
    }
}