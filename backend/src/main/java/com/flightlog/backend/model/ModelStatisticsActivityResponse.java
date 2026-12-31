package com.flightlog.backend.model;

import com.flightlog.backend.flight.FlightStatisticsMonthResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

@Schema(requiredProperties = {"monthly", "lastMaintenanceDate", "flightsSinceLastMaintenance"})
public record ModelStatisticsActivityResponse(
        @Schema(description = "One entry for every calendar month in the caller's preferred timezone from the "
                + "earliest to the latest recorded flight month for this model inclusive, sorted by year and "
                + "month ascending, with zero-flight months included; empty when the model has no recorded "
                + "flights.")
        List<FlightStatisticsMonthResponse> monthly,
        @Schema(types = {"string", "null"}, format = "date",
                description = "Date of the latest maintenance entry for this model, including test entries, "
                        + "choosing the greatest date then the greatest entry ID on a tie; null when the model has "
                        + "no maintenance entries.")
        LocalDate lastMaintenanceDate,
        @Schema(format = "int64", minimum = "0",
                description = "Number of recorded flights for this model whose takeoffAt date in the caller's "
                        + "preferred timezone is strictly after lastMaintenanceDate; equal to the model's total "
                        + "recorded flight count when the model has no maintenance entries; 0 when there are no "
                        + "flights.")
        Long flightsSinceLastMaintenance) {
}
