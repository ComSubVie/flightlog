package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.Pagination;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/flight-transfers/references", produces = "application/json")
@Tag(name = "Flight transfers")
@ProtectedApi
public class FlightReferenceController {
    private final FlightReferenceService flightReferenceService;

    public FlightReferenceController(FlightReferenceService flightReferenceService) {
        this.flightReferenceService = flightReferenceService;
    }

    @GetMapping
    @Operation(summary = "List permitted stable-key flight references")
    @SuccessfulResponse
    @Pagination
    public PageResponse<FlightReferenceResponse> list(
            @Parameter(description = "Resource kind", schema = @Schema(allowableValues =
                    {"pilot", "model", "airfield", "battery"}, requiredMode = Schema.RequiredMode.REQUIRED))
            @RequestParam String kind,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return flightReferenceService.list(kind, page, size);
    }
}
