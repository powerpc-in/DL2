package com.dl2.jdbc;

import java.util.List;

/**
 * DL2 JDBC module. The first internal slice implements PostgreSQL SELECT as a
 * source through the existing Salesforce Data Loader DatabaseReader.
 */
public final class JdbcModule {
    public static final String MODULE_NAME = "dl2-jdbc";
    public static final List<String> PLANNED_DIALECTS =
            List.of("sqlserver", "snowflake", "mysql", "postgresql");

    private JdbcModule() {
    }

    public static String status() {
        return "postgresql-select-source";
    }
}
