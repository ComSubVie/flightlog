package com.flightlog.backend.airfield;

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
@RequestMapping(value = "/api/airfields", produces = "application/json")
@ProtectedApi
public class AirfieldController {
    private static final String SORT_DESCRIPTION = "Optional airfield sort key. Missing, empty, or whitespace-only "
            + "applies the existing default order; surrounding whitespace is trimmed; the value is case-sensitive "
            + "and must be name, latitude, longitude, elevationMeters, visibility, or madbId, and any other value "
            + "returns 400.";
    private static final String ORDER_DESCRIPTION = "Optional sort direction, asc or desc. Missing, empty, or "
            + "whitespace-only defaults to desc when sort is present; surrounding whitespace is trimmed; the value "
            + "is case-sensitive; an order without sort or any other value returns 400.";

    private final AirfieldService airfieldService;

    public AirfieldController(AirfieldService airfieldService) {
        this.airfieldService = airfieldService;
    }

    @PostMapping
    @Operation(summary = "Create an airfield for an administrator or a managed pilot profile",
            tags = {"Airfields"})
    @CreatedResponse(errors = {403})
    public ResponseEntity<AirfieldResponse> create(@Valid @RequestBody AirfieldRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(airfieldService.create(request));
    }

    @GetMapping
    @Operation(summary = "List airfields", tags = {"Airfields"})
    @SuccessfulResponse
    public PageResponse<AirfieldResponse> list(
            @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0"))
            @RequestParam(defaultValue = "0") int page,
            @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100",
                    defaultValue = "20"))
            @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "ADMIN receives all airfields and pilotId has no effect; VIEWER receives public "
                    + "airfields and pilotId has no effect. A PILOT receives public airfields plus airfields visible "
                    + "through the selected profile when the PILOT currently manages that profile, including "
                    + "owner-visible and explicitly shared airfields. When pilotId is omitted, unknown, or unmanaged, "
                    + "a PILOT receives public airfields plus airfields visible through all profiles the PILOT "
                    + "currently manages, or public airfields only if no profiles are managed. This parameter does "
                    + "not grant access.")
            @RequestParam(required = false) Long pilotId,
            @Parameter(description = SORT_DESCRIPTION,
                    schema = @Schema(type = "string", description = SORT_DESCRIPTION,
                            allowableValues = {"name", "latitude", "longitude", "elevationMeters", "visibility",
                                    "madbId"}))
            @RequestParam(required = false) String sort,
            @Parameter(description = ORDER_DESCRIPTION,
                    schema = @Schema(type = "string", description = ORDER_DESCRIPTION,
                            allowableValues = {"asc", "desc"}))
            @RequestParam(required = false) String order) {
        return airfieldService.list(page, size, pilotId, sort, order);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an airfield", tags = {"Airfields"})
    @SuccessfulResponse(errors = {404})
    public AirfieldResponse get(@PathVariable Long id) {
        return airfieldService.get(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an airfield as an administrator or owner-profile manager",
            tags = {"Airfields"})
    @SuccessfulResponse(errors = {403, 404})
    public AirfieldResponse update(@PathVariable Long id, @Valid @RequestBody AirfieldRequest request) {
        return airfieldService.update(id, request);
    }

}