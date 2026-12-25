package com.flightlog.backend.model;

import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/models", produces = "application/json")
@Tag(name = "Statistics")
@ProtectedApi
public class ModelStatisticsController {
    private final ModelStatisticsService modelStatisticsService;

    public ModelStatisticsController(ModelStatisticsService modelStatisticsService) {
        this.modelStatisticsService = modelStatisticsService;
    }

    @GetMapping("/{id}/statistics")
    @Operation(operationId = "getModelStatistics", summary = "Get flight statistics for a model",
            description = "Returns all-time flight summary, activity, and footprint statistics for one model, "
                    + "including flight counts since the latest maintenance entry. All authenticated roles can read "
                    + "it; unreadable airfields are grouped as one hidden entry. The response is a single aggregate "
                    + "object and is not paginated.")
    @SuccessfulResponse(errors = {404})
    public ModelStatisticsResponse get(@PathVariable Long id) {
        return modelStatisticsService.statistics(id);
    }
}
