package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

public class FlightDayQuery {
    private static final int DEFAULT_SIZE = 20;
    private static final String PARSE_ERROR = "Request could not be parsed";

    @Schema(description = "Optional pilot ID filter. Missing or blank applies no filter; an unknown numeric ID "
            + "returns an empty page; non-numeric text returns 400.", type = "integer", format = "int64")
    private String pilotId;
    @Schema(description = "Optional model ID filter. Missing or blank applies no filter; an unknown numeric ID "
            + "returns an empty page; non-numeric text returns 400.", type = "integer", format = "int64")
    private String modelId;
    @Schema(description = "Optional airfield ID filter. Missing or blank applies no filter; an unknown ID or an "
            + "airfield the caller cannot read returns an empty page; non-numeric text returns 400.",
            type = "integer", format = "int64")
    private String airfieldId;
    @Schema(description = "Optional battery ID filter; matches flights that use this battery. Missing or blank "
            + "applies no filter; an unknown numeric ID returns an empty page; non-numeric text returns 400.",
            type = "integer", format = "int64")
    private String batteryId;
    @Schema(description = "Optional inclusive UTC start date in YYYY-MM-DD format. Missing or blank applies no "
            + "filter; an invalid date or a fromDate after toDate returns 400.", type = "string", format = "date")
    private String fromDate;
    @Schema(description = "Optional inclusive UTC end date in YYYY-MM-DD format; takeoffs before 00:00 UTC on the "
            + "next day are included. Missing or blank applies no filter; an invalid date returns 400.",
            type = "string", format = "date")
    private String toDate;
    @Schema(description = "Optional zero-based page number. Missing defaults to 0; negative or non-numeric values "
            + "return 400.", minimum = "0", defaultValue = "0")
    private int page;
    @Schema(description = "Optional page size from 1 through 100. Missing defaults to 20; out-of-range or "
            + "non-numeric values return 400.", minimum = "1", maximum = "100", defaultValue = "20")
    private int size = DEFAULT_SIZE;

    public String getPilotId() {
        return pilotId;
    }

    public void setPilotId(String pilotId) {
        this.pilotId = pilotId;
    }

    public String getModelId() {
        return modelId;
    }

    public void setModelId(String modelId) {
        this.modelId = modelId;
    }

    public String getAirfieldId() {
        return airfieldId;
    }

    public void setAirfieldId(String airfieldId) {
        this.airfieldId = airfieldId;
    }

    public String getBatteryId() {
        return batteryId;
    }

    public void setBatteryId(String batteryId) {
        this.batteryId = batteryId;
    }

    public String getFromDate() {
        return fromDate;
    }

    public void setFromDate(String fromDate) {
        this.fromDate = fromDate;
    }

    public String getToDate() {
        return toDate;
    }

    public void setToDate(String toDate) {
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

    FlightListParameters toFilters() {
        FlightListParameters filters = new FlightListParameters();
        filters.setPilotId(id(pilotId));
        filters.setModelId(id(modelId));
        filters.setAirfieldId(id(airfieldId));
        filters.setBatteryId(id(batteryId));
        filters.setFromDate(date(fromDate));
        filters.setToDate(date(toDate));
        return filters;
    }

    private static Long id(String value) {
        String trimmed = trimmedOrNull(value);
        if (trimmed == null) {
            return null;
        }
        try {
            return Long.valueOf(trimmed);
        } catch (NumberFormatException exception) {
            throw ApiException.badRequest(PARSE_ERROR);
        }
    }

    private static LocalDate date(String value) {
        String trimmed = trimmedOrNull(value);
        if (trimmed == null) {
            return null;
        }
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException exception) {
            throw ApiException.badRequest(PARSE_ERROR);
        }
    }

    private static String trimmedOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
