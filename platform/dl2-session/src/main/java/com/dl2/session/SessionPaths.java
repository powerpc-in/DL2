package com.dl2.session;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.UUID;

/**
 * Calculates and creates the private, per-session runtime tree.
 *
 * <p>No method in this class writes under the installation root. The
 * installer and launcher must treat the installation directory as read-only.</p>
 */
public final class SessionPaths {
    public static final String PROFILE = "profile";
    public static final String SESSIONS = "sessions";
    public static final String SHARED = "Shared";

    private final Path installRoot;
    private final Path userRoot;
    private final Path profileDir;
    private final Path sessionRoot;
    private final Path configDir;
    private final Path statusDir;
    private final Path tmpDir;
    private final Path logDir;
    private final Path stateDir;

    private SessionPaths(Path installRoot, Path userRoot, String sessionName,
                         long processId, UUID sessionGuid) {
        this.installRoot = normalizeAbsolute(installRoot, "installRoot");
        this.userRoot = normalizeAbsolute(userRoot, "userRoot");
        if (this.installRoot.equals(this.userRoot)
                || this.userRoot.startsWith(this.installRoot)) {
            throw new IllegalArgumentException(
                    "User data root must not be inside the read-only installation root");
        }
        if (sessionGuid == null) {
            throw new IllegalArgumentException("sessionGuid is required");
        }

        String sessionToken = "s" + sanitize(sessionName) + "-p" + processId
                + "-" + sessionGuid;
        this.profileDir = this.userRoot.resolve(PROFILE);
        this.sessionRoot = this.userRoot.resolve(SESSIONS).resolve(sessionToken);
        this.configDir = sessionRoot.resolve("config");
        this.statusDir = sessionRoot.resolve("status");
        this.tmpDir = sessionRoot.resolve("tmp");
        this.logDir = profileDir.resolve("logs").resolve(sessionToken);
        this.stateDir = sessionRoot.resolve("state");

        assertContained(this.userRoot, this.profileDir, "profile");
        assertContained(this.userRoot, this.sessionRoot, "session");
    }

    public static SessionPaths create(Path installRoot, Path userRoot,
                                      String sessionName, long processId,
                                      UUID sessionGuid) {
        return new SessionPaths(installRoot, userRoot, sessionName, processId, sessionGuid);
    }

    public static String resolveWindowsSessionName() {
        String value = System.getenv("SESSIONNAME");
        return (value == null || value.isBlank()) ? "console" : value;
    }

    public static String newSessionToken(String sessionName, long processId) {
        return "s" + sanitize(sessionName) + "-p" + processId + "-" + UUID.randomUUID();
    }

    public void createDirectories() throws IOException {
        Files.createDirectories(profileDir.resolve("config"));
        Files.createDirectories(profileDir.resolve("security"));
        Files.createDirectories(profileDir.resolve("state"));
        Files.createDirectories(logDir);
        Files.createDirectories(configDir);
        Files.createDirectories(statusDir);
        Files.createDirectories(tmpDir);
        Files.createDirectories(stateDir);

        Path realUserRoot = userRoot.toRealPath();
        Path realSessionRoot = sessionRoot.toRealPath();
        if (!realSessionRoot.startsWith(realUserRoot)) {
            throw new IOException("Session path escaped the private user root");
        }
    }

    /**
     * Copies the installed, non-secret default configuration into the private
     * profile and then into the session directory. Existing user files are
     * never overwritten.
     */
    public void seedConfig(Path installedDefaults) throws IOException {
        Objects.requireNonNull(installedDefaults, "installedDefaults");
        Path profileConfig = profileDir.resolve("config");
        Files.createDirectories(profileConfig);
        Files.createDirectories(configDir);

        if (!Files.isDirectory(installedDefaults)) {
            Files.createFile(configDir.resolve("config.properties"));
            return;
        }

        try (var paths = Files.list(installedDefaults)) {
            for (Path source : paths.filter(Files::isRegularFile).toList()) {
                Path profileTarget = profileConfig.resolve(source.getFileName().toString());
                if (!Files.exists(profileTarget)) {
                    Files.copy(source, profileTarget, StandardCopyOption.COPY_ATTRIBUTES);
                }
                Path sessionTarget = configDir.resolve(source.getFileName().toString());
                if (!Files.exists(sessionTarget)) {
                    Files.copy(profileTarget, sessionTarget, StandardCopyOption.COPY_ATTRIBUTES);
                }
            }
        }
        if (!Files.exists(configDir.resolve("config.properties"))) {
            Files.createFile(configDir.resolve("config.properties"));
        }
    }

    public Path installRoot() {
        return installRoot;
    }

    public Path userRoot() {
        return userRoot;
    }

    public Path profileDir() {
        return profileDir;
    }

    public Path sessionRoot() {
        return sessionRoot;
    }

    public Path configDir() {
        return configDir;
    }

    public Path statusDir() {
        return statusDir;
    }

    public Path tmpDir() {
        return tmpDir;
    }

    public Path logDir() {
        return logDir;
    }

    public Path stateDir() {
        return stateDir;
    }

    private static Path normalizeAbsolute(Path path, String label) {
        Objects.requireNonNull(path, label);
        if (!path.isAbsolute()) {
            throw new IllegalArgumentException(label + " must be absolute");
        }
        return path.normalize();
    }

    private static void assertContained(Path parent, Path child, String label) {
        if (!child.startsWith(parent)) {
            throw new IllegalArgumentException(label + " escaped its parent");
        }
    }

    private static String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return "console";
        }
        String cleaned = value.replaceAll("[^A-Za-z0-9._-]", "-");
        if (cleaned.length() > 40) {
            cleaned = cleaned.substring(0, 40);
        }
        return cleaned;
    }
}
