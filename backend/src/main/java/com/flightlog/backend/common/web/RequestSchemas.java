package com.flightlog.backend.common.web;

public final class RequestSchemas {
    // JSON Schema patterns search for a match; this excludes Java Character.isWhitespace characters.
    public static final String USERNAME_PATTERN = "^[A-Za-z0-9._-]+$";
    public static final String NONBLANK = "[^\\u0009-\\u000d\\u001c-\\u0020\\u1680\\u2000-\\u2006"
            + "\\u2008-\\u200a\\u2028\\u2029\\u205f\\u3000]";

    private RequestSchemas() {
    }
}
