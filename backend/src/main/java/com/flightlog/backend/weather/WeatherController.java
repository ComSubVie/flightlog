package com.flightlog.backend.weather;

import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/weather", produces = "application/json")
@ProtectedApi
public class WeatherController {
    private static final String OPERATION_DESCRIPTION = "Returns a weather, wind, air pressure, humidity, and sun "
            + "duration suggestion for a read-only airfield. The backend selects the nearest active GeoSphere "
            + "Austria klima-v2-10min station within 50 km of the airfield coordinates and reads the closest "
            + "10-minute observation at the takeoff time. `ADMIN`, `PILOT`, and `VIEWER` callers may read it when "
            + "they can read the airfield. A provider failure, missing station, missing usable parameters, or "
            + "malformed provider response returns `200` with `available` false and every other property null. "
            + "The user may overwrite every suggested value before saving.";
    private static final String AIRFIELD_ID_DESCRIPTION = "Readable airfield identifier as a positive 64-bit "
            + "integer. Missing, non-numeric, or non-positive text returns 400; an unknown airfield or an airfield "
            + "the caller cannot read returns 404.";
    private static final String TAKEOFF_AT_DESCRIPTION = "Takeoff instant as an ISO-8601 date-time with offset. "
            + "Missing or invalid text returns 400. The observation uses the 10-minute UTC boundary at or before "
            + "this instant.";

    private final WeatherService weatherService;

    public WeatherController(WeatherService weatherService) {
        this.weatherService = weatherService;
    }

    @GetMapping("/suggestion")
    @Operation(tags = {"Weather"}, operationId = "getWeatherSuggestion",
            summary = "Suggest flight weather from a nearby station",
            description = OPERATION_DESCRIPTION)
    @SuccessfulResponse(errors = {404})
    public WeatherSuggestionResponse suggestion(
            @Parameter(description = AIRFIELD_ID_DESCRIPTION, required = true,
                    schema = @Schema(type = "integer", format = "int64", minimum = "1"))
            @RequestParam String airfieldId,
            @Parameter(description = TAKEOFF_AT_DESCRIPTION, required = true,
                    schema = @Schema(type = "string", format = "date-time"))
            @RequestParam String takeoffAt) {
        return weatherService.suggestion(airfieldId, takeoffAt);
    }
}
