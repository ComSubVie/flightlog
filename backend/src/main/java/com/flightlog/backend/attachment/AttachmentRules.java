package com.flightlog.backend.attachment;

import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

public final class AttachmentRules {
    public static final long MAX_SIZE_BYTES = 64L * 1024L * 1024L;
    public static final int MAX_FILENAME_LENGTH = 255;
    public static final int MAX_CONTENT_TYPE_LENGTH = 128;
    private static final int BYTE_MASK = 0xFF;
    private static final int ASCII_LIMIT = 0x80;
    private static final int MP4_SIGNATURE_OFFSET = 4;
    private static final int ASCII_SHIFT = 4;
    private static final int HEX_MASK = 0x0F;
    private static final char SPACE_CHAR = ' ';
    private static final char TILDE_CHAR = '~';
    private static final char[] HEX_DIGITS = "0123456789ABCDEF".toCharArray();
    private static final String RFC5987_ATTR_CHARS =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!#$&+-.^_`|~";
    private static final Set<String> PHOTO_TYPES = Set.of("image/jpeg", "image/png");
    private static final Set<String> VIDEO_TYPES = Set.of("video/mp4", "video/webm");
    private static final Set<String> TELEMETRY_TYPES = Set.of("text/plain", "text/csv", "application/json",
            "application/gpx+xml", "application/zip", "application/octet-stream");
    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] WEBM_SIGNATURE = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3};

    private AttachmentRules() {
    }

    public static EntityType parseTargetType(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "flights" -> EntityType.FLIGHT;
            case "maintenance" -> EntityType.MAINTENANCE;
            default -> throw ApiException.badRequest("Unsupported entity type");
        };
    }

    public static String targetPathName(EntityType targetType) {
        return switch (targetType) {
            case FLIGHT -> "flights";
            case MAINTENANCE -> "maintenance";
            default -> throw ApiException.badRequest("Unsupported entity type");
        };
    }

    public static AttachmentKind parseKind(String value) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("kind is required");
        }
        try {
            return AttachmentKind.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw ApiException.badRequest("kind must be PHOTO, VIDEO, or TELEMETRY");
        }
    }

    public static ValidatedAttachment validate(AttachmentKind kind, String rawFilename, String rawContentType,
            byte[] content) {
        if (content == null || content.length == 0) {
            throw ApiException.badRequest("Attachment file must not be empty");
        }
        if (content.length > MAX_SIZE_BYTES) {
            throw ApiException.badRequest("Attachment must not exceed 64 MiB");
        }
        String filename = validateFilename(rawFilename);
        String contentType = normalizeMediaType(rawContentType);
        validateContent(kind, contentType, content);
        return new ValidatedAttachment(filename, contentType, content.length);
    }

    public static String normalizeMediaType(String rawContentType) {
        if (rawContentType == null) {
            throw ApiException.badRequest("Attachment content type is required");
        }
        int separator = rawContentType.indexOf(';');
        String base = (separator >= 0 ? rawContentType.substring(0, separator) : rawContentType)
                .trim().toLowerCase(Locale.ROOT);
        if (base.isEmpty() || base.length() > MAX_CONTENT_TYPE_LENGTH) {
            throw ApiException.badRequest("Attachment content type is invalid");
        }
        return base;
    }

    private static String validateFilename(String rawFilename) {
        String filename = rawFilename == null ? "" : rawFilename.trim();
        if (filename.isEmpty()) {
            throw ApiException.badRequest("Attachment filename must not be blank");
        }
        if (filename.length() > MAX_FILENAME_LENGTH) {
            throw ApiException.badRequest("Attachment filename must not exceed 255 characters");
        }
        validateFilenameCharacters(filename);
        return filename;
    }

    private static void validateFilenameCharacters(String filename) {
        for (int index = 0; index < filename.length(); index++) {
            char character = filename.charAt(index);
            if (character == '/' || character == '\\' || Character.isISOControl(character)) {
                throw ApiException.badRequest("Attachment filename contains unsupported characters");
            }
        }
    }

    private static void validateContent(AttachmentKind kind, String contentType, byte[] content) {
        switch (kind) {
            case PHOTO -> validatePhoto(contentType, content);
            case VIDEO -> validateVideo(contentType, content);
            case TELEMETRY -> validateTelemetry(contentType);
            default -> throw ApiException.badRequest("kind must be PHOTO, VIDEO, or TELEMETRY");
        }
    }

    private static void validatePhoto(String contentType, byte[] content) {
        if (!PHOTO_TYPES.contains(contentType)) {
            throw ApiException.badRequest("Unsupported media type for photo attachments");
        }
        boolean matches = "image/jpeg".equals(contentType)
                ? hasJpegSignature(content) : hasPngSignature(content);
        if (!matches) {
            throw ApiException.badRequest("Attachment bytes do not match the declared photo media type");
        }
    }

    private static void validateVideo(String contentType, byte[] content) {
        if (!VIDEO_TYPES.contains(contentType)) {
            throw ApiException.badRequest("Unsupported media type for video attachments");
        }
        boolean matches = "video/mp4".equals(contentType)
                ? hasMp4Signature(content) : hasWebmSignature(content);
        if (!matches) {
            throw ApiException.badRequest("Attachment bytes do not match the declared video media type");
        }
    }

    private static void validateTelemetry(String contentType) {
        if (!TELEMETRY_TYPES.contains(contentType)) {
            throw ApiException.badRequest("Unsupported media type for telemetry attachments");
        }
    }

    private static boolean hasJpegSignature(byte[] content) {
        return matchesBytes(content, 0, JPEG_SIGNATURE);
    }

    private static boolean hasPngSignature(byte[] content) {
        return matchesBytes(content, 0, PNG_SIGNATURE);
    }

    private static boolean hasMp4Signature(byte[] content) {
        return matchesAscii(content, MP4_SIGNATURE_OFFSET, "ftyp");
    }

    private static boolean hasWebmSignature(byte[] content) {
        return matchesBytes(content, 0, WEBM_SIGNATURE);
    }

    private static boolean matchesBytes(byte[] content, int offset, byte[] expected) {
        if (content.length < offset + expected.length) {
            return false;
        }
        for (int index = 0; index < expected.length; index++) {
            if (content[offset + index] != expected[index]) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesAscii(byte[] content, int offset, String expected) {
        if (content.length < offset + expected.length()) {
            return false;
        }
        for (int index = 0; index < expected.length(); index++) {
            if (content[offset + index] != expected.charAt(index)) {
                return false;
            }
        }
        return true;
    }

    public static String contentDisposition(AttachmentKind kind, String filename) {
        String disposition = kind == AttachmentKind.TELEMETRY ? "attachment" : "inline";
        String header = disposition + "; filename=\"" + asciiFallback(filename) + "\"";
        if (!isAscii(filename)) {
            header += "; filename*=UTF-8''" + encodeRfc5987(filename);
        }
        return header;
    }

    private static boolean isAscii(String filename) {
        for (int index = 0; index < filename.length(); index++) {
            char character = filename.charAt(index);
            if (character < SPACE_CHAR || character > TILDE_CHAR) {
                return false;
            }
        }
        return true;
    }

    private static String asciiFallback(String filename) {
        StringBuilder fallback = new StringBuilder(filename.length());
        for (int index = 0; index < filename.length(); index++) {
            char character = filename.charAt(index);
            boolean unsafe = character < SPACE_CHAR || character > TILDE_CHAR
                    || character == '"' || character == '\\';
            fallback.append(unsafe ? '_' : character);
        }
        return fallback.toString();
    }

    private static String encodeRfc5987(String filename) {
        StringBuilder encoded = new StringBuilder();
        for (byte value : filename.getBytes(StandardCharsets.UTF_8)) {
            int unsigned = value & BYTE_MASK;
            if (isAttrChar(unsigned)) {
                encoded.append((char) unsigned);
            } else {
                encoded.append('%');
                encoded.append(HEX_DIGITS[(unsigned >> ASCII_SHIFT) & HEX_MASK]);
                encoded.append(HEX_DIGITS[unsigned & HEX_MASK]);
            }
        }
        return encoded.toString();
    }

    private static boolean isAttrChar(int value) {
        return value < ASCII_LIMIT && RFC5987_ATTR_CHARS.indexOf(value) >= 0;
    }

    public record ValidatedAttachment(String filename, String contentType, long sizeBytes) {
    }
}
