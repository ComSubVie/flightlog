package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiErrorResponse;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/data-transfers", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Data transfers")
@ProtectedApi
public class BackupExportController {
    private static final DateTimeFormatter FILE_TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    private final BackupExportService exportService;
    private final BackupJsonSerializer serializer;

    public BackupExportController(BackupExportService exportService, BackupJsonSerializer serializer) {
        this.exportService = exportService;
        this.serializer = serializer;
    }

    @GetMapping("/backup")
    @Operation(summary = "Download a complete administrator JSON backup",
            description = "Returns a coherent version-1 JSON snapshot. The attachment contains sensitive password "
                    + "hashes and private history. Only ADMIN may export. The request must accept application/json; "
                    + "the export fails rather than returning an incomplete or over-64-MiB snapshot.")
    @ApiResponses({
                    @ApiResponse(responseCode = "200", description = "Complete version-1 JSON backup",
                            headers = {
                                    @Header(name = HttpHeaders.CONTENT_DISPOSITION,
                                            description = "Safe timestamped JSON attachment filename",
                                            schema = @Schema(type = "string")),
                                    @Header(name = HttpHeaders.CACHE_CONTROL,
                                            description = "Always no-store",
                                            schema = @Schema(type = "string"))
                            },
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = BackupDocument.class))),
                    @ApiResponse(responseCode = "406", description = "The Accept header does not allow application/json",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = ApiErrorResponse.class))),
                    @ApiResponse(responseCode = "413", description = "Complete backup exceeds 64 MiB",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = ApiErrorResponse.class))),
                    @ApiResponse(responseCode = "500", description = "The complete snapshot could not be produced",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = ApiErrorResponse.class)))
            })
    @SuccessfulResponse(errors = {403})
    public ResponseEntity<byte[]> download() {
        byte[] body = serializer.serialize(exportService.export());
        String filename = "flightlog-backup-" + FILE_TIMESTAMP.format(Instant.now()) + ".json";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .body(body);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiErrorResponse> incompleteSnapshot() {
        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        return ResponseEntity.status(status).body(new ApiErrorResponse(
                Instant.now(), status.value(), status.getReasonPhrase(),
                "The complete backup snapshot could not be produced.", Map.of()));
    }
}
