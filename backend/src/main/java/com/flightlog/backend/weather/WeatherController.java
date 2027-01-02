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
    private static final String OPERATION_DESCRIPTION = "Returns a weather, wind, air pressure, humidity, sun "
            + "duration, and weather category suggestion for a read-only airfield. The backend selects the "
            + "nearest active GeoSphere Austria klima-v2-10min station within 50 km of the airfield coordinates "
            + "and reads the closest 10-minute observation at the takeoff time, and selects the nearest active "
            + "GeoSphere Austria SYNOP station within 50 km of the airfield coordinates and reads the closest "
            + "hourly observation at the takeoff time to derive a weather category. `ADMIN`, `PILOT`, and "
            + "`VIEWER` callers may read it when they can read the airfield. Provider failures, missing "
            + "stations, missing usable parameters, or malformed provider responses leave the affected values "
            + "null; when no numeric value or category is available, `available` is false and every other "
            + "property null. The user may overwrite every suggested value before saving.";
    private static final String AIRFIELD_CONDITIONS_DESCRIPTION = "Returns current airfield conditions and a "
            + "12-hour hourly forecast for a read-only airfield. The backend selects the nearest active GeoSphere "
            + "Austria klima-v2-10min station within 50 km of the airfield coordinates and reads the latest "
            + "available 10-minute observation at or before the current time for the numeric measurements, "
            + "selects the nearest active GeoSphere Austria SYNOP station within 50 km of the airfield "
            + "coordinates and reads the latest available hourly observation at or before the current time to "
            + "derive a weather category, and reads the hourly point forecast for the nearest `nwp-v2-1h-1km` grid "
            + "point for the next 12 hours. `ADMIN`, `PILOT`, and `VIEWER` callers may read it when they can read "
            + "the airfield. Provider failures, missing stations, missing usable parameters, or malformed provider "
            + "responses leave the affected values null or the forecast array empty and never change the status. "
            + "The endpoint reads no request body and writes no row, audit entry, or token.";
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

    @GetMapping("/airfield-conditions")
    @Operation(tags = {"Weather"}, operationId = "getAirfieldConditions",
            summary = "Show current airfield conditions and a 12-hour forecast",
            description = AIRFIELD_CONDITIONS_DESCRIPTION)
    @SuccessfulResponse(errors = {404})
    public AirfieldConditionsResponse airfieldConditions(
            @Parameter(description = AIRFIELD_ID_DESCRIPTION, required = true,
                    schema = @Schema(type = "integer", format = "int64", minimum = "1"))
            @RequestParam String airfieldId) {
        return weatherService.airfieldConditions(airfieldId);
    }
}
