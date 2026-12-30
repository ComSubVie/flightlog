package com.flightlog.backend.attachment;

import com.flightlog.backend.common.web.RequestSchemas;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"id", "kind", "filename", "contentType", "sizeBytes", "contentUrl"})
public record AttachmentResponse(
        @Schema(description = "Stable attachment identifier.") Long id,
        @Schema(description = "Attachment kind: PHOTO, VIDEO, or TELEMETRY.") AttachmentKind kind,
        @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK,
                description = "Stored filename with surrounding whitespace trimmed.")
        String filename,
        @Schema(minLength = 1, pattern = RequestSchemas.NONBLANK,
                description = "Normalized base media type of the stored attachment bytes.")
        String contentType,
        @Schema(format = "int64", minimum = "1", description = "Exact stored attachment byte length, at least 1.")
        Long sizeBytes,
        @Schema(description = "Authenticated download URL at /api/{entityType}/{entityId}/attachments/{id} using flights or maintenance as the entity type.")
        String contentUrl) {
    public static AttachmentResponse from(Attachment attachment, String targetPathName) {
        String contentUrl = "/api/" + targetPathName + "/" + attachment.getTargetId() + "/attachments/"
                + attachment.getId();
        return new AttachmentResponse(attachment.getId(), attachment.getKind(), attachment.getFilename(),
                attachment.getContentType(), attachment.getSizeBytes(), contentUrl);
    }
}
