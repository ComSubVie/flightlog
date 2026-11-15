package com.flightlog.backend.model;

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
@RequestMapping(value = "/api/models", produces = "application/json")
@Tag(name = "Models")
@ProtectedApi
public class ModelAssociationController {
    private final ModelService modelService;

    public ModelAssociationController(ModelService modelService) {
        this.modelService = modelService;
    }

    @PostMapping("/{id}/pilots")
    @Operation(summary = "Associate an existing pilot with a model (administrator only)")
    @SuccessfulResponse(errors = {403, 404, 409})
    public ModelResponse addPilot(@PathVariable Long id, @Valid @RequestBody ModelPilotRequest request) {
        return modelService.addPilot(id, request.pilotId());
    }

    @DeleteMapping("/{id}/pilots/{pilotId}")
    @Operation(summary = "Remove a pilot association from a model (administrator only)")
    @NoContentResponse(errors = {403, 404, 409})
    public ResponseEntity<Void> removePilot(@PathVariable Long id, @PathVariable Long pilotId) {
        modelService.removePilot(id, pilotId);
        return ResponseEntity.noContent().build();
    }
}
