package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ProtectedApi
public class FlightWeatherBackfillController {
    private static final String PREVIEW_DESCRIPTION = "Returns the number of flights with at least one missing "
            + "weather or wind measurement field. ADMIN only; reads no request body and writes no row, audit "
            + "entry, or token.";
    private static final String APPLY_DESCRIPTION = "Fills only null weather and wind measurement fields on "
            + "eligible flights from GeoSphere Austria suggestions. ADMIN only; existing non-null values, the "
            + "free-text weather field, and all other flight fields stay unchanged. Stops without further provider "
            + "calls when a provider rate limit response is received and reports partial counts.";

    private final FlightWeatherBackfillService backfillService;

    public FlightWeatherBackfillController(FlightWeatherBackfillService backfillService) {
        this.backfillService = backfillService;
    }

    @RequestMapping(value = "/api/flights/weather-backfill/preview", method = RequestMethod.GET,
            produces = "application/json")
    @Operation(tags = {"Flights"}, operationId = "previewFlightWeatherBackfill",
            summary = "Preview missing flight weather values", description = PREVIEW_DESCRIPTION)
    @SuccessfulResponse(errors = {403})
    public FlightWeatherBackfillPreviewResponse preview() {
        return backfillService.preview();
    }

    @RequestMapping(value = "/api/flights/weather-backfill", method = RequestMethod.POST,
            produces = "application/json")
    @Operation(tags = {"Flights"}, operationId = "applyFlightWeatherBackfill",
            summary = "Fill missing flight weather values", description = APPLY_DESCRIPTION)
    @SuccessfulResponse(errors = {403})
    public FlightWeatherBackfillResponse apply() {
        return backfillService.apply();
    }
}
