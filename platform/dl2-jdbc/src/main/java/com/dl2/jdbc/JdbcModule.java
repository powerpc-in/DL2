package com.dl2.jdbc;

import java.util.List;

/**
 * DL2 JDBC module. PostgreSQL and MySQL are live-tested SELECT sources; SQL
 * Server and Snowflake share the same DAO path and driver selection.
 */
public final class JdbcModule {
    public static final String MODULE_NAME = "dl2-jdbc";
    public static final List<String> PLANNED_DIALECTS =
            List.of("sqlserver", "snowflake", "mysql", "postgresql");

    private JdbcModule() {
    }

    public static String status() {
        return "multi-database-select-source";
    }
}
