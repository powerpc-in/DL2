package com.dl2.jdbc;

import java.util.Arrays;
import java.util.Objects;

/**
 * Minimal JDBC connection profile for the internal DL2 database slice.
 * Passwords are carried in memory only and are redacted from toString().
 */
public final class JdbcConnectionProfile {
    public static final String POSTGRESQL_DRIVER = "org.postgresql.Driver";
    public static final String SQL_SERVER_DRIVER = "com.microsoft.sqlserver.jdbc.SQLServerDriver";

    private final String name;
    private final String driverClass;
    private final String jdbcUrl;
    private final String username;
    private final char[] password;

    public JdbcConnectionProfile(String name, String driverClass, String jdbcUrl,
                                 String username, char[] password) {
        this.name = Objects.requireNonNullElse(name, "database");
        this.driverClass = requireText(driverClass, "driverClass");
        this.jdbcUrl = requireText(jdbcUrl, "jdbcUrl");
        this.username = Objects.requireNonNullElse(username, "");
        this.password = password == null ? new char[0] : password.clone();
    }

    public static JdbcConnectionProfile postgres(String url, String username, char[] password) {
        return new JdbcConnectionProfile("postgresql", POSTGRESQL_DRIVER, url, username, password);
    }

    public String name() {
        return name;
    }

    public String driverClass() {
        return driverClass;
    }

    public String jdbcUrl() {
        return jdbcUrl;
    }

    public String username() {
        return username;
    }

    public char[] passwordCopy() {
        return password.clone();
    }

    public void clearPassword() {
        Arrays.fill(password, '\0');
    }

    @Override
    public String toString() {
        return "JdbcConnectionProfile{name='" + name + "', driverClass='" + driverClass
                + "', jdbcUrl='" + jdbcUrl + "', username='" + username
                + "', password=[REDACTED]}";
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
