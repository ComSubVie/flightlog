package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public class FlightTransferQuery {
    @Schema(allowableValues = {"csv", "xlsx"}, requiredMode = Schema.RequiredMode.REQUIRED)
    private String format;
    @Schema(defaultValue = "false")
    private boolean bom;
    private Long pilotId;
    private Long modelId;
    private Long airfieldId;
    private Long batteryId;
    private LocalDate fromDate;
    private LocalDate toDate;

    public String getFormat() {
        return format;
    }

    public void setFormat(String format) {
        this.format = format;
    }

    public boolean isBom() {
        return bom;
    }

    public void setBom(boolean bom) {
        this.bom = bom;
    }

    public Long getPilotId() {
        return pilotId;
    }

    public void setPilotId(Long pilotId) {
        this.pilotId = pilotId;
    }

    public Long getModelId() {
        return modelId;
    }

    public void setModelId(Long modelId) {
        this.modelId = modelId;
    }

    public Long getAirfieldId() {
        return airfieldId;
    }

    public void setAirfieldId(Long airfieldId) {
        this.airfieldId = airfieldId;
    }

    public Long getBatteryId() {
        return batteryId;
    }

    public void setBatteryId(Long batteryId) {
        this.batteryId = batteryId;
    }

    public LocalDate getFromDate() {
        return fromDate;
    }

    public void setFromDate(LocalDate fromDate) {
        this.fromDate = fromDate;
    }

    public LocalDate getToDate() {
        return toDate;
    }

    public void setToDate(LocalDate toDate) {
        this.toDate = toDate;
    }

    public FlightListParameters filters() {
        FlightListParameters filters = new FlightListParameters();
        filters.setPilotId(pilotId);
        filters.setModelId(modelId);
        filters.setAirfieldId(airfieldId);
        filters.setBatteryId(batteryId);
        filters.setFromDate(fromDate);
        filters.setToDate(toDate);
        return filters;
    }
}
