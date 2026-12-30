package com.flightlog.backend;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.flightlog.backend.attachment.AttachmentKind;
import com.flightlog.backend.attachment.AttachmentRules;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AttachmentRulesTest {
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
    private static final byte[] MP4 = {0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
    private static final byte[] WEBM = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 0x01, 0x02};
    private static final byte[] TELEMETRY = "2026-01-01T10:00:00Z,altitude=120\n"
            .getBytes(StandardCharsets.UTF_8);

    @Test
    void acceptsExactSizeLimitAndRejectsOneByteOver() {
        byte[] exact = new byte[(int) AttachmentRules.MAX_SIZE_BYTES];
        AttachmentRules.ValidatedAttachment validated = AttachmentRules.validate(AttachmentKind.TELEMETRY,
                "limit.txt", "text/plain", exact);
        assertEquals(AttachmentRules.MAX_SIZE_BYTES, validated.sizeBytes());
        assertEquals(exact.length, validated.sizeBytes());

        byte[] over = new byte[(int) AttachmentRules.MAX_SIZE_BYTES + 1];
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.TELEMETRY, "over.txt", "text/plain", over));
    }

    @Test
    void rejectsEmptyFilesBeforeOtherValidation() {
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.TELEMETRY, "empty.txt", "text/plain",
                new byte[0]));
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.TELEMETRY, "missing.txt", "text/plain",
                null));
    }

    @Test
    void trimsValidFilenamesAndEnforcesLengthAndCharacterRules() {
        AttachmentRules.ValidatedAttachment trimmed = AttachmentRules.validate(AttachmentKind.TELEMETRY,
                "  log file.txt  ", "text/plain", TELEMETRY);
        assertEquals("log file.txt", trimmed.filename());

        String maxLength = "a".repeat(255);
        assertEquals(maxLength, AttachmentRules.validate(AttachmentKind.TELEMETRY, maxLength, "text/plain",
                TELEMETRY).filename());
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.TELEMETRY, "a".repeat(256), "text/plain",
                TELEMETRY));
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.TELEMETRY, "   ", "text/plain", TELEMETRY));
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.TELEMETRY, null, "text/plain", TELEMETRY));
        for (String invalid : List.of("bad/name.txt", "bad\\name.txt", "bad\nname.txt", "bad\u0000name.txt")) {
            assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.TELEMETRY, invalid, "text/plain",
                    TELEMETRY));
        }
    }

    @Test
    void normalizesMediaTypesAndNeverChangesContent() {
        byte[] content = TELEMETRY.clone();
        AttachmentRules.ValidatedAttachment validated = AttachmentRules.validate(AttachmentKind.TELEMETRY,
                "log.txt", "TEXT/PLAIN; charset=UTF-8", content);
        assertEquals("text/plain", validated.contentType());
        assertEquals(content.length, validated.sizeBytes());
        assertArrayEquals(TELEMETRY, content);
        assertEquals("image/jpeg", AttachmentRules.normalizeMediaType(" Image/JPEG; q=1 "));
        assertEquals("application/octet-stream",
                AttachmentRules.validate(AttachmentKind.TELEMETRY, "raw.bin", "application/octet-stream",
                        new byte[]{1, 2, 3}).contentType());
    }

    @Test
    void validatesPhotoMediaTypesAndSignatures() {
        assertEquals("image/jpeg", AttachmentRules.validate(AttachmentKind.PHOTO, "photo.jpg",
                "image/jpeg", JPEG).contentType());
        assertEquals("image/png", AttachmentRules.validate(AttachmentKind.PHOTO, "photo.png",
                "image/png; charset=binary", PNG).contentType());
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.PHOTO, "photo.gif", "image/gif", JPEG));
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.PHOTO, "photo.jpg", "image/jpeg", PNG));
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.PHOTO, "photo.png", "image/png", JPEG));
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.PHOTO, "photo.jpg", "image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8}));
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.PHOTO, "photo.png", "image/png",
                new byte[]{0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08}));
    }

    @Test
    void validatesVideoMediaTypesAndSignatures() {
        assertEquals("video/mp4", AttachmentRules.validate(AttachmentKind.VIDEO, "clip.mp4",
                "video/mp4", MP4).contentType());
        assertEquals("video/webm", AttachmentRules.validate(AttachmentKind.VIDEO, "clip.webm",
                "VIDEO/WEBM; codecs=vp9", WEBM).contentType());
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.VIDEO, "clip.avi", "video/x-msvideo", MP4));
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.VIDEO, "clip.mp4", "video/mp4", WEBM));
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.VIDEO, "clip.webm", "video/webm", MP4));
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.VIDEO, "clip.mp4", "video/mp4",
                new byte[]{0, 0, 0, 8, 'm', 'o', 'o', 'v'}));
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.VIDEO, "clip.webm", "video/webm",
                new byte[]{0x1A, 0x45, (byte) 0xDF, 0x00}));
    }

    @Test
    void acceptsOnlyDocumentedTelemetryMediaTypes() {
        for (String mediaType : List.of("text/plain", "text/csv", "application/json", "application/gpx+xml",
                "application/zip", "application/octet-stream")) {
            assertEquals(mediaType, AttachmentRules.validate(AttachmentKind.TELEMETRY, "telemetry.dat",
                    mediaType, TELEMETRY).contentType());
        }
        assertEquals("text/csv", AttachmentRules.validate(AttachmentKind.TELEMETRY, "telemetry.csv",
                "Text/CSV; charset=utf-8", TELEMETRY).contentType());
        for (String mediaType : List.of("image/png", "image/jpeg", "video/mp4", "text/html", "application/xml")) {
            assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.TELEMETRY, "telemetry.dat",
                    mediaType, TELEMETRY));
        }
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.TELEMETRY, "telemetry.dat", null,
                TELEMETRY));
        assertBadRequest(() -> AttachmentRules.validate(AttachmentKind.TELEMETRY, "telemetry.dat", " ",
                TELEMETRY));
    }

    @Test
    void parsesTargetTypesAndKinds() {
        assertEquals(EntityType.FLIGHT, AttachmentRules.parseTargetType("Flights"));
        assertEquals(EntityType.MAINTENANCE, AttachmentRules.parseTargetType("MAINTENANCE"));
        assertEquals("flights", AttachmentRules.targetPathName(EntityType.FLIGHT));
        assertEquals("maintenance", AttachmentRules.targetPathName(EntityType.MAINTENANCE));
        for (String invalid : List.of("pilots", "models", "batteries", "airfields", "")) {
            assertBadRequest(() -> AttachmentRules.parseTargetType(invalid));
        }
        assertEquals(AttachmentKind.PHOTO, AttachmentRules.parseKind("photo"));
        assertEquals(AttachmentKind.VIDEO, AttachmentRules.parseKind("VIDEO"));
        assertEquals(AttachmentKind.TELEMETRY, AttachmentRules.parseKind("Telemetry"));
        for (String invalid : List.of("DOCUMENT", "", " ")) {
            assertBadRequest(() -> AttachmentRules.parseKind(invalid));
        }
    }

    private void assertBadRequest(org.junit.jupiter.api.function.Executable executable) {
        ApiException exception = assertThrows(ApiException.class, executable);
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
    }
}
