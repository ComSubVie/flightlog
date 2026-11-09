package com.flightlog.backend.model;

import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/models", produces = "application/json")
@Tag(name = "Models")
@ProtectedApi
public class ModelStatusController {
    private final ModelService modelService;

    public ModelStatusController(ModelService modelService) {
        this.modelService = modelService;
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Change model status (assigned manager or administrator)")
    @SuccessfulResponse(errors = {403, 404})
    public ModelResponse changeStatus(@PathVariable Long id, @Valid @RequestBody ModelStatusRequest request) {
        return modelService.changeStatus(id, request);
    }
}