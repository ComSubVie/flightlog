package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.ConflictResponse;
import com.flightlog.backend.common.web.CreatedResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/flights", produces = "application/json")
@ProtectedApi
public class FlightController {
    private final FlightService flightService;

    public FlightController(FlightService flightService) {
        this.flightService = flightService;
    }

    @PostMapping
    @Operation(tags = {"Flights"}, summary = "Record a flight (assigned manager or administrator)",
            description = "The same aircraft model cannot be recorded in overlapping flight intervals.")
    @ConflictResponse
    @CreatedResponse(errors = {403, 404})
    public ResponseEntity<FlightResponse> create(@Valid @RequestBody FlightRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(flightService.create(request));
    }

    @GetMapping
    @Operation(tags = {"Flights"}, summary = "List flights with optional resource and date filters")
    @SuccessfulResponse
    public PageResponse<FlightResponse> list(@ParameterObject FlightListParameters filters) {
        return flightService.list(filters);
    }

    @GetMapping("/{id}")
    @Operation(tags = {"Flights"}, summary = "Get a flight")
    @SuccessfulResponse(errors = {404})
    public FlightResponse get(@PathVariable Long id) {
        return flightService.get(id);
    }

    @PutMapping("/{id}")
    @Operation(tags = {"Flights"}, summary = "Correct a flight",
            description = "ADMIN may correct any flight. A PILOT must currently manage both the existing flight's "
                    + "actual pilot and the requested destination pilot. The correction returns 409 if the same "
                    + "aircraft model is already flying during the requested interval.")
    @ConflictResponse
    @SuccessfulResponse(errors = {403, 404})
    public FlightResponse correct(@PathVariable Long id, @Valid @RequestBody FlightRequest request) {
        return flightService.correct(id, request);
    }
}