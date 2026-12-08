package com.dl2.jdbc.cli;

import com.dl2.jdbc.JdbcConnectionProfile;
import com.dl2.jdbc.JdbcConnectionTester;
import com.dl2.jdbc.legacy.LegacyDatabaseReader;
import com.salesforce.dataloader.dao.csv.CSVFileWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Minimal internal CLI: execute a read-only JDBC query and write the result
 * through the existing Data Loader CSV writer. The CSV can then be consumed by
 * the existing Data Loader upsert/insert flow.
 */
public final class DatabaseToCsvCommand {
    private DatabaseToCsvCommand() {
    }

    public static void main(String[] args) {
        int code = run(args);
        if (code != 0) {
            System.exit(code);
        }
    }

    public static int run(String[] args) {
        Options options;
        try {
            options = Options.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Argument error: " + e.getMessage());
            printUsage();
            return 2;
        }
        if (options.help) {
            printUsage();
            return 0;
        }

        Path configDir = options.configDir != null ? options.configDir
                : Path.of(System.getProperty("java.io.tmpdir"),
                        "dl2-db-source-" + UUID.randomUUID());
        try {
            Files.createDirectories(configDir);
            Path logTmp = configDir.resolve("tmp");
            Files.createDirectories(logTmp);
            System.setProperty("java.io.tmpdir", logTmp.toString());
        } catch (Exception e) {
            System.err.println("Unable to prepare config directory: " + e.getMessage());
            return 2;
        }
        String password = System.getenv().getOrDefault(options.passwordEnv, "");
        JdbcConnectionProfile profile = new JdbcConnectionProfile(
                "source", options.driver, options.url, options.user, password.toCharArray());

        try {
            JdbcConnectionTester.TestResult test = new JdbcConnectionTester().test(profile);
            if (!test.success()) {
                System.err.println("Connection failed: " + test.message());
                return 3;
            }
            System.out.println("Connection successful: " + test.productName()
                    + " " + test.productVersion() + " (" + test.elapsedMillis() + " ms)");

            try (LegacyDatabaseReader source = LegacyDatabaseReader.open(
                    profile, options.query, configDir, options.batchSize)) {
                LegacyDatabaseReader.QueryResult result =
                        source.readAllWithConfig(options.batchSize);
                CSVFileWriter writer = new CSVFileWriter(
                        options.output.toString(), result.appConfig(), ",");
                try {
                    writer.open();
                    writer.setColumnNames(result.columns());
                    writer.writeRowList(result.rows());
                } finally {
                    writer.close();
                }
                System.out.println("Rows written: " + result.rows().size());
                System.out.println("Columns: " + String.join(", ", result.columns()));
                System.out.println("Output: " + options.output.toAbsolutePath());
                System.out.println("Elapsed: " + result.elapsedMillis() + " ms");
            }
            return 0;
        } catch (Exception e) {
            System.err.println("Database operation failed: " + e.getMessage());
            return 4;
        }
    }

    private static void printUsage() {
        System.out.println("""
                DL2 database SELECT -> Data Loader CSV
                Usage: DatabaseToCsvCommand --url <jdbc-url> --user <user> --query <SELECT> --output <csv>
                  --driver <class>       JDBC driver (default: org.postgresql.Driver)
                  --password-env <name>  Environment variable containing password (default: DL2_DB_PASSWORD)
                  --config-dir <path>    Temporary Data Loader config directory
                  --batch-size <n>       DAO read batch size (default: 200)
                  --help                 Show this help
                """);
    }

    private static final class Options {
        private String driver = JdbcConnectionProfile.POSTGRESQL_DRIVER;
        private String url;
        private String user;
        private String passwordEnv = "DL2_DB_PASSWORD";
        private String query;
        private Path output;
        private Path configDir;
        private int batchSize = 200;
        private boolean help;

        static Options parse(String[] args) {
            Options options = new Options();
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                String name = arg;
                String value = null;
                int eq = arg.indexOf('=');
                if (eq > 0) {
                    name = arg.substring(0, eq);
                    value = arg.substring(eq + 1);
                }
                if ("--help".equals(name)) {
                    options.help = true;
                    continue;
                }
                if (value == null) {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for " + name);
                    }
                    value = args[++i];
                }
                switch (name) {
                    case "--driver" -> options.driver = value;
                    case "--url" -> options.url = value;
                    case "--user" -> options.user = value;
                    case "--password-env" -> options.passwordEnv = value;
                    case "--query" -> options.query = value;
                    case "--output" -> options.output = Path.of(value);
                    case "--config-dir" -> options.configDir = Path.of(value);
                    case "--batch-size" -> options.batchSize = Integer.parseInt(value);
                    default -> throw new IllegalArgumentException("Unknown option: " + name);
                }
            }
            if (!options.help) {
                require(options.url, "--url");
                require(options.user, "--user");
                require(options.query, "--query");
                if (options.output == null) {
                    throw new IllegalArgumentException("--output is required");
                }
            }
            return options;
        }

        private static void require(String value, String name) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException(name + " is required");
            }
        }
    }
}
