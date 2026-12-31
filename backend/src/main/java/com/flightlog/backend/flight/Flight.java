package com.flightlog.backend.flight;

import com.flightlog.backend.airfield.Airfield;
import com.flightlog.backend.battery.Battery;
import com.flightlog.backend.common.persistence.BaseEntity;
import com.flightlog.backend.model.AircraftModel;
import com.flightlog.backend.pilot.Pilot;
import jakarta.persistence.Column;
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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "flights", uniqueConstraints = @UniqueConstraint(name = "uk_flights_transfer_key",
        columnNames = "transfer_key"))
public class Flight extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pilot_id", nullable = false)
    private Pilot pilot;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "airfield_id", nullable = false)
    private Airfield airfield;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "model_id", nullable = false)
    private AircraftModel model;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "flight_batteries", joinColumns = @JoinColumn(name = "flight_id"),
            inverseJoinColumns = @JoinColumn(name = "battery_id"))
    private Set<Battery> batteries = new HashSet<>();

    @Column(nullable = false)
    private Instant takeoffAt;

    @Column(nullable = false)
    private Integer durationSeconds;

    @Min(1)
    @Max(Integer.MAX_VALUE)
    @Column(nullable = false)
    private Integer takeoffLandingCount = 1;

    @Column(length = 2000)
    private String event;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private BatteryConnectionMode batteryConnectionMode;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private FlightPurpose purpose;

    @Column(length = 200)
    private String weather;

    @Column(columnDefinition = "text")
    private String temperatureCelsius;

    @Column(columnDefinition = "text")
    private String windSpeedKmh;

    @Column(columnDefinition = "text")
    private String windGustKmh;

    private Integer windDirectionDegrees;

    @Column(columnDefinition = "text")
    private String airPressureHpa;

    @Column(columnDefinition = "text")
    private String humidityPercent;

    private Integer sunDurationSeconds;

    @Column(length = 16)
    private String weatherCategory;

    @Column(columnDefinition = "text")
    private String energyUsedWh;

    @Column(columnDefinition = "text")
    private String fuelUsedMl;

    private Integer motorRunTimeSeconds;

    protected Flight() {
    }

    public Flight(Pilot pilot, Airfield airfield, AircraftModel model, Set<Battery> batteries) {
        this.pilot = pilot;
        this.airfield = airfield;
        this.model = model;
        this.batteries = new HashSet<>(batteries);
    }

    public Pilot getPilot() {
        return pilot;
    }

    public Airfield getAirfield() {
        return airfield;
    }

    public AircraftModel getModel() {
        return model;
    }

    public Set<Battery> getBatteries() {
        return batteries;
    }

    public Instant getTakeoffAt() {
        return takeoffAt;
    }

    public Integer getDurationSeconds() {
        return durationSeconds;
    }

    public Integer getTakeoffLandingCount() {
        return takeoffLandingCount;
    }

    public String getEvent() {
        return event;
    }

    public BatteryConnectionMode getBatteryConnectionMode() {
        return batteryConnectionMode;
    }

    public FlightPurpose getPurpose() {
        return purpose;
    }

    public String getWeather() {
        return weather;
    }

    public String getTemperatureCelsius() {
        return temperatureCelsius;
    }

    public String getWindSpeedKmh() {
        return windSpeedKmh;
    }

    public String getWindGustKmh() {
        return windGustKmh;
    }

    public Integer getWindDirectionDegrees() {
        return windDirectionDegrees;
    }

    public String getAirPressureHpa() {
        return airPressureHpa;
    }

    public String getHumidityPercent() {
        return humidityPercent;
    }

    public Integer getSunDurationSeconds() {
        return sunDurationSeconds;
    }

    public String getWeatherCategory() {
        return weatherCategory;
    }

    public String getEnergyUsedWh() {
        return energyUsedWh;
    }

    public String getFuelUsedMl() {
        return fuelUsedMl;
    }

    public Integer getMotorRunTimeSeconds() {
        return motorRunTimeSeconds;
    }

    public void setFlightDetails(Instant takeoffAt, Integer durationSeconds, String event,
            BatteryConnectionMode batteryConnectionMode) {
        setFlightDetails(takeoffAt, durationSeconds, takeoffLandingCount, event, batteryConnectionMode);
    }

    public void setFlightDetails(Instant takeoffAt, Integer durationSeconds, Integer takeoffLandingCount,
            String event, BatteryConnectionMode batteryConnectionMode) {
        this.takeoffAt = takeoffAt;
        this.durationSeconds = durationSeconds;
        this.takeoffLandingCount = takeoffLandingCount == null ? 1 : takeoffLandingCount;
        this.event = event;
        this.batteryConnectionMode = batteryConnectionMode;
    }

    public void setFlightContext(FlightContext.Values values) {
        this.purpose = values.purpose();
        this.weather = values.weather();
        this.temperatureCelsius = values.temperatureCelsiusText();
        this.windSpeedKmh = values.windSpeedKmhText();
        this.windGustKmh = values.windGustKmhText();
        this.windDirectionDegrees = values.windDirectionDegrees();
        this.airPressureHpa = values.airPressureHpaText();
        this.humidityPercent = values.humidityPercentText();
        this.sunDurationSeconds = values.sunDurationSeconds();
        this.weatherCategory = values.weatherCategoryName();
        this.energyUsedWh = values.energyUsedWhText();
        this.fuelUsedMl = values.fuelUsedMlText();
        this.motorRunTimeSeconds = values.motorRunTimeSeconds();
    }

    public void updateResources(Pilot pilot, Airfield airfield, AircraftModel model, Set<Battery> batteries) {
        this.pilot = pilot;
        this.airfield = airfield;
        this.model = model;
        this.batteries = new HashSet<>(batteries);
    }

    public void restoreBackupFields(BackupValues values) {
        updateResources(values.pilot(), values.airfield(), values.model(), values.batteries());
        setFlightDetails(values.takeoffAt(), values.durationSeconds(), values.takeoffLandingCount(),
                values.event(), values.connectionMode());
        setFlightContext(values.context());
    }

    public record BackupValues(Pilot pilot, Airfield airfield, AircraftModel model, Set<Battery> batteries,
            Instant takeoffAt, Integer durationSeconds, Integer takeoffLandingCount, String event,
            BatteryConnectionMode connectionMode, FlightContext.Values context) {
    }
}