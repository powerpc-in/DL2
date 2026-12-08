package com.dl2.jdbc.cli;

import com.dl2.jdbc.JdbcConnectionProfile;
import com.dl2.jdbc.JdbcConnectionTester;
import com.dl2.jdbc.JdbcDialect;
import com.dl2.jdbc.JdbcUrlBuilder;
import com.dl2.jdbc.legacy.DataLoaderProcessConfigGenerator;
import com.dl2.jdbc.legacy.LegacyDatabaseReader;
import com.salesforce.dataloader.dao.csv.CSVFileWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Minimal internal CLI: execute a read-only JDBC query and write the result
 * through the existing Data Loader CSV writer.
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
        String url = options.url != null ? options.url
                : JdbcUrlBuilder.build(options.dialect, options.host, options.port,
                        options.database, options.schema, options.warehouse,
                        options.role, options.account);
        String driver = options.driver != null ? options.driver : options.dialect.driverClass();
        JdbcConnectionProfile profile = new JdbcConnectionProfile(
                options.dialect.id(), driver, url, options.user, password.toCharArray());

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
                CSVFileWriter writer = new CSVFileWriter(
                        options.output.toString(), source.appConfig(), ",");
                int rowsWritten = 0;
                long start = System.nanoTime();
                try {
                    writer.open();
                    writer.setColumnNames(source.columns());
                    while (true) {
                        var batch = source.readNextBatch(options.batchSize);
                        if (batch.isEmpty()) {
                            break;
                        }
                        writer.writeRowList(batch);
                        rowsWritten += batch.size();
                    }
                } finally {
                    writer.close();
                }
                long elapsed = (System.nanoTime() - start) / 1_000_000L;
                if (options.processConfigDir != null) {
                    DataLoaderProcessConfigGenerator.FilesResult configs =
                            DataLoaderProcessConfigGenerator.write(options.processConfigDir,
                                    profile, options.query, source.columns(),
                                    new DataLoaderProcessConfigGenerator.Target(
                                            options.entity, options.operation, options.sfdcUsername,
                                            options.mappingFile, options.sfdcEndpoint));
                    System.out.println("Data Loader database config: " + configs.databaseConf());
                    System.out.println("Data Loader process config:  " + configs.processConf());
                }
                System.out.println("Rows written: " + rowsWritten);
                System.out.println("Columns: " + String.join(", ", source.columns()));
                System.out.println("Output: " + options.output.toAbsolutePath());
                System.out.println("Elapsed: " + elapsed + " ms");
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
                Usage: DatabaseToCsvCommand --dialect <postgresql|sqlserver|snowflake|mysql>
                       --host <host> --database <db> --user <user> --query <SELECT> --output <csv>
                       [--port <port>] [--schema <schema>] [--warehouse <wh>] [--role <role>]
                       [--account <snowflake-account>] [--url <jdbc-url>]
                       [--driver <class>] [--password-env <name>] [--config-dir <path>]
                       [--batch-size <n>]
                       [--process-config-dir <dir> --entity <name> --operation <op>
                        --sfdc-username <user> [--mapping-file <sdl>] [--sfdc-endpoint <url>]]
                  --help                 Show this help
                """);
    }

    private static final class Options {
        private JdbcDialect dialect = JdbcDialect.POSTGRESQL;
        private String driver;
        private String url;
        private String host;
        private int port;
        private String database;
        private String schema;
        private String warehouse;
        private String role;
        private String account;
        private String user;
        private String passwordEnv = "DL2_DB_PASSWORD";
        private String query;
        private Path output;
        private Path configDir;
        private int batchSize = 200;
        private Path processConfigDir;
        private String entity;
        private String operation = "upsert";
        private String sfdcUsername;
        private String mappingFile;
        private String sfdcEndpoint = "https://login.salesforce.com";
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
                    case "--dialect" -> options.dialect = JdbcDialect.parse(value);
                    case "--driver" -> options.driver = value;
                    case "--url" -> options.url = value;
                    case "--host" -> options.host = value;
                    case "--port" -> options.port = Integer.parseInt(value);
                    case "--database" -> options.database = value;
                    case "--schema" -> options.schema = value;
                    case "--warehouse" -> options.warehouse = value;
                    case "--role" -> options.role = value;
                    case "--account" -> options.account = value;
                    case "--user" -> options.user = value;
                    case "--password-env" -> options.passwordEnv = value;
                    case "--query" -> options.query = value;
                    case "--output" -> options.output = Path.of(value);
                    case "--config-dir" -> options.configDir = Path.of(value);
                    case "--batch-size" -> options.batchSize = Integer.parseInt(value);
                    case "--process-config-dir" -> options.processConfigDir = Path.of(value);
                    case "--entity" -> options.entity = value;
                    case "--operation" -> options.operation = value;
                    case "--sfdc-username" -> options.sfdcUsername = value;
                    case "--mapping-file" -> options.mappingFile = value;
                    case "--sfdc-endpoint" -> options.sfdcEndpoint = value;
                    default -> throw new IllegalArgumentException("Unknown option: " + name);
                }
            }
            if (!options.help) {
                require(options.user, "--user");
                require(options.query, "--query");
                if (options.output == null) {
                    throw new IllegalArgumentException("--output is required");
                }
                if (options.url == null) {
                    if (options.dialect == JdbcDialect.SNOWFLAKE) {
                        require(options.account != null ? options.account : options.host,
                                "--account or --host");
                    } else {
                        require(options.host, "--host");
                    }
                    require(options.database, "--database");
                }
                if (options.processConfigDir != null) {
                    require(options.entity, "--entity");
                    require(options.sfdcUsername, "--sfdc-username");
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
