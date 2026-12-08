package com.dl2.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SessionPathsTest {
    @TempDir
    Path tempDir;

    @Test
    void isolatesSessionsOutsideInstallRoot() throws IOException {
        Path install = Files.createDirectories(tempDir.resolve("install"));
        Path user = Files.createDirectories(tempDir.resolve("user"));
        Path defaults = Files.createDirectories(install.resolve("defaults"));
        Files.writeString(defaults.resolve("config.properties"), "loader.csvComma=true\n");
        Files.writeString(defaults.resolve("log4j2.properties"), "name=test\n");

        SessionPaths first = SessionPaths.create(install, user, "RDP-Tcp#1", 100, UUID.randomUUID());
        SessionPaths second = SessionPaths.create(install, user, "RDP-Tcp#1", 101, UUID.randomUUID());

        first.createDirectories();
        first.seedConfig(defaults);
        second.createDirectories();
        second.seedConfig(defaults);

        assertNotEquals(first.sessionRoot(), second.sessionRoot());
        assertTrue(first.configDir().startsWith(user));
        assertTrue(first.statusDir().startsWith(user));
        assertTrue(first.tmpDir().startsWith(user));
        assertTrue(first.logDir().startsWith(user));
        assertFalse(first.sessionRoot().startsWith(install));
        assertTrue(Files.exists(first.configDir().resolve("config.properties")));
        assertTrue(Files.exists(first.tmpDir()));
        assertTrue(Files.exists(first.statusDir()));
        assertTrue(Files.exists(first.logDir()));
    }

    @Test
    void rejectsUserRootInsideInstallRoot() {
        Path install = tempDir.resolve("install");
        Path user = install.resolve("user");
        assertThrows(IllegalArgumentException.class,
                () -> SessionPaths.create(install, user, "console", 1, UUID.randomUUID()));
    }

    @Test
    void lockPreventsConcurrentOwner() throws Exception {
        Path session = Files.createDirectories(tempDir.resolve("session"));
        try (SessionLock ignored = SessionLock.acquire(session)) {
            assertThrows(IOException.class, () -> SessionLock.acquire(session));
        }
        try (SessionLock ignored = SessionLock.acquire(session)) {
            assertTrue(Files.exists(session.resolve("session.lock")));
        }
    }

    @Test
    void sharedWorkspaceUsesProgramDataPath() {
        SharedWorkspacePaths shared = new SharedWorkspacePaths(tempDir.resolve("ProgramData"));
        assertEquals(tempDir.resolve("ProgramData").resolve("DL2").resolve("DataLoader").resolve("Shared"),
                shared.root());
        assertTrue(shared.connections().startsWith(shared.root()));
    }
}
