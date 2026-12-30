package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/flight-days", produces = "application/json")
@ProtectedApi
public class FlightDayController {
    private final FlightDayService flightDayService;

    public FlightDayController(FlightDayService flightDayService) {
        this.flightDayService = flightDayService;
    }

    @GetMapping
    @Operation(tags = {"Flights"}, operationId = "listFlightDays",
            summary = "List flying-day summaries grouped by UTC takeoff date and airfield",
            description = "Returns one paginated page of flying-day summaries for the matching flights. Flights "
                    + "group by their UTC takeoff date and each airfield the caller can read; matching flights at "
                    + "airfields the caller cannot read combine into one hidden group per UTC date with null "
                    + "airfield identity. All authenticated roles can read it, and it writes no row or audit entry.")
    @SuccessfulResponse
    public PageResponse<FlightDayResponse> list(@ParameterObject FlightDayQuery query) {
        return flightDayService.list(query.toFilters(), query.getPage(), query.getSize());
    }
}
