package com.dl2.jdbc;

import java.util.List;

/**
 * Milestone 1 module marker. Connector implementations are intentionally not
 * part of this milestone.
 */
public final class JdbcModule {
    public static final String MODULE_NAME = "dl2-jdbc";
    public static final List<String> PLANNED_DIALECTS =
            List.of("sqlserver", "snowflake", "mysql", "postgresql");

    private JdbcModule() {
    }

    public static String status() {
        return "foundation-only";
    }
}
