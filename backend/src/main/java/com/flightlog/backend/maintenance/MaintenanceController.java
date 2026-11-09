package com.flightlog.backend.maintenance;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.flightlog.backend.common.web.CreatedResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import jakarta.validation.Valid;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.Pagination;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api", produces = "application/json")
@Tag(name = "Maintenance")
@ProtectedApi
public class MaintenanceController {
    private final MaintenanceService maintenanceService;

    public MaintenanceController(MaintenanceService maintenanceService) {
        this.maintenanceService = maintenanceService;
    }

    @PostMapping("/models/{modelId}/maintenance")
    @Operation(summary = "Record model maintenance (assigned manager or administrator)")
    @CreatedResponse(errors = {403, 404})
    public ResponseEntity<MaintenanceResponse> create(@PathVariable Long modelId,
            @Valid @RequestBody MaintenanceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(maintenanceService.create(modelId, request));
    }

    @GetMapping("/models/{modelId}/maintenance")
    @Operation(summary = "List maintenance entries for a model")
    @SuccessfulResponse(errors = {404})
    @Pagination
    public PageResponse<MaintenanceResponse> list(@PathVariable Long modelId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return maintenanceService.list(modelId, page, size);
    }

    @PutMapping("/maintenance/{id}")
    @Operation(summary = "Correct a maintenance entry (administrator only)")
    @SuccessfulResponse(errors = {403, 404})
    public MaintenanceResponse correct(@PathVariable Long id, @Valid @RequestBody MaintenanceRequest request) {
        return maintenanceService.correct(id, request);
    }
}