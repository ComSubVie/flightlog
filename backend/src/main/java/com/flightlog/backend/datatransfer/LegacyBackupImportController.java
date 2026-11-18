package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiErrorResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/data-transfers/backup")
@Tag(name = "Data transfers")
@ProtectedApi
@PreAuthorize("hasRole('ADMIN')")
public class LegacyBackupImportController {
    private final LegacyBackupImportService importService;

    public LegacyBackupImportController(LegacyBackupImportService importService) {
        this.importService = importService;
    }

    @PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Preview an unversioned legacy seed merge",
            description = "Accepts a legacy file containing exactly the users, pilots, models, batteries, airfields, "
                    + "and flights arrays. Only merge is supported; complete versioned backups are not importable.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Read-only exact merge counts and preview token",
                    content = @Content(schema = @Schema(implementation = LegacyMergePreviewResponse.class))),
            @ApiResponse(responseCode = "400", description = "Malformed, unsupported, or oversized input",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid authentication",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Administrator role required",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "A stable identity conflicts with existing data",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public LegacyMergePreviewResponse preview(@RequestPart("file") MultipartFile file,
            @RequestParam(defaultValue = "merge") String mode) {
        return importService.preview(file, mode);
    }

    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Import an unversioned legacy seed merge",
            description = "Revalidates the file and preview state before atomically upserting only the six legacy "
                    + "collections. Replace and versioned backup imports are not supported.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Merge counts and current-session reauthentication state",
                    content = @Content(schema = @Schema(implementation = LegacyMergeImportResponse.class))),
            @ApiResponse(responseCode = "400", description = "Malformed, unsupported, or oversized input",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid authentication",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Administrator role required",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Preview is stale or identity conflicts with existing data",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public LegacyMergeImportResponse importLegacy(@RequestPart("file") MultipartFile file,
            @RequestParam(defaultValue = "merge") String mode,
            @RequestParam("previewToken") String previewToken) {
        return importService.importLegacy(file, mode, previewToken);
    }
}
