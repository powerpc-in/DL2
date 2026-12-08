package com.dl2.launcher;

import com.dl2.session.SessionLock;
import com.dl2.session.SessionPaths;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Prototype session-aware launcher. The production Windows launcher will be a
 * signed native executable; this class proves the session/config/launch
 * contract and is usable for M1 verification.
 */
public final class LauncherMain {
    private static final String DEFAULT_INSTALL_ROOT =
            "C:\\Program Files\\DL2\\DataLoader";

    private LauncherMain() {
    }

    public static void main(String[] args) {
        int code;
        try {
            code = run(args);
        } catch (Exception e) {
            System.err.println("DL2 launcher error: " + e.getMessage());
            code = 2;
        }
        if (code != 0) {
            System.exit(code);
        }
    }

    static int run(String[] args) throws Exception {
        Options options = Options.parse(args);
        if (options.help) {
            printUsage();
            return 0;
        }

        Path installRoot = options.installRoot != null
                ? options.installRoot
                : Path.of(System.getenv().getOrDefault("DL2_INSTALL_ROOT", DEFAULT_INSTALL_ROOT));
        Path userRoot = options.userRoot != null ? options.userRoot : defaultUserRoot();
        Path defaults = installRoot.resolve("defaults");
        String javaExecutable = options.javaExecutable != null
                ? options.javaExecutable
                : defaultJavaExecutable();
        String classpath = options.classpath != null
                ? options.classpath
                : System.getenv().getOrDefault("DL2_CLASSPATH", "");
        String sessionName = options.sessionName != null
                ? options.sessionName
                : SessionPaths.resolveWindowsSessionName();

        List<String> applicationArgs = new ArrayList<>(options.applicationArgs);
        String swtJar = null;
        if (options.mode == LauncherPlan.Mode.CLASSIC) {
            swtJar = findSwtJar(installRoot);
            if (swtJar != null) {
                classpath = swtJar + (classpath.isBlank() ? "" : ";" + classpath);
            }
            if (applicationArgs.stream().noneMatch(a -> a.equals("swt.nativelib.inpath=true"))) {
                applicationArgs.add("swt.nativelib.inpath=true");
            }
        }

        LauncherPlan plan = LauncherPlan.create(installRoot, userRoot, sessionName,
                options.mode, javaExecutable, classpath, applicationArgs);

        if (options.dryRun) {
            System.out.println(plan.json());
            return 0;
        }
        if (options.printEnvironment) {
            for (Map.Entry<String, String> entry : plan.environment().entrySet()) {
                System.out.println(entry.getKey() + "=" + entry.getValue());
            }
            return 0;
        }

        plan.paths().createDirectories();
        plan.paths().seedConfig(defaults);
        configureSessionLogging(plan.paths());
        if (swtJar != null) {
            Path nativeDir = plan.paths().tmpDir().resolve("swt-native");
            SwtNativeExtractor.extract(Path.of(swtJar), nativeDir);
            plan.setJavaLibraryPath(nativeDir.toString());
        }
        Files.writeString(plan.paths().sessionRoot().resolve("session.json"),
                plan.json(), StandardCharsets.UTF_8);
        if (options.prepare) {
            System.out.println(plan.paths().sessionRoot());
            return 0;
        }

        try (SessionLock ignored = SessionLock.acquire(plan.paths().sessionRoot())) {
            ProcessBuilder builder = new ProcessBuilder(plan.command());
            builder.environment().putAll(plan.environment());
            builder.inheritIO();
            Process process = builder.start();
            return process.waitFor();
        }
    }

    private static Path defaultUserRoot() {
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.isBlank()) {
            return Path.of(localAppData, "DL2", "DataLoader");
        }
        return Path.of(System.getProperty("user.home"), "AppData", "Local", "DL2", "DataLoader");
    }

    private static String defaultJavaExecutable() {
        String exe = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")
                ? "java.exe" : "java";
        return Path.of(System.getProperty("java.home"), "bin", exe).toString();
    }

    /**
     * The shaded Salesforce Data Loader JAR contains macOS SWT classes. The
     * Windows SWT JAR must precede it on the classpath so the correct native
     * library is selected. This mirrors the original launcher's behavior.
     */
    private static String findSwtJar(Path installRoot) throws IOException {
        Path app = installRoot.resolve("app");
        if (!Files.isDirectory(app)) {
            return null;
        }
        try (var files = Files.list(app)) {
            return files.filter(path -> {
                        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                        return name.startsWith("swtwin32") && name.endsWith(".jar");
                    })
                    .map(Path::toString)
                    .sorted()
                    .findFirst()
                    .orElse(null);
        }
    }

    private static void configureSessionLogging(SessionPaths paths) throws IOException {
        Path log4j = paths.configDir().resolve("log4j2.properties");
        if (!Files.exists(log4j)) {
            return;
        }
        String text = Files.readString(log4j, StandardCharsets.UTF_8);
        String updated = text.replace("${sys:java.io.tmpdir}", "${sys:dl2.log.dir}");
        if (!updated.equals(text)) {
            Files.writeString(log4j, updated, StandardCharsets.UTF_8);
        }
    }

    private static void printUsage() {
        System.out.println("""
                DL2 launcher prototype
                Usage: LauncherMain --mode classic|studio [options] [-- application args]
                  --install-root <path>   Installation root (default: C:\\Program Files\\DL2\\DataLoader)
                  --user-root <path>      Per-user state root
                  --session-name <name>   Windows session name (default: SESSIONNAME)
                  --java <path>           Java executable
                  --classpath <value>     Application classpath
                  --dry-run               Print the launch plan as JSON; do not create files
                  --prepare               Create the session/config tree and exit without launching
                  --print-env             Print isolated environment values; do not launch
                  --help                  Show this help
                """);
    }

    private static final class Options {
        private LauncherPlan.Mode mode = LauncherPlan.Mode.CLASSIC;
        private Path installRoot;
        private Path userRoot;
        private String sessionName;
        private String javaExecutable;
        private String classpath;
        private boolean dryRun;
        private boolean prepare;
        private boolean printEnvironment;
        private boolean help;
        private final List<String> applicationArgs = new ArrayList<>();

        static Options parse(String[] args) {
            Options options = new Options();
            int i = 0;
            while (i < args.length) {
                String arg = args[i];
                if ("--".equals(arg)) {
                    i++;
                    while (i < args.length) {
                        options.applicationArgs.add(args[i++]);
                    }
                    break;
                }
                if ("--help".equals(arg)) {
                    options.help = true;
                    i++;
                    continue;
                }
                if ("--dry-run".equals(arg)) {
                    options.dryRun = true;
                    i++;
                    continue;
                }
                if ("--prepare".equals(arg)) {
                    options.prepare = true;
                    i++;
                    continue;
                }
                if ("--print-env".equals(arg)) {
                    options.printEnvironment = true;
                    i++;
                    continue;
                }
                String name = arg;
                String value = null;
                int eq = arg.indexOf('=');
                if (eq > 0) {
                    name = arg.substring(0, eq);
                    value = arg.substring(eq + 1);
                }
                if (value == null && requiresValue(name)) {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for " + name);
                    }
                    value = args[++i];
                }
                switch (name) {
                    case "--mode" -> options.mode = parseMode(value);
                    case "--install-root" -> options.installRoot = Path.of(value);
                    case "--user-root" -> options.userRoot = Path.of(value);
                    case "--session-name" -> options.sessionName = value;
                    case "--java" -> options.javaExecutable = value;
                    case "--classpath" -> options.classpath = value;
                    default -> throw new IllegalArgumentException("Unknown option: " + name);
                }
                i++;
            }
            return options;
        }

        private static boolean requiresValue(String name) {
            return switch (name) {
                case "--mode", "--install-root", "--user-root", "--session-name",
                        "--java", "--classpath" -> true;
                default -> false;
            };
        }

        private static LauncherPlan.Mode parseMode(String value) {
            if (value == null) {
                throw new IllegalArgumentException("--mode requires classic or studio");
            }
            return switch (value.toLowerCase(Locale.ROOT)) {
                case "classic" -> LauncherPlan.Mode.CLASSIC;
                case "studio" -> LauncherPlan.Mode.STUDIO;
                default -> throw new IllegalArgumentException("Unknown mode: " + value);
            };
        }
    }
}
