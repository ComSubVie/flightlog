package com.flightlog.backend.user;

public final class EmailRules {
    public static final int MAX_EMAIL_LENGTH = 254;
    public static final String EMAIL_PATTERN = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$";
    public static final String EMAIL_DESCRIPTION = "Email address such as pilot+club@example.org, matched without "
            + "regard to case.";

    private EmailRules() {
    }
}
