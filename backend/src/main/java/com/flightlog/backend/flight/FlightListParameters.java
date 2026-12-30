package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public class FlightListParameters {
    private static final int DEFAULT_SIZE = 20;
    private static final String SORT_DESCRIPTION = "Optional flight sort key. Missing, empty, or whitespace-only "
            + "applies the default order; surrounding whitespace is trimmed; the value is case-sensitive and must "
            + "be pilotName, modelName, takeoffAt, durationSeconds, or takeoffLandingCount, and any other value "
            + "returns 400.";
    private static final String ORDER_DESCRIPTION = "Optional sort direction, asc or desc. Missing, empty, or "
            + "whitespace-only defaults to desc when sort is present; surrounding whitespace is trimmed; the value "
            + "is case-sensitive; an order without sort or any other value returns 400.";
    private static final String SEARCH_DESCRIPTION = "Optional flight search text. Missing, empty, or "
            + "whitespace-only values apply no filter; otherwise surrounding whitespace is trimmed and a "
            + "case-insensitive substring match is applied to the flight event, weather, pilot name, model name, "
            + "readable airfield name, and any associated battery name.";
    private Long pilotId;
    private Long modelId;
    private Long airfieldId;
    private Long batteryId;
    @Schema(description = SEARCH_DESCRIPTION)
    private String search;
    private LocalDate fromDate;
    private LocalDate toDate;
    @Schema(minimum = "0", defaultValue = "0")
    private int page;
    @Schema(minimum = "1", maximum = "100", defaultValue = "20")
    private int size = DEFAULT_SIZE;
    @Schema(description = SORT_DESCRIPTION, allowableValues = {"pilotName", "modelName", "takeoffAt",
            "durationSeconds", "takeoffLandingCount"})
    private String sort;
    @Schema(description = ORDER_DESCRIPTION, allowableValues = {"asc", "desc"})
    private String order;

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

    public String getSearch() {
        return search;
    }

    public void setSearch(String search) {
        this.search = search;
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

    public String getSort() {
        return sort;
    }

    public void setSort(String sort) {
        this.sort = sort;
    }

    public String getOrder() {
        return order;
    }

    public void setOrder(String order) {
        this.order = order;
    }
}