package com.dl2.studio;

/**
 * Milestone 1 module identity. No migration UI is implemented.
 */
public final class StudioModule {
    public static final String MODULE_NAME = "dl2-studio";

    private StudioModule() {
    }

    public static String status() {
        return "foundation-only";
    }
}
