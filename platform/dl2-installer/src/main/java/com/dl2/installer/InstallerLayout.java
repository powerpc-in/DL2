package com.dl2.installer;

import java.nio.file.Path;

/**
 * Canonical paths for the machine-wide prototype. They match the approved
 * deployment design and are covered by a smoke test so naming cannot drift.
 */
public final class InstallerLayout {
    public static final Path INSTALL_ROOT =
            Path.of("C:\\Program Files\\DL2\\DataLoader");
    public static final Path PROGRAM_DATA_ROOT =
            Path.of("C:\\ProgramData\\DL2\\DataLoader");
    public static final Path USER_ROOT =
            Path.of("%LOCALAPPDATA%\\DL2\\DataLoader");
    public static final Path SHARED_ROOT =
            PROGRAM_DATA_ROOT.resolve("Shared");
    public static final Path START_MENU_ROOT =
            Path.of("C:\\ProgramData\\Microsoft\\Windows\\Start Menu\\Programs\\DL2 Data Migration");
    public static final String CLASSIC_SHORTCUT = "DL2 Data Loader.lnk";
    public static final String STUDIO_SHORTCUT = "DL2 Migration Studio.lnk";

    private InstallerLayout() {
    }

    public static String status() {
        return "prototype";
    }
}
