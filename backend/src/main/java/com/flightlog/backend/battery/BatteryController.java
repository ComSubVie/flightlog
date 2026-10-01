package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.CreatedResponse;
import com.flightlog.backend.common.web.NoContentResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/batteries", produces = "application/json")
@Tag(name = "Batteries")
@ProtectedApi
public class BatteryController {
    private final BatteryService batteryService;

    public BatteryController(BatteryService batteryService) {
        this.batteryService = batteryService;
    }

    @PostMapping
    @Operation(summary = "Create a battery (assigned manager or administrator)")
    @CreatedResponse
    public ResponseEntity<BatteryResponse> create(@Valid @RequestBody BatteryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(batteryService.create(request));
    }

    @GetMapping
    @Operation(summary = "List batteries")
    public PageResponse<BatteryResponse> list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return batteryService.list(page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a battery")
    public BatteryResponse get(@PathVariable Long id) {
        return batteryService.get(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a battery (assigned manager or administrator)")
    public BatteryResponse update(@PathVariable Long id, @Valid @RequestBody BatteryRequest request) {
        return batteryService.update(id, request);
    }

    @PostMapping("/{id}/charges")
    @Operation(summary = "Record a charge and increment the cycle count")
    @CreatedResponse
    public ResponseEntity<ChargeResponse> charge(@PathVariable Long id, @Valid @RequestBody ChargeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(batteryService.charge(id, request));
    }

    @GetMapping("/{id}/charges")
    @Operation(summary = "List charges for a battery")
    public PageResponse<ChargeResponse> charges(@PathVariable Long id,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return batteryService.charges(id, page, size);
    }

    @PostMapping("/{id}/retire")
    @Operation(summary = "Retire a battery (assigned manager or administrator)")
    @NoContentResponse
    public ResponseEntity<Void> retire(@PathVariable Long id) {
        batteryService.retire(id);
        return ResponseEntity.noContent().build();
    }
}