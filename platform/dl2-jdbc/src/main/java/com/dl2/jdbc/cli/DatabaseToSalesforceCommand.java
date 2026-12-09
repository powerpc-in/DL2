package com.dl2.jdbc.cli;

import com.dl2.jdbc.JdbcConnectionProfile;
import com.dl2.jdbc.JdbcConnectionTester;
import com.dl2.jdbc.JdbcDialect;
import com.dl2.jdbc.JdbcUrlBuilder;
import com.dl2.jdbc.legacy.DataLoaderProcessConfigGenerator;
import com.dl2.jdbc.legacy.LegacyDatabaseReader;
import com.dl2.jdbc.legacy.SalesforceAuthMode;
import com.dl2.jdbc.legacy.SalesforceCredentials;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Executes the existing Data Loader databaseRead batch path with a JDBC SELECT
 * as the source. The child process is DataLoaderRunner, so the original
 * mapping, upsert, batching, status and error behavior are preserved.
 */
public final class DatabaseToSalesforceCommand {
    private static final DateTimeFormatter RUN_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private DatabaseToSalesforceCommand() {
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

        Path workDir = options.workDir != null ? options.workDir : defaultWorkDir();
        Path statusDir = workDir.resolve("status");
        Path tmpDir = workDir.resolve("tmp");
        try {
            Files.createDirectories(statusDir);
            Files.createDirectories(tmpDir);
        } catch (IOException e) {
            System.err.println("Unable to create work directory: " + e.getMessage());
            return 2;
        }

        String dbPassword = System.getenv().getOrDefault(options.passwordEnv, "");
        String dbUrl = options.url != null ? options.url
                : JdbcUrlBuilder.build(options.dialect, options.host, options.port,
                        options.database, options.schema, options.warehouse,
                        options.role, options.account);
        JdbcConnectionProfile profile = new JdbcConnectionProfile(
                options.dialect.id(),
                options.driver != null ? options.driver : options.dialect.driverClass(),
                dbUrl, options.dbUser, dbPassword.toCharArray());

        Path databaseConf = null;
        try {
            JdbcConnectionTester.TestResult test = new JdbcConnectionTester().test(profile);
            if (!test.success()) {
                System.err.println("Database connection failed: " + test.message());
                return 3;
            }
            System.out.println("Database connection successful: " + test.productName()
                    + " " + test.productVersion() + " (" + test.elapsedMillis() + " ms)");

            List<String> columns;
            try (LegacyDatabaseReader source = LegacyDatabaseReader.open(
                    profile, options.query, workDir.resolve("metadata"), options.batchSize)) {
                columns = source.columns();
            }

            String sfdcUsername;
            String encryptedPassword = null;
            Path encryptionKeyFile = null;
            if (options.authMode == SalesforceAuthMode.OAUTH) {
                sfdcUsername = options.sfdcUsername;
                if (sfdcUsername == null || sfdcUsername.isBlank()) {
                    sfdcUsername = System.getenv(SalesforceCredentials.DEFAULT_USERNAME_ENV);
                }
                if (sfdcUsername == null || sfdcUsername.isBlank()) {
                    System.err.println("Salesforce username is required for OAuth "
                            + "(argument or " + SalesforceCredentials.DEFAULT_USERNAME_ENV + ")");
                    return 2;
                }
                System.out.println("Salesforce auth: oauth (Data Loader browser PKCE)");
            } else {
                SalesforceCredentials.Encrypted sfdc = SalesforceCredentials.fromEnvironment(
                        options.sfdcUsername, options.sfdcPasswordEnv, options.sfdcKeyFile,
                        options.sfdcSecurityTokenEnv);
                sfdcUsername = sfdc.username();
                encryptedPassword = sfdc.encryptedPassword();
                encryptionKeyFile = sfdc.keyFile();
                System.out.println("Salesforce auth: password");
            }

            DataLoaderProcessConfigGenerator.FilesResult configs =
                    DataLoaderProcessConfigGenerator.write(workDir, profile, options.query, columns,
                            new DataLoaderProcessConfigGenerator.Target(
                                    options.entity, options.operation, sfdcUsername,
                                    encryptedPassword, encryptionKeyFile,
                                    options.externalIdField, options.mappingFile,
                                    options.sfdcEndpoint, statusDir, options.authMode,
                                    options.oauthTimeoutSeconds));
            databaseConf = configs.databaseConf();
            System.out.println("Data Loader config directory: " + workDir.toAbsolutePath());
            System.out.println("Status directory: " + statusDir.toAbsolutePath());

            if (options.prepareOnly) {
                System.out.println("Prepare-only requested; Data Loader was not launched.");
                return 0;
            }

            ProcessBuilder builder = new ProcessBuilder(command(workDir, tmpDir));
            builder.environment().put("JAVA_HOME", System.getProperty("java.home"));
            builder.environment().put("TMP", tmpDir.toString());
            builder.environment().put("TEMP", tmpDir.toString());
            builder.inheritIO();
            System.out.println("Launching existing Data Loader databaseRead process...");
            Process process = builder.start();
            int exit = process.waitFor();
            System.out.println("Data Loader exit code: " + exit);
            System.out.println("Success/error files are in: " + statusDir.toAbsolutePath());
            return exit;
        } catch (Exception e) {
            System.err.println("Data Loader migration failed: " + e.getMessage());
            return 4;
        } finally {
            // The generated database-conf.xml contains the DB password in
            // plaintext. Remove it after the child exits, regardless of result.
            if (databaseConf != null) {
                try {
                    Files.deleteIfExists(databaseConf);
                } catch (IOException ignored) {
                    System.err.println("Warning: could not delete temporary database config "
                            + databaseConf);
                }
            }
        }
    }

