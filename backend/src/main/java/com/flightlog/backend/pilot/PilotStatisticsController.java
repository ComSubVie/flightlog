package com.flightlog.backend.pilot;

import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/pilots", produces = "application/json")
@Tag(name = "Statistics")
@ProtectedApi
public class PilotStatisticsController {
    private final PilotStatisticsService pilotStatisticsService;

    public PilotStatisticsController(PilotStatisticsService pilotStatisticsService) {
        this.pilotStatisticsService = pilotStatisticsService;
    }

    @GetMapping("/{id}/statistics")
    @Operation(operationId = "getPilotStatistics", summary = "Get flight statistics for a pilot",
            description = "Returns all-time flight summary, activity, and footprint statistics for one pilot. All "
                    + "authenticated roles can read it; unreadable airfields are grouped as one hidden entry. The "
                    + "response is a single aggregate object and is not paginated.")
    @SuccessfulResponse(errors = {404})
    public PilotStatisticsResponse get(@PathVariable Long id) {
        return pilotStatisticsService.statistics(id);
    }
}
