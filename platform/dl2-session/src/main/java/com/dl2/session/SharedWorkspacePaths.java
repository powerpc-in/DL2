package com.dl2.session;

import java.nio.file.Path;

/**
 * Path constants for the controlled shared workspace. This class does not
 * grant access; ACLs and security groups enforce access.
 */
public final class SharedWorkspacePaths {
    public static final String PROGRAM_DATA = "ProgramData";
    public static final String VENDOR = "DL2";
    public static final String PRODUCT = "DataLoader";
    public static final String SHARED = "Shared";

    private final Path root;

    public SharedWorkspacePaths(Path programDataRoot) {
        this.root = programDataRoot.toAbsolutePath().normalize()
                .resolve(VENDOR).resolve(PRODUCT).resolve(SHARED);
    }

    public Path root() {
        return root;
    }

    public Path projects() {
        return root.resolve("projects");
    }

    public Path connections() {
        return root.resolve("connections");
    }

    public Path mappings() {
        return root.resolve("mappings");
    }

    public Path templates() {
        return root.resolve("templates");
    }

    public Path locks() {
        return root.resolve("locks");
    }

    public Path audit() {
        return root.resolve("audit");
    }

    public Path quarantine() {
        return root.resolve("quarantine");
    }
}
