package com.dl2.migration;

/**
 * Milestone 1 module marker. The migration domain, DAG, checkpointing, and
 * execution engine are intentionally absent in this milestone.
 */
public final class MigrationModule {
    public static final String MODULE_NAME = "dl2-migration";
    public static final String CHECKPOINT_STORE = "H2 (planned, behind an interface)";

    private MigrationModule() {
    }

    public static String status() {
        return "foundation-only";
    }

    public static boolean migrationFeaturesImplemented() {
        return false;
    }
}
