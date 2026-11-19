package com.flightlog.backend.flight;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

/** Query options shared by flight-import preview and commit endpoints. */
public class FlightImportPreviewQuery {
    @Schema(description = "Input representation", requiredMode = Schema.RequiredMode.REQUIRED,
            allowableValues = {"csv", "xlsx"})
    private String format;
    @Schema(description = "Merge or explicitly scoped replacement", defaultValue = "merge",
            allowableValues = {"merge", "replace"})
    private String mode = FlightImportRequest.MODE_MERGE;
    @Schema(description = "Selected actual-pilot stable keys; repeat for each pilot")
    private List<String> pilotKeys;
    @Schema(description = "Inclusive first UTC calendar date")
    private LocalDate fromDate;
    @Schema(description = "Inclusive last UTC calendar date")
    private LocalDate toDate;

    public String getFormat() {
        return format;
    }

    public void setFormat(String format) {
        this.format = format;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public List<String> getPilotKeys() {
        return pilotKeys;
    }

    public void setPilotKeys(List<String> pilotKeys) {
        this.pilotKeys = pilotKeys;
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

    FlightImportRequest toRequest() {
        FlightImportScope scope = FlightImportRequest.MODE_REPLACE.equals(mode)
                ? new FlightImportScope(pilotKeys, fromDate, toDate) : null;
        return new FlightImportRequest(format, mode, scope, null, false);
    }
}
