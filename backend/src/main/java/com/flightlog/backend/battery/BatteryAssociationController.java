package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.NoContentResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/batteries", produces = "application/json")
@Tag(name = "Batteries")
@ProtectedApi
public class BatteryAssociationController {
    private final BatteryService batteryService;

    public BatteryAssociationController(BatteryService batteryService) {
        this.batteryService = batteryService;
    }

    @PostMapping("/{id}/pilots")
    @Operation(summary = "Associate an existing pilot with a battery (administrator only)")
    @SuccessfulResponse(errors = {403, 404})
    public BatteryResponse addPilot(@PathVariable Long id, @Valid @RequestBody BatteryPilotRequest request) {
        return batteryService.addPilot(id, request.pilotId());
    }

    @DeleteMapping("/{id}/pilots/{pilotId}")
    @Operation(summary = "Remove a pilot association from a battery (administrator only)")
    @NoContentResponse(errors = {403, 404, 409})
    public ResponseEntity<Void> removePilot(@PathVariable Long id, @PathVariable Long pilotId) {
        batteryService.removePilot(id, pilotId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update battery fields (associated manager or administrator)")
    @SuccessfulResponse(errors = {403, 404})
    public BatteryResponse update(@PathVariable Long id, @Valid @RequestBody BatteryUpdateRequest request) {
        return batteryService.update(id, request);
    }
}
