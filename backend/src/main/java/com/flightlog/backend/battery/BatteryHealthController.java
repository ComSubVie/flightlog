package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/battery-health", produces = "application/json")
@Tag(name = "Battery health")
@ProtectedApi
public class BatteryHealthController {
    private final BatteryHealthService batteryHealthService;

    public BatteryHealthController(BatteryHealthService batteryHealthService) {
        this.batteryHealthService = batteryHealthService;
    }

    @GetMapping
    @Operation(summary = "Get battery health data for every battery and charge")
    @SuccessfulResponse
    public BatteryHealthResponse health() {
        return batteryHealthService.health();
    }
}