    private static List<String> command(Path configDir, Path tmpDir) {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name", "").toLowerCase().contains("win")
                        ? "java.exe" : "java").toString());
        command.add("-Djava.io.tmpdir=" + tmpDir);
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add("com.salesforce.dataloader.process.DataLoaderRunner");
        command.add("salesforce.config.dir=" + configDir.toAbsolutePath());
        command.add("process.name=dl2DbToSalesforce");
        command.add("run.mode=batch");
        return command;
    }

    private static Path defaultWorkDir() {
        String localAppData = System.getenv("LOCALAPPDATA");
        Path root = localAppData == null || localAppData.isBlank()
                ? Path.of(System.getProperty("user.home"), "AppData", "Local")
                : Path.of(localAppData);
        return root.resolve("DL2").resolve("DataLoader").resolve("runs")
                .resolve("db-to-sf-" + LocalDateTime.now().format(RUN_STAMP)
                        + "-" + UUID.randomUUID().toString().substring(0, 8));
    }

    private static void printUsage() {
        System.out.println("""
                DL2 databaseRead -> Salesforce Data Loader execution
                Usage: DatabaseToSalesforceCommand --dialect <postgresql|sqlserver|snowflake|mysql>
                       --host <host> --database <db> --db-user <user> --query <SELECT>
                       --entity <SObject> --sfdc-username <user> [options]
                  --operation <insert|update|upsert>   default: upsert
                  --auth <password|oauth>              default: password
                  --oauth-timeout-seconds <n>          default: 300 (oauth mode)
                  --external-id-field <field>         required for upsert in practice
                  --mapping-file <file.sdl>           Data Loader mapping file
                  --sfdc-endpoint <url>               default: https://login.salesforce.com
                  --sfdc-password-env <name>          default: DL2_SFDC_PASSWORD
                  --sfdc-security-token-env <name>    default: DL2_SFDC_SECURITY_TOKEN (optional)
                  --sfdc-key-file <path>              default: %USERPROFILE%/.dataloader/dataLoader.key
                  --db-password-env <name>            default: DL2_DB_PASSWORD
                  --work-dir <dir>                    config/status/temp output
                  --batch-size <n>                    default: 200
                  --prepare-only                      generate configs, do not launch
                  --help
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
        private String dbUser;
        private String passwordEnv = "DL2_DB_PASSWORD";
        private String query;
        private String entity;
        private String operation = "upsert";
        private SalesforceAuthMode authMode = SalesforceAuthMode.PASSWORD;
        private int oauthTimeoutSeconds = 300;
        private String externalIdField;
        private String mappingFile;
        private String sfdcUsername;
        private String sfdcPasswordEnv = SalesforceCredentials.DEFAULT_PASSWORD_ENV;
        private String sfdcSecurityTokenEnv = SalesforceCredentials.DEFAULT_SECURITY_TOKEN_ENV;
        private String sfdcKeyFile;
        private String sfdcEndpoint = "https://login.salesforce.com";
        private Path workDir;
        private int batchSize = 200;
        private boolean prepareOnly;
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
                if ("--prepare-only".equals(name)) {
                    options.prepareOnly = true;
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
                    case "--db-user" -> options.dbUser = value;
                    case "--db-password-env" -> options.passwordEnv = value;
                    case "--query" -> options.query = value;
                    case "--entity" -> options.entity = value;
                    case "--operation" -> options.operation = value;
                    case "--auth" -> options.authMode = SalesforceAuthMode.parse(value);
                    case "--oauth-timeout-seconds" -> options.oauthTimeoutSeconds = Integer.parseInt(value);
                    case "--external-id-field" -> options.externalIdField = value;
                    case "--mapping-file" -> options.mappingFile = value;
                    case "--sfdc-username" -> options.sfdcUsername = value;
                    case "--sfdc-password-env" -> options.sfdcPasswordEnv = value;
                    case "--sfdc-security-token-env" -> options.sfdcSecurityTokenEnv = value;
                    case "--sfdc-key-file" -> options.sfdcKeyFile = value;
                    case "--sfdc-endpoint" -> options.sfdcEndpoint = value;
                    case "--work-dir" -> options.workDir = Path.of(value);
                    case "--batch-size" -> options.batchSize = Integer.parseInt(value);
                    default -> throw new IllegalArgumentException("Unknown option: " + name);
                }
            }
            if (!options.help) {
                require(options.dbUser, "--db-user");
                require(options.query, "--query");
                require(options.entity, "--entity");
                require(options.sfdcUsername, "--sfdc-username");
                if (options.url == null) {
                    require(options.host, "--host");
                    require(options.database, "--database");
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
