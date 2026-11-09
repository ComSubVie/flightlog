package com.flightlog.backend.pilot;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.Pagination;
import com.flightlog.backend.common.web.CreatedResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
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
@RequestMapping(value = "/api/pilots", produces = "application/json")
@Tag(name = "Pilots")
@ProtectedApi
public class PilotController {
    private final PilotService pilotService;

    public PilotController(PilotService pilotService) {
        this.pilotService = pilotService;
    }

    @PostMapping
    @Operation(summary = "Create a pilot profile")
    @CreatedResponse(errors = {403, 409})
    public ResponseEntity<PilotResponse> create(@Valid @RequestBody PilotRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pilotService.create(request));
    }

    @GetMapping
    @Operation(summary = "List pilot profiles")
    @SuccessfulResponse
    @Pagination
    public PageResponse<PilotResponse> list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return pilotService.list(page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a pilot profile")
    @SuccessfulResponse(errors = {404})
    public PilotResponse get(@PathVariable Long id) {
        return pilotService.get(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a pilot profile (assigned manager or administrator)")
    @SuccessfulResponse(errors = {403, 404, 409})
    public PilotResponse update(@PathVariable Long id, @Valid @RequestBody PilotRequest request) {
        return pilotService.update(id, request);
    }

}