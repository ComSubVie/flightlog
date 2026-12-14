package com.flightlog.backend.airfield;

import com.flightlog.backend.common.web.ApiException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

public final class AirfieldMetadata {
    public static final int WEBSITE_URL_MAX_LENGTH = 2048;
    public static final int MADB_ID_MAX_LENGTH = 200;
    public static final double ELEVATION_MIN_METERS = -100_000;
    public static final double ELEVATION_MAX_METERS = 100_000;
    public static final String MADB_ID_PATTERN =
            "^(?:[0-9]+|[A-Z]{2}[0-9]+|https://ma-db\\.com/airfield/[0-9]+)$";
    public static final String MADB_ID_REQUEST_PATTERN =
            "^\\s*(?:[0-9]+|[A-Z]{2}[0-9]+|https://ma-db\\.com/airfield/[0-9]+)?\\s*$";
    private static final Pattern MADB_ID_VALUE = Pattern.compile(MADB_ID_PATTERN);
    // ECMAScript whitespace, as used by the generated request schema and browser String.trim().
    private static final String MADB_WHITESPACE =
            "[\\x09-\\x0D\\x20\\xA0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]";
    private static final Pattern MADB_SURROUNDING_WHITESPACE =
            Pattern.compile("^" + MADB_WHITESPACE + "+|" + MADB_WHITESPACE + "+\\z");

    private AirfieldMetadata() {
    }

    public static String normalizeWebsiteUrl(String value) {
        String normalized = trimToNull(value);
        if (normalized == null) {
            return null;
        }
        if (normalized.length() > WEBSITE_URL_MAX_LENGTH) {
            throw ApiException.badRequest("Website URL must be at most 2048 characters");
        }
        try {
            URI uri = new URI(normalized);
            if (!isAllowedWebsiteUri(uri)) {
                throw ApiException.badRequest("Website URL must be an absolute HTTP(S) URL without credentials");
            }
        } catch (URISyntaxException exception) {
            throw ApiException.badRequest("Website URL must be an absolute HTTP(S) URL without credentials");
        }
        return normalized;
    }

    /** Normalizes a website that is being written to an airfield: the general URL rules plus a domain-name host. */
    public static String normalizeAirfieldWebsiteUrl(String value) {
        String normalized = normalizeWebsiteUrl(value);
        requireDomainWebsite(normalized);
        return normalized;
    }

    /** Rejects an already normalized, present website whose host is not a domain name. */
    public static void requireDomainWebsite(String normalized) {
        if (normalized != null && !hasDomainName(normalized)) {
            throw ApiException.badRequest("Website URL must use a domain name, not an IP address");
        }
    }

    /** The shared domain-name host rule for airfield websites and Aeroclub source links. Bracketed IPv6 literals
     *  and hosts whose last label is not alphabetic (dotted IPv4 and bare numbers) are not domain names. */
    public static boolean hasDomainName(String normalizedUrl) {
        String host = URI.create(normalizedUrl).getHost();
        if (host == null || host.startsWith("[")) {
            return false;
        }
        String trimmed = host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
        String lastLabel = trimmed.substring(trimmed.lastIndexOf('.') + 1);
        return !lastLabel.isEmpty() && Character.isLetter(lastLabel.charAt(0));
    }

    private static boolean isAllowedWebsiteUri(URI uri) {
        return uri.isAbsolute() && isHttpScheme(uri.getScheme())
                && uri.getHost() != null && uri.getUserInfo() == null;
    }

    private static boolean isHttpScheme(String scheme) {
        return scheme != null
                && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"));
    }

    public static String normalizeMadbId(String value) {
        if (value == null) {
            return null;
        }
        String normalized = MADB_SURROUNDING_WHITESPACE.matcher(value).replaceAll("");
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > MADB_ID_MAX_LENGTH) {
            throw ApiException.badRequest("MADB ID must be at most 200 characters");
        }
        if (!MADB_ID_VALUE.matcher(normalized).matches()) {
            throw ApiException.badRequest(
                    "MADB ID must be a numeric ID, a country-code name, or a canonical MA-DB airfield URL");
        }
        return normalized;
    }

    public static Double validateElevation(Double elevationMeters) {
        if (elevationMeters != null && (!Double.isFinite(elevationMeters)
                || elevationMeters < ELEVATION_MIN_METERS || elevationMeters > ELEVATION_MAX_METERS)) {
            throw ApiException.badRequest("Elevation must be between -100000 and 100000 metres");
        }
        return elevationMeters;
    }

    public static Set<AirfieldType> normalizeTypes(Set<AirfieldType> types) {
        if (types == null) {
            return Set.of();
        }
        if (types.stream().anyMatch(java.util.Objects::isNull)) {
            throw ApiException.badRequest("Airfield types cannot contain null");
        }
        return Set.copyOf(new LinkedHashSet<>(types));
    }

    public static String trimToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    public record Values(Double elevationMeters, Set<AirfieldType> types, String websiteUrl, String madbId) {
        public Values {
            types = normalizeTypes(types);
        }
    }
}
