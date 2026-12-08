package com.dl2.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dl2.session.SessionPaths;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LauncherPlanTest {
    @TempDir
    Path tempDir;

    @Test
    void planIsolatesConfigStatusTempAndLogs() throws Exception {
        Path install = Files.createDirectories(tempDir.resolve("install"));
        Path defaults = Files.createDirectories(install.resolve("defaults"));
        Path user = Files.createDirectories(tempDir.resolve("user"));
        Files.writeString(defaults.resolve("config.properties"), "loader.csvComma=true\n");
        Files.writeString(defaults.resolve("log4j2.properties"),
                "property.basePath = ${sys:java.io.tmpdir}\n");

        LauncherPlan plan = LauncherPlan.createWithGuid(install, user, "RDP-Tcp#3",
                LauncherPlan.Mode.CLASSIC, "java", "app.jar", List.of("run.mode=ui"),
                42, UUID.randomUUID());
        plan.paths().createDirectories();
        plan.paths().seedConfig(defaults);

        assertTrue(plan.paths().configDir().startsWith(user));
        assertTrue(plan.paths().statusDir().startsWith(user));
        assertTrue(plan.paths().tmpDir().startsWith(user));
        assertTrue(plan.paths().logDir().startsWith(user));
        assertFalse(plan.paths().sessionRoot().startsWith(install));
        assertEquals(plan.paths().configDir().toString(),
                plan.environment().get("salesforce.config.dir"));
        assertEquals(plan.paths().tmpDir().toString(), plan.environment().get("TMP"));
        assertTrue(plan.command().contains("com.salesforce.dataloader.process.DataLoaderRunner"));
        assertTrue(plan.command().contains("run.mode=ui"));
        assertTrue(Files.exists(plan.paths().configDir().resolve("config.properties")));
    }

    @Test
    void twoLaunchesWithSameAccountUseDifferentSessionRoots() {
        Path install = tempDir.resolve("install");
        Path user = tempDir.resolve("user");
        LauncherPlan first = LauncherPlan.createWithGuid(install, user, "console",
                LauncherPlan.Mode.CLASSIC, "java", "", List.of(), 10, UUID.randomUUID());
        LauncherPlan second = LauncherPlan.createWithGuid(install, user, "console",
                LauncherPlan.Mode.CLASSIC, "java", "", List.of(), 11, UUID.randomUUID());
        assertNotEquals(first.paths().sessionRoot(), second.paths().sessionRoot());
    }

    @Test
    void studioModeUsesDl2MainClass() {
        LauncherPlan plan = LauncherPlan.createWithGuid(tempDir.resolve("install"),
                tempDir.resolve("user"), "console", LauncherPlan.Mode.STUDIO, "java", "",
                List.of(), 12, UUID.randomUUID());
        assertTrue(plan.command().contains("com.dl2.studio.StudioMain"));
        assertEquals("studio", plan.environment().get("dl2.mode"));
    }

    @Test
    void dryRunJsonContainsIsolationPaths() throws Exception {
        Path install = Files.createDirectories(tempDir.resolve("install"));
        Path user = Files.createDirectories(tempDir.resolve("user"));
        LauncherPlan plan = LauncherPlan.createWithGuid(install, user, "console",
                LauncherPlan.Mode.CLASSIC, "java", "", List.of(), 13, UUID.randomUUID());
        String json = plan.json();
        assertTrue(json.contains("\"product\":\"DL2\""));
        assertTrue(json.contains(plan.paths().configDir().toString().replace("\\", "\\\\")));
        assertTrue(json.contains("\"salesforce.config.dir\""));
        assertFalse(json.contains(install.resolve("configs").toString()));
    }
}
