package com.flightlog.backend.pilot;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.CreatedResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/pilots", produces = "application/json")
@ProtectedApi
public class PilotController {
    private static final String TAG = "Pilots";
    private static final String SORT_DESCRIPTION = "Optional pilot sort key. Missing, empty, or whitespace-only "
            + "applies the default order; surrounding whitespace is trimmed; the value must be flightCount, "
            + "totalDurationSeconds, averageDurationSeconds, or lastFlightDate and any other value returns 400.";
    private static final String ORDER_DESCRIPTION = "Optional sort direction, asc or desc. Missing, empty, or "
            + "whitespace-only defaults to desc when sort is present; surrounding whitespace is trimmed; an order "
            + "without sort or any other value returns 400.";
    private static final String SEARCH_DESCRIPTION = "Optional pilot search text. Missing, empty, or whitespace-only "
            + "values apply no filter; otherwise surrounding whitespace is trimmed and a case-insensitive substring "
            + "match is applied to the non-null name, description, and registration fields.";

    private final PilotService pilotService;

    public PilotController(PilotService pilotService) {
        this.pilotService = pilotService;
    }

    @PostMapping
    @Operation(summary = "Create a pilot profile", tags = {TAG})
    @CreatedResponse(errors = {403, 409})
    public ResponseEntity<PilotResponse> create(@Valid @RequestBody PilotRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pilotService.create(request));
    }

    @GetMapping
    @Operation(summary = "List pilot profiles", tags = {TAG})
    @SuccessfulResponse
    public PageResponse<PilotResponse> list(
            @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0"))
            @RequestParam(defaultValue = "0") int page,
            @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100",
                    defaultValue = "20"))
            @RequestParam(defaultValue = "20") int size,
            @Parameter(description = SEARCH_DESCRIPTION,
                    schema = @Schema(type = "string", description = SEARCH_DESCRIPTION))
            @RequestParam(required = false) String search,
            @Parameter(description = SORT_DESCRIPTION,
                    schema = @Schema(type = "string", description = SORT_DESCRIPTION,
                            allowableValues = {"flightCount", "totalDurationSeconds",
                                    "averageDurationSeconds", "lastFlightDate"}))
            @RequestParam(required = false) String sort,
            @Parameter(description = ORDER_DESCRIPTION,
                    schema = @Schema(type = "string", description = ORDER_DESCRIPTION,
                            allowableValues = {"asc", "desc"}))
            @RequestParam(required = false) String order) {
        return pilotService.list(page, size, search, sort, order);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a pilot profile", tags = {TAG})
    @SuccessfulResponse(errors = {404})
    public PilotResponse get(@PathVariable Long id) {
        return pilotService.get(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a pilot profile (assigned manager or administrator)", tags = {TAG})
    @SuccessfulResponse(errors = {403, 404, 409})
    public PilotResponse update(@PathVariable Long id, @Valid @RequestBody PilotRequest request) {
        return pilotService.update(id, request);
    }

}