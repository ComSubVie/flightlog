package com.flightlog.backend.model;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.CreatedResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/models", produces = "application/json")
@Tag(name = "Models")
@ProtectedApi
public class ModelController {
    private final ModelService modelService;

    public ModelController(ModelService modelService) {
        this.modelService = modelService;
    }

    @PostMapping
    @Operation(summary = "Create a model (assigned manager or administrator)")
    @CreatedResponse
    public ResponseEntity<ModelResponse> create(@Valid @RequestBody ModelRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(modelService.create(request));
    }

    @GetMapping
    @Operation(summary = "List models")
    public PageResponse<ModelResponse> list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return modelService.list(page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a model")
    public ModelResponse get(@PathVariable Long id) {
        return modelService.get(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a model (assigned manager or administrator)")
    public ModelResponse update(@PathVariable Long id, @Valid @RequestBody ModelRequest request) {
        return modelService.update(id, request);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Change model status (assigned manager or administrator)")
    public ModelResponse changeStatus(@PathVariable Long id, @Valid @RequestBody ModelStatusRequest request) {
        return modelService.changeStatus(id, request);
    }
}