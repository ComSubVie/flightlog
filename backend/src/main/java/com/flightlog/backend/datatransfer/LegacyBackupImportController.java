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
    private final BackupImportDispatcher importService;

    public LegacyBackupImportController(BackupImportDispatcher importService) {
        this.importService = importService;
    }

    @PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Preview a legacy seed or complete backup import",
            description = "Accepts an unversioned legacy seed or complete version-1 backup snapshot. Merge is the "
                    + "default; ADMIN may explicitly select replace for a complete destructive restore.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Read-only preview token and mode-specific counts: "
                    + "Merge returns create/update/no-op collections; Replace returns existing/incoming replacement "
                    + "counts with an empty collections map",
                    content = @Content(schema = @Schema(implementation = LegacyMergePreviewResponse.class))),
            @ApiResponse(responseCode = "400", description = "Malformed, unsupported, or oversized input",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid authentication",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Administrator role required",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Overlapping same-model flights or a stable identity conflict",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public LegacyMergePreviewResponse preview(@RequestPart("file") MultipartFile file,
            @Schema(defaultValue = "merge", allowableValues = {"merge", "replace"})
            @RequestParam(defaultValue = "merge") String mode) {
        return importService.preview(file, mode);
    }

    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Apply a previewed legacy seed or complete version-1 backup",
            description = "Revalidates the file and preview state before atomically merging or replacing supported "
                    + "collections. Replace requires confirmReplace=true.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Mode-specific counts and current-session "
                    + "reauthentication state: Merge returns create/update/no-op collections and requires "
                    + "reauthentication if the current account changed; Replace returns existing/incoming "
                    + "replacement counts with an empty collections map and always requires reauthentication",
                    content = @Content(schema = @Schema(implementation = LegacyMergeImportResponse.class))),
            @ApiResponse(responseCode = "400", description = "Malformed input, oversized file, or missing replace confirmation",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid authentication",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Administrator role required",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Overlapping same-model flights, stale preview, or identity conflict",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public LegacyMergeImportResponse importLegacy(@RequestPart("file") MultipartFile file,
            @Schema(defaultValue = "merge", allowableValues = {"merge", "replace"})
            @RequestParam(defaultValue = "merge") String mode,
            @RequestParam("previewToken") String previewToken,
            @RequestParam(required = false) Boolean confirmReplace) {
        return importService.importFile(file, mode, previewToken, confirmReplace);
    }
}
