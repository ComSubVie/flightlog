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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24, columnDefinition = "varchar(24) default 'OTHER' not null")
    private ModelType type;

    protected AircraftModel() {
    }

    public AircraftModel(Pilot pilot, String name, LocalDate buildDate, ModelStatus status, ModelType type) {
        this.pilot = pilot;
        this.name = name;
        this.buildDate = buildDate;
        this.status = status;
        this.type = type;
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

    public ModelType getType() {
        return type == null ? ModelType.OTHER : type;
    }

    public void update(String name, LocalDate buildDate, ModelStatus status, ModelType type) {
        this.name = name;
        this.buildDate = buildDate;
        this.status = status;
        this.type = type;
    }

    public void setStatus(ModelStatus status) {
        this.status = status;
    }
}