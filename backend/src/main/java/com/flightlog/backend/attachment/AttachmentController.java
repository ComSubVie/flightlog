package com.flightlog.backend.attachment;

import com.flightlog.backend.common.web.ApiErrorResponse;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.Pagination;
import com.flightlog.backend.common.web.ProtectedApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/{entityType}/{entityId}/attachments")
@ProtectedApi
public class AttachmentController {
    private static final int CREATED_STATUS = 201;
    private static final String APPLICABLE_ENTITY_TYPES = "Attachment target type (case-insensitive).";
    private static final String KIND_PARAMETER = "Attachment kind.";
    private static final String NOT_FOUND = "Resource not found";
    private static final String INSUFFICIENT_AUTHORIZATION = "Insufficient authorization";

    private final AttachmentService attachmentService;

    public AttachmentController(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    @RequestMapping(method = RequestMethod.GET, produces = "application/json")
    @Operation(tags = {"Attachments"}, operationId = "listAttachments",
            summary = "List attachments for a flight or maintenance entry",
            description = "Returns attachment metadata ordered by ID ascending for a readable flight or maintenance "
                    + "target. Any authenticated role may list attachments.")
    @Pagination
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Successful response", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "404", description = NOT_FOUND,
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public PageResponse<AttachmentResponse> list(
            @Parameter(description = APPLICABLE_ENTITY_TYPES,
                    schema = @Schema(allowableValues = {"flights", "maintenance"}))
            @PathVariable String entityType,
            @PathVariable Long entityId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return attachmentService.list(entityType, entityId, page, size);
    }

    @RequestMapping(method = RequestMethod.POST, consumes = "multipart/form-data", produces = "application/json")
    @Operation(tags = {"Attachments"}, operationId = "uploadAttachment",
            summary = "Upload an attachment for a flight or maintenance entry",
            description = "Accepts one multipart file part and a required kind query parameter. PHOTO accepts JPEG "
                    + "or PNG with a matching signature, VIDEO accepts MP4 or WebM with a matching signature, and "
                    + "TELEMETRY accepts text, CSV, JSON, GPX XML, ZIP, or octet-stream media types. Files must be "
                    + "nonempty and no larger than 64 MiB. ADMIN may upload; a PILOT must currently manage the "
                    + "flight pilot or a pilot associated with the maintenance entry's model.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AttachmentResponse.class))),
            @ApiResponse(responseCode = "403", description = INSUFFICIENT_AUTHORIZATION,
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = NOT_FOUND,
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<AttachmentResponse> upload(
            @Parameter(description = APPLICABLE_ENTITY_TYPES,
                    schema = @Schema(allowableValues = {"flights", "maintenance"}))
            @PathVariable String entityType,
            @PathVariable Long entityId,
            @Parameter(description = KIND_PARAMETER,
                    schema = @Schema(allowableValues = {"PHOTO", "VIDEO", "TELEMETRY"}))
            @RequestParam("kind") String kind,
            @RequestPart("file") MultipartFile file) {
        AttachmentResponse saved = attachmentService.upload(entityType, entityId, kind, file);
        return ResponseEntity.status(CREATED_STATUS).body(saved);
    }

    @RequestMapping(value = "/{attachmentId}", method = RequestMethod.GET)
    @Operation(tags = {"Attachments"}, operationId = "downloadAttachment",
            summary = "Download an attachment for a flight or maintenance entry",
            description = "Returns the exact stored bytes with the stored media type, exact Content-Length, "
                    + "Cache-Control: no-store, X-Content-Type-Options: nosniff, and an inline or attachment "
                    + "Content-Disposition. Any authenticated role may download attachments for a readable target.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Stored attachment bytes",
                    content = {
                            @Content(mediaType = "image/jpeg", schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "image/png", schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "video/mp4", schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "video/webm", schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "text/plain", schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "application/json",
                                    schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "application/gpx+xml",
                                    schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "application/zip",
                                    schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "application/octet-stream",
                                    schema = @Schema(type = "string", format = "binary"))
                    }),
            @ApiResponse(responseCode = "404", description = NOT_FOUND,
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<byte[]> download(
            @Parameter(description = APPLICABLE_ENTITY_TYPES,
                    schema = @Schema(allowableValues = {"flights", "maintenance"}))
            @PathVariable String entityType,
            @PathVariable Long entityId,
            @PathVariable Long attachmentId) {
        var download = attachmentService.download(entityType, entityId, attachmentId);
        return ResponseEntity.ok()
                .header("Content-Type", download.contentType())
                .contentLength(download.content().length)
                .header("Cache-Control", "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Disposition",
                        AttachmentRules.contentDisposition(download.kind(), download.filename()))
                .body(download.content());
    }

    @RequestMapping(value = "/{attachmentId}", method = RequestMethod.DELETE, produces = "application/json")
    @Operation(tags = {"Attachments"}, operationId = "deleteAttachment",
            summary = "Delete an attachment for a flight or maintenance entry",
            description = "Deletes one attachment and returns bodyless 204. ADMIN may delete; a PILOT must "
                    + "currently manage the flight pilot or a pilot associated with the maintenance entry's model.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "No content"),
            @ApiResponse(responseCode = "403", description = INSUFFICIENT_AUTHORIZATION,
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = NOT_FOUND,
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<Void> delete(
            @Parameter(description = APPLICABLE_ENTITY_TYPES,
                    schema = @Schema(allowableValues = {"flights", "maintenance"}))
            @PathVariable String entityType,
            @PathVariable Long entityId,
            @PathVariable Long attachmentId) {
        attachmentService.delete(entityType, entityId, attachmentId);
        return ResponseEntity.noContent().build();
    }
}
