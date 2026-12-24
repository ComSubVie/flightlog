package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/flight-statistics", produces = "application/json")
@ProtectedApi
public class FlightStatisticsController {
    private final FlightStatisticsService flightStatisticsService;

    public FlightStatisticsController(FlightStatisticsService flightStatisticsService) {
        this.flightStatisticsService = flightStatisticsService;
    }

    @GetMapping
    @Operation(tags = {"Statistics"}, operationId = "getFlightStatistics",
            summary = "Get aggregated flight statistics",
            description = "Returns headline totals, a flight timeline, duration distribution, time patterns, "
                    + "rankings, battery usage, and year-over-year statistics for the matching flights. All "
                    + "authenticated roles can read it; airfields the caller cannot read are grouped as one hidden "
                    + "entry in airfield rankings. The response is a single aggregate object and is not paginated.")
    @SuccessfulResponse
    public FlightStatisticsResponse get(@ParameterObject FlightStatisticsQuery query) {
        return flightStatisticsService.statistics(query.toFilters());
    }
}
