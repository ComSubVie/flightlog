package com.flightlog.backend.airfield;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.Pagination;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import com.flightlog.backend.common.web.NoContentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/airfields/{id}/shares", produces = "application/json")
@Tag(name = "Airfield shares")
@ProtectedApi
public class AirfieldShareController {
    private final AirfieldShareService service;

    public AirfieldShareController(AirfieldShareService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List pilots sharing an airfield")
    @SuccessfulResponse(errors = {403, 404})
    @Pagination
    public PageResponse<AirfieldShareResponse> list(@PathVariable Long id,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(id, page, size);
    }

    @PostMapping
    @Operation(summary = "Share an airfield with a pilot profile")
    @SuccessfulResponse(errors = {403, 404})
    public AirfieldShareResponse add(@PathVariable Long id, @Valid @RequestBody AirfieldShareRequest request) {
        return service.add(id, request);
    }

    @DeleteMapping("/{pilotId}")
    @Operation(summary = "Revoke an airfield share")
    @NoContentResponse(errors = {403, 404})
    public ResponseEntity<Void> remove(@PathVariable Long id, @PathVariable Long pilotId) {
        service.remove(id, pilotId);
        return ResponseEntity.noContent().build();
    }
}
