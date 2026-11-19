package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiErrorResponse;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.ProtectedApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/flight-transfers")
@Tag(name = "Flight transfers")
@ProtectedApi
public class FlightImportController {
    private static final int BUFFER_SIZE = 8192;
    private static final String SCHEMA_DESCRIPTION = "Merge only. The Flights sheet or CSV must use the exact ordered "
            + "export headers. Stable key and reference fields are nonblank, at most 80 characters; batteryKeys is a "
            + "unique JSON string array. takeoffAt must be explicit ISO-8601 instant text with a UTC offset, not a "
            + "date serial. durationSeconds is an integer from 1 to 2147483647; event is at most 2000 characters, "
            + "and eventIsNull distinguishes null from empty. File size is at most 64 MiB inclusive. "
            + "Preview writes nothing; import preserves IDs and history and rechecks every actual pilot's authority.";
    private final FlightImportService service;

    public FlightImportController(FlightImportService service) {
        this.service = service;
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "previewFlightImport", summary = "Preview a merge-only CSV or XLSX flight import",
            description = SCHEMA_DESCRIPTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Read-only preview",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = FlightImportPreviewResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid file, format, mode, schema, value, or limit",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Insufficient role or pilot authority",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Conflicting or stale import state",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public FlightImportPreviewResponse preview(@RequestPart("file") MultipartFile file,
            @Schema(description = "Input representation", allowableValues = {"csv", "xlsx"})
            @RequestParam String format,
            @Schema(description = "Merge-only mode", defaultValue = "merge", allowableValues = {"merge"})
            @RequestParam(defaultValue = "merge") String mode) {
        return service.preview(readFile(file), format, mode);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Atomically merge a previously previewed flight file", description = SCHEMA_DESCRIPTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Flights merged",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = FlightImportResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid file, format, mode, schema, value, or limit",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Insufficient role or pilot authority",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Stale preview or identity conflict",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public FlightImportResponse importFlights(@RequestPart("file") MultipartFile file,
            @Schema(description = "Input representation", allowableValues = {"csv", "xlsx"})
            @RequestParam String format,
            @Schema(description = "Merge-only mode", defaultValue = "merge", allowableValues = {"merge"})
            @RequestParam(defaultValue = "merge") String mode,
            @RequestParam String previewToken) {
        return service.importFlights(readFile(file), format, mode, previewToken);
    }

    private byte[] readFile(MultipartFile file) {
        try (InputStream input = file.getInputStream(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[BUFFER_SIZE];
            long total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > FlightImportParser.FILE_LIMIT) {
                    throw ApiException.badRequest("Flight import exceeds the 64 MiB file limit");
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        } catch (IOException exception) {
            throw ApiException.badRequest("Uploaded flight file could not be read");
        }
    }
}
