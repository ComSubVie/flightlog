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
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/data-transfers")
@Tag(name = "Data transfers")
@ProtectedApi
public class BackupExportController {
    private static final DateTimeFormatter FILE_TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    private final BackupExportService exportService;
    private final BackupJsonSerializer serializer;
    private final BackupAcceptNegotiator acceptNegotiator;

    public BackupExportController(BackupExportService exportService, BackupJsonSerializer serializer,
            BackupAcceptNegotiator acceptNegotiator) {
        this.exportService = exportService;
        this.serializer = serializer;
        this.acceptNegotiator = acceptNegotiator;
    }

    @GetMapping("/backup")
    @Operation(summary = "Download a complete administrator JSON backup",
            description = "Returns a coherent version-1 JSON snapshot. The attachment contains sensitive password "
                    + "hashes and private history. Only ADMIN may export. An otherwise-valid authorized ADMIN request "
                    + "must accept application/json; "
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
                    @ApiResponse(responseCode = "406",
                            description = "An otherwise-valid ADMIN request does not accept application/json",
                            content = @Content),
                    @ApiResponse(responseCode = "413", description = "Complete backup exceeds 64 MiB",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = ApiErrorResponse.class))),
                    @ApiResponse(responseCode = "500", description = "The complete snapshot could not be produced",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = ApiErrorResponse.class)))
            })
    @SuccessfulResponse(errors = {403})
    public ResponseEntity<byte[]> download(
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String acceptHeader) {
        byte[] body = serializer.serialize(exportService.export());
        if (!acceptNegotiator.acceptsJson(acceptHeader)) {
            return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).build();
        }
        String filename = "flightlog-backup-" + FILE_TIMESTAMP.format(Instant.now()) + ".json";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .body(body);
    }
}
