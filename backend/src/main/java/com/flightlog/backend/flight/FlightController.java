package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.ConflictResponse;
import com.flightlog.backend.common.web.CreatedResponse;
import com.flightlog.backend.common.web.NoContentResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ProtectedApi
public class FlightController {
    private static final int CREATED_STATUS = 201;

    private final FlightService flightService;

    public FlightController(FlightService flightService) {
        this.flightService = flightService;
    }

    @RequestMapping(value = "/api/flights", method = RequestMethod.POST, produces = "application/json")
    @Operation(tags = {"Flights"}, summary = "Record a flight (assigned manager or administrator)",
            description = "The same aircraft model cannot be recorded in overlapping flight intervals.")
    @ConflictResponse
    @CreatedResponse(errors = {403, 404})
    public ResponseEntity<FlightResponse> create(@Valid @RequestBody FlightRequest request) {
        return ResponseEntity.status(CREATED_STATUS).body(flightService.create(request));
    }

    @RequestMapping(value = "/api/flights", method = RequestMethod.GET, produces = "application/json")
    @Operation(tags = {"Flights"}, summary = "List flights with optional resource and date filters")
    @SuccessfulResponse
    public PageResponse<FlightResponse> list(@ParameterObject FlightListParameters filters) {
        return flightService.list(filters);
    }

    @RequestMapping(value = "/api/flights/{id}", method = RequestMethod.GET, produces = "application/json")
    @Operation(tags = {"Flights"}, summary = "Get a flight")
    @SuccessfulResponse(errors = {404})
    public FlightResponse get(@PathVariable Long id) {
        return flightService.get(id);
    }

    @RequestMapping(value = "/api/flights/{id}", method = RequestMethod.PUT, produces = "application/json")
    @Operation(tags = {"Flights"}, summary = "Correct a flight",
            description = "ADMIN may correct any flight. A PILOT must currently manage both the existing flight's "
                    + "actual pilot and the requested destination pilot. The correction returns 409 if the same "
                    + "aircraft model is already flying during the requested interval.")
    @ConflictResponse
    @SuccessfulResponse(errors = {403, 404})
    public FlightResponse correct(@PathVariable Long id, @Valid @RequestBody FlightRequest request) {
        return flightService.correct(id, request);
    }

    @RequestMapping(value = "/api/flights/{id}", method = RequestMethod.DELETE, produces = "application/json")
    @Operation(tags = {"Flights"}, summary = "Delete a single flight",
            description = "Deletes one flight and its battery links for ADMIN or a PILOT who currently manages the "
                    + "flight's actual pilot. The flight's comments and audits are retained with its stable "
                    + "historical target, and a FLIGHT_DELETED audit entry records the actor and summary "
                    + "'Flight deleted'.")
    @NoContentResponse(errors = {403, 404})
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        flightService.delete(id);
        return ResponseEntity.noContent().build();
    }
}