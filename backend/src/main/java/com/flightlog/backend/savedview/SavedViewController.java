package com.flightlog.backend.savedview;

import com.flightlog.backend.common.web.ApiErrorResponse;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/saved-views", produces = "application/json")
@ProtectedApi
public class SavedViewController {
    private static final int CREATED_STATUS = 201;
    private static final String TAG = "Saved views";
    private static final String JSON = "application/json";
    private static final String INVALID_INPUT = "Invalid input";
    private static final String INVALID_CREDENTIALS = "Missing or invalid credentials";
    private static final String NOT_FOUND = "Saved view not found";
    private static final String KIND_VALUES = "PILOTS, MODELS, AIRFIELDS, FLIGHTS, BATTERIES, or STATISTICS";
    private static final String KIND_DESCRIPTION = "Optional saved-view kind filter. Missing, empty, or "
            + "whitespace-only applies no filter; otherwise the value must be " + KIND_VALUES
            + " and any other nonblank value returns 400.";
    private static final String LIST_DESCRIPTION = "Lists only the authenticated caller's private saved views and "
            + "is read-only. The optional kind filter selects one view type; missing, empty, or whitespace-only "
            + "kind applies no filter. Results are ordered by kind in enum declaration order, then name "
            + "case-insensitive ascending, then ID ascending, and pagination metadata describes the matching "
            + "saved views.";
    private static final String CREATE_DESCRIPTION = "Creates one private saved view for the authenticated caller. "
            + "The name is trimmed before validation and storage; it must be nonblank and at most 80 characters, "
            + "duplicate names for the same user and kind are rejected case-insensitively, and filter keys must "
            + "be allowed for the kind with string values trimmed and blank values omitted. The create writes no "
            + "audit entry and changes no other rows.";
    private static final String DELETE_DESCRIPTION = "Deletes one saved view owned by the authenticated caller "
            + "and returns bodyless 204. A missing view and a view owned by another user both return 404 without "
            + "disclosing the owner. The delete writes no audit entry and changes no other rows.";

    private final SavedViewService savedViewService;

    public SavedViewController(SavedViewService savedViewService) {
        this.savedViewService = savedViewService;
    }

    @RequestMapping(method = RequestMethod.GET)
    @Operation(tags = {TAG}, operationId = "listSavedViews", summary = "List my saved views",
            description = LIST_DESCRIPTION)
    @ApiResponse(responseCode = "200", description = "Successful response", useReturnTypeSchema = true)
    public PageResponse<SavedViewResponse> list(
            @Parameter(description = KIND_DESCRIPTION,
                    schema = @Schema(type = "string", allowableValues = {"PILOTS", "MODELS", "AIRFIELDS",
                            "FLIGHTS", "BATTERIES", "STATISTICS"}))
            @RequestParam(required = false) String kind,
            @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0"))
            @RequestParam(defaultValue = "0") int page,
            @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100",
                    defaultValue = "20"))
            @RequestParam(defaultValue = "20") int size) {
        return savedViewService.list(kind, page, size);
    }

    @RequestMapping(method = RequestMethod.POST)
    @Operation(tags = {TAG}, operationId = "createSavedView", summary = "Create a saved view",
            description = CREATE_DESCRIPTION)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "409", description = "Conflict",
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<SavedViewResponse> create(@Valid @RequestBody SavedViewRequest request) {
        return ResponseEntity.status(CREATED_STATUS).body(savedViewService.create(request));
    }

    @RequestMapping(value = "/{id}", method = RequestMethod.DELETE)
    @Operation(tags = {TAG}, operationId = "deleteSavedView", summary = "Delete a saved view",
            description = DELETE_DESCRIPTION)
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "No content"),
            @ApiResponse(responseCode = "400", description = INVALID_INPUT,
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = INVALID_CREDENTIALS,
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = NOT_FOUND,
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        savedViewService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
