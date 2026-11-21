package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiErrorResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/flight-transfers")
@Tag(name = "Flight transfers")
@ProtectedApi
public class FlightImportController {
    private static final String SCHEMA_DESCRIPTION = "The Flights sheet or CSV must use the exact ordered "
            + "export headers. Stable key and reference fields are nonblank, at most 80 characters; batteryKeys is a "
            + "unique JSON string array. takeoffAt must be explicit ISO-8601 instant text with a UTC offset, not a "
            + "date serial. durationSeconds and takeoffLandingCount are integers from 1 to 2147483647; empty or "
            + "legacy 14-column rows default takeoffLandingCount to 1. event is at most 2000 characters, "
            + "and eventIsNull distinguishes null from empty. File size is at most 64 MiB inclusive. "
            + "Preview writes nothing. Merge preserves IDs and history. Replace requires explicit pilot keys, optional "
            + "inclusive UTC dates, and separate confirmation; it removes only scoped flights absent from the file "
            + "and retains typed comment/audit targets. Both modes reject half-open interval overlaps for the same "
            + "aircraft model across all pilots and airfields, and recheck every affected actual pilot's authority.";
    private final FlightImportService service;
    private final FlightImportFileReader fileReader;

    public FlightImportController(FlightImportService service, FlightImportFileReader fileReader) {
        this.service = service;
        this.fileReader = fileReader;
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "previewFlightImport", summary = "Preview a CSV or XLSX flight import",
            description = SCHEMA_DESCRIPTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Read-only preview",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = FlightImportPreviewResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid file, format, mode, schema, value, or limit",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Insufficient role or pilot authority",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Overlapping same-model flights or stale import state",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public FlightImportPreviewResponse preview(@RequestPart("file") org.springframework.web.multipart.MultipartFile file,
            @ParameterObject FlightImportPreviewQuery query) {
        return service.preview(fileReader.read(file), query.toRequest());
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Atomically apply a previously previewed flight file", description = SCHEMA_DESCRIPTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Flights imported according to the selected mode",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = FlightImportResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid file, format, mode, schema, value, or limit",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Insufficient role or pilot authority",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Overlapping same-model flights, stale preview, or identity conflict",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public FlightImportResponse importFlights(
            @RequestPart("file") org.springframework.web.multipart.MultipartFile file,
            @ParameterObject FlightImportCommitQuery query) {
        return service.importFlights(fileReader.read(file), query.toRequest());
    }
}
