package com.flightlog.backend.auth;

import java.nio.charset.StandardCharsets;

public final class PasswordLimits {
    public static final int MAX_UTF8_BYTES = 72;

    private PasswordLimits() {
    }

    public static boolean isWithinUtf8ByteLimit(String password) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length <= MAX_UTF8_BYTES;
    }
}
