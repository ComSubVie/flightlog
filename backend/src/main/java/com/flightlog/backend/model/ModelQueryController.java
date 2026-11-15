package com.flightlog.backend.model;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.Pagination;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/models", produces = "application/json")
@Tag(name = "Models")
@ProtectedApi
public class ModelQueryController {
    private final ModelService modelService;

    public ModelQueryController(ModelService modelService) {
        this.modelService = modelService;
    }

    @GetMapping
    @Operation(summary = "List models")
    @SuccessfulResponse
    @Pagination
    public PageResponse<ModelResponse> list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) Long pilotId) {
        return modelService.list(page, size, pilotId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a model")
    @SuccessfulResponse(errors = {404})
    public ModelResponse get(@PathVariable Long id) {
        return modelService.get(id);
    }
}
