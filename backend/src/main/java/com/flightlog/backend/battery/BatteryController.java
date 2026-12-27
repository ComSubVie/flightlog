package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.CreatedResponse;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/batteries", produces = "application/json")
@Tag(name = "Batteries")
@ProtectedApi
public class BatteryController {
    private static final String SORT_DESCRIPTION = "Optional battery sort key. Missing, empty, or whitespace-only "
            + "applies the existing default order; surrounding whitespace is trimmed; the value is case-sensitive "
            + "and must be name, cellCount, capacity, cycles, healthScore, or status, and any other value returns "
            + "400.";
    private static final String ORDER_DESCRIPTION = "Optional sort direction, asc or desc. Missing, empty, or "
            + "whitespace-only defaults to desc when sort is present; surrounding whitespace is trimmed; the value "
            + "is case-sensitive; an order without sort or any other value returns 400.";

    private final BatteryService batteryService;

    public BatteryController(BatteryService batteryService) {
        this.batteryService = batteryService;
    }

    @PostMapping
    @Operation(summary = "Create a battery (assigned manager or administrator)")
    @CreatedResponse(errors = {403, 404})
    public ResponseEntity<BatteryResponse> create(@Valid @RequestBody BatteryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(batteryService.create(request));
    }

    @GetMapping
    @Operation(summary = "List batteries")
    @SuccessfulResponse
    public PageResponse<BatteryResponse> list(
            @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0"))
            @RequestParam(defaultValue = "0") int page,
            @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100",
                    defaultValue = "20"))
            @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "Optional battery name substring; surrounding whitespace is trimmed and a blank value applies no filter.")
            @RequestParam(required = false) String name,
            @Parameter(description = SORT_DESCRIPTION,
                    schema = @Schema(type = "string", description = SORT_DESCRIPTION,
                            allowableValues = {"name", "cellCount", "capacity", "cycles", "healthScore", "status"}))
            @RequestParam(required = false) String sort,
            @Parameter(description = ORDER_DESCRIPTION,
                    schema = @Schema(type = "string", description = ORDER_DESCRIPTION,
                            allowableValues = {"asc", "desc"}))
            @RequestParam(required = false) String order) {
        return batteryService.list(page, size, name, sort, order);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a battery")
    @SuccessfulResponse(errors = {404})
    public BatteryResponse get(@PathVariable Long id) {
        return batteryService.get(id);
    }

}
