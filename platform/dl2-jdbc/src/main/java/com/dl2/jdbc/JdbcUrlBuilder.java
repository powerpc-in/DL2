package com.dl2.jdbc;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds JDBC URLs for the supported dialects. Advanced users can override the
 * URL in the CLI.
 */
public final class JdbcUrlBuilder {
    private JdbcUrlBuilder() {
    }

    public static String build(JdbcDialect dialect, String host, int port,
                               String database, String schema, String warehouse,
                               String role, String account) {
        if (dialect == null) {
            throw new IllegalArgumentException("dialect is required");
        }
        if (dialect == JdbcDialect.SNOWFLAKE) {
            String snowflakeHost = snowflakeHost(account, host);
            Map<String, String> params = new LinkedHashMap<>();
            put(params, "db", database);
            put(params, "schema", schema);
            put(params, "warehouse", warehouse);
            put(params, "role", role);
            return "jdbc:snowflake://" + snowflakeHost + "/?" + query(params);
        }

        String actualHost = require(host, "host");
        String actualDatabase = require(database, "database");
        int actualPort = port > 0 ? port : dialect.defaultPort();
        return switch (dialect) {
            case POSTGRESQL -> "jdbc:postgresql://" + actualHost + ":" + actualPort
                    + "/" + encodePath(actualDatabase);
            case SQL_SERVER -> "jdbc:sqlserver://" + actualHost + ":" + actualPort
                    + ";databaseName=" + actualDatabase
                    + ";encrypt=true;trustServerCertificate=false";
            case MYSQL -> "jdbc:mariadb://" + actualHost + ":" + actualPort
                    + "/" + encodePath(actualDatabase) + "?useSsl=true";
            default -> throw new IllegalArgumentException("Unsupported dialect: " + dialect);
        };
    }

    private static String snowflakeHost(String account, String host) {
        String value = (host == null || host.isBlank()) ? account : host;
        value = require(value, "account/host");
        value = value.replaceFirst("^https?://", "");
        value = value.replaceAll("/+$", "");
        if (!value.contains("snowflakecomputing.com")) {
            value = value + ".snowflakecomputing.com";
        }
        return value;
    }

    private static void put(Map<String, String> map, String key, String value) {
        if (value != null && !value.isBlank()) {
            map.put(key, value);
        }
    }

    private static String query(Map<String, String> params) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (builder.length() > 0) {
                builder.append('&');
            }
            builder.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
        }
        return builder.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String encodePath(String value) {
        return value.replace(" ", "%20");
    }

    private static String require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
        return value;
    }
}
