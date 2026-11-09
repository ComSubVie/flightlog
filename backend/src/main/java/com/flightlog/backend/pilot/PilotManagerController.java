package com.flightlog.backend.pilot;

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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/pilots", produces = "application/json")
@Tag(name = "Pilots")
@ProtectedApi
public class PilotManagerController {
    private final PilotService pilotService;

    public PilotManagerController(PilotService pilotService) {
        this.pilotService = pilotService;
    }

    @PostMapping("/{id}/managers")
    @Operation(summary = "Assign a pilot manager (administrator only)")
    @SuccessfulResponse(errors = {403, 404, 409})
    public PilotResponse addManager(@PathVariable Long id, @Valid @RequestBody ManagerAssignmentRequest request) {
        return pilotService.addManager(id, request.userId());
    }

    @DeleteMapping("/{id}/managers/{userId}")
    @Operation(summary = "Remove a pilot manager (administrator only)")
    @NoContentResponse(errors = {403, 404})
    public ResponseEntity<Void> removeManager(@PathVariable Long id, @PathVariable Long userId) {
        pilotService.removeManager(id, userId);
        return ResponseEntity.noContent().build();
    }
}