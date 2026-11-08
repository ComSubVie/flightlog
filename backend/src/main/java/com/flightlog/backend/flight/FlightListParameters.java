package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public class FlightListParameters {
    private static final int DEFAULT_SIZE = 20;
    private Long pilotId;
    private Long modelId;
    private Long airfieldId;
    private Long batteryId;
    private LocalDate fromDate;
    private LocalDate toDate;
    @Schema(minimum = "0", defaultValue = "0")
    private int page;
    @Schema(minimum = "1", maximum = "100", defaultValue = "20")
    private int size = DEFAULT_SIZE;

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

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getSize() {
        return size;
    }

    public void setSize(int size) {
        this.size = size;
    }
}