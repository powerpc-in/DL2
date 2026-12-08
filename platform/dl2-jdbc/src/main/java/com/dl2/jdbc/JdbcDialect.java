package com.dl2.jdbc;

import java.util.Locale;

/**
 * Supported JDBC dialects. Vendor-specific behavior is limited to driver
 * selection and URL construction; reading and writing remain on the shared
 * upstream DAO path.
 */
public enum JdbcDialect {
    POSTGRESQL("postgresql", JdbcConnectionProfile.POSTGRESQL_DRIVER, 5432),
    SQL_SERVER("sqlserver", JdbcConnectionProfile.SQL_SERVER_DRIVER, 1433),
    SNOWFLAKE("snowflake", "net.snowflake.client.jdbc.SnowflakeDriver", -1),
    MYSQL("mysql", "org.mariadb.jdbc.Driver", 3306);

    private final String id;
    private final String driverClass;
    private final int defaultPort;

    JdbcDialect(String id, String driverClass, int defaultPort) {
        this.id = id;
        this.driverClass = driverClass;
        this.defaultPort = defaultPort;
    }

    public String id() {
        return id;
    }

    public String driverClass() {
        return driverClass;
    }

    public int defaultPort() {
        return defaultPort;
    }

    public static JdbcDialect parse(String value) {
        if (value == null || value.isBlank()) {
            return POSTGRESQL;
        }
        String normalized = value.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
        return switch (normalized) {
            case "postgres", "postgresql" -> POSTGRESQL;
            case "sqlserver", "mssql", "microsoftsqlserver" -> SQL_SERVER;
            case "snowflake" -> SNOWFLAKE;
            case "mysql", "mariadb" -> MYSQL;
            default -> throw new IllegalArgumentException("Unsupported dialect: " + value);
        };
    }
}
