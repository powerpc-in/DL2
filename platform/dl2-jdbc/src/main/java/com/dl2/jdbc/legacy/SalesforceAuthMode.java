package com.dl2.jdbc.legacy;

import java.util.Locale;

/** Salesforce authentication selection for the existing Data Loader process. */
public enum SalesforceAuthMode {
    PASSWORD,
    OAUTH;

    public static SalesforceAuthMode parse(String value) {
        if (value == null || value.isBlank()) {
            return PASSWORD;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "password" -> PASSWORD;
            case "oauth", "oauth2", "sso" -> OAUTH;
            default -> throw new IllegalArgumentException("Unsupported auth mode: " + value);
        };
    }
}
