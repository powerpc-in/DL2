package com.dl2.launcher;

import com.dl2.session.SessionPaths;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Immutable description of a DL2 launch. This class has no UI dependency and
 * can be tested without starting a JVM.
 */
public final class LauncherPlan {
    public enum Mode {
        CLASSIC("com.salesforce.dataloader.process.DataLoaderRunner"),
        STUDIO("com.dl2.studio.StudioMain");

        private final String mainClass;

        Mode(String mainClass) {
            this.mainClass = mainClass;
        }

        public String mainClass() {
            return mainClass;
        }
    }

    private final SessionPaths paths;
    private final Mode mode;
    private final String javaExecutable;
    private final String classpath;
    private final List<String> applicationArgs;
    private final Map<String, String> environment;
    private String javaLibraryPath;

    private LauncherPlan(SessionPaths paths, Mode mode, String javaExecutable,
                         String classpath, List<String> applicationArgs) {
        this.paths = paths;
        this.mode = mode;
        this.javaExecutable = javaExecutable;
        this.classpath = classpath;
        this.applicationArgs = List.copyOf(applicationArgs);
        this.environment = buildEnvironment(paths, mode);
    }

    public static LauncherPlan create(Path installRoot, Path userRoot,
                                      String sessionName, Mode mode,
                                      String javaExecutable, String classpath,
                                      List<String> applicationArgs) {
        long pid = ProcessHandle.current().pid();
        SessionPaths paths = SessionPaths.create(installRoot, userRoot, sessionName, pid,
                UUID.randomUUID());
        return new LauncherPlan(paths, mode, javaExecutable, classpath,
                applicationArgs == null ? List.of() : applicationArgs);
    }

    public static LauncherPlan createWithGuid(Path installRoot, Path userRoot,
                                              String sessionName, Mode mode,
                                              String javaExecutable, String classpath,
                                              List<String> applicationArgs,
                                              long pid, UUID guid) {
        SessionPaths paths = SessionPaths.create(installRoot, userRoot, sessionName, pid, guid);
        return new LauncherPlan(paths, mode, javaExecutable, classpath,
                applicationArgs == null ? List.of() : applicationArgs);
    }

    private static Map<String, String> buildEnvironment(SessionPaths paths, Mode mode) {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("salesforce.config.dir", paths.configDir().toString());
        env.put("process.statusOutputDirectory", paths.statusDir().toString());
        env.put("process.lastRunOutputDirectory", paths.stateDir().resolve("lastrun").toString());
        env.put("java.io.tmpdir", paths.tmpDir().toString());
        env.put("TMP", paths.tmpDir().toString());
        env.put("TEMP", paths.tmpDir().toString());
        env.put("log4j2.configurationFile",
                paths.configDir().resolve("log4j2.properties").toString());
        env.put("dl2.session.id", paths.sessionRoot().getFileName().toString());
        env.put("dl2.mode", mode.name().toLowerCase());
        env.put("dl2.log.dir", paths.logDir().toString());
        env.put("dl2.install.root", paths.installRoot().toString());
        return Map.copyOf(env);
    }

    public List<String> command() {
        List<String> command = new ArrayList<>();
        command.add(javaExecutable);
        command.add("-Djava.io.tmpdir=" + paths.tmpDir());
        if (javaLibraryPath != null && !javaLibraryPath.isBlank()) {
            command.add("-Djava.library.path=" + javaLibraryPath);
        }
        command.add("-Dlog4j2.configurationFile="
                + paths.configDir().resolve("log4j2.properties"));
        command.add("-Ddl2.session.id=" + paths.sessionRoot().getFileName());
        command.add("-Ddl2.log.dir=" + paths.logDir());
        command.add("-Ddl2.install.root=" + paths.installRoot());
        command.add("-XX:ErrorFile=" + paths.logDir().resolve("hs_err_%p.log"));
        if (classpath != null && !classpath.isBlank()) {
            command.add("-cp");
            command.add(classpath);
        }
        command.add(mode.mainClass());
        command.addAll(applicationArgs);
        return List.copyOf(command);
    }

    public String json() {
        StringBuilder json = new StringBuilder();
        json.append('{');
        field(json, "product", "DL2");
        json.append(',');
        field(json, "mode", mode.name().toLowerCase());
        json.append(',');
        field(json, "mainClass", mode.mainClass());
        json.append(',');
        field(json, "sessionRoot", paths.sessionRoot().toString());
        json.append(',');
        field(json, "configDir", paths.configDir().toString());
        json.append(',');
        field(json, "statusDir", paths.statusDir().toString());
        json.append(',');
        field(json, "tmpDir", paths.tmpDir().toString());
        json.append(',');
        field(json, "logDir", paths.logDir().toString());
        json.append(',');
        field(json, "installRoot", paths.installRoot().toString());
        json.append(",\"environment\":{");
        boolean first = true;
        for (Map.Entry<String, String> entry : environment.entrySet()) {
            if (!first) {
                json.append(',');
            }
            first = false;
            quote(json, entry.getKey());
            json.append(':');
            quote(json, entry.getValue());
        }
        json.append("},\"command\":[");
        List<String> command = command();
        for (int i = 0; i < command.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            quote(json, command.get(i));
        }
        json.append("]}");
        return json.toString();
    }

    private static void field(StringBuilder json, String name, String value) {
        quote(json, name);
        json.append(':');
        quote(json, value);
    }

    private static void quote(StringBuilder json, String value) {
        json.append('"');
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> json.append("\\\"");
                case '\\' -> json.append("\\\\");
                case '\n' -> json.append("\\n");
                case '\r' -> json.append("\\r");
                case '\t' -> json.append("\\t");
                default -> json.append(c);
            }
        }
        json.append('"');
    }

    public SessionPaths paths() {
        return paths;
    }

    public Mode mode() {
        return mode;
    }

    public Map<String, String> environment() {
        return environment;
    }

    public void setJavaLibraryPath(String javaLibraryPath) {
        this.javaLibraryPath = javaLibraryPath;
    }
}
