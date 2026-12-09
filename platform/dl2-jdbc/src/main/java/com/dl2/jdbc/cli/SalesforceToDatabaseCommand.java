package com.dl2.jdbc.cli;

import com.dl2.jdbc.JdbcConnectionProfile;
import com.dl2.jdbc.JdbcConnectionTester;
import com.dl2.jdbc.JdbcDialect;
import com.dl2.jdbc.JdbcUrlBuilder;
import com.dl2.jdbc.legacy.DataLoaderMapping;
import com.dl2.jdbc.legacy.DatabaseTargetTable;
import com.dl2.jdbc.legacy.DatabaseWriteConfGenerator;
import com.dl2.jdbc.legacy.SalesforceAuthMode;
import com.dl2.jdbc.legacy.SalesforceCredentials;
import com.dl2.jdbc.legacy.SalesforceToDatabaseProcessConfigGenerator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Executes the existing Data Loader extract path with databaseWrite as the
 * destination. No new extraction, mapping, or JDBC writer is implemented.
 */
public final class SalesforceToDatabaseCommand {
    private static final DateTimeFormatter RUN_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private SalesforceToDatabaseCommand() {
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
        if (!"salesforce-to-db".equals(options.direction)) {
            System.err.println("Unsupported direction: " + options.direction);
            return 2;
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
                System.err.println("Target database connection failed: " + test.message());
                return 3;
            }
            System.out.println("Target database connection successful: " + test.productName()
                    + " " + test.productVersion() + " (" + test.elapsedMillis() + " ms)");

            List<DataLoaderMapping.Entry> mapping =
                    DataLoaderMapping.read(Path.of(options.mappingFile));
            List<String> targetColumns = DataLoaderMapping.targetColumns(mapping);
            String targetSchema = options.targetSchema != null ? options.targetSchema
                    : options.database;
            Map<String, String> columnTypes = DatabaseTargetTable.describe(
                    profile, targetSchema, options.targetTable, targetColumns);
            System.out.println("Target columns: " + targetColumns);

            Path databaseConfPath = DatabaseWriteConfGenerator.write(workDir, profile,
                    targetSchema, options.targetTable, targetColumns, columnTypes,
                    DatabaseWriteConfGenerator.WriteMode.parse(options.writeMode),
                    options.keyColumn);
            databaseConf = databaseConfPath;

            String sfdcUsername;
            String encryptedPassword = null;
            Path encryptionKeyFile = null;
            if (options.authMode == SalesforceAuthMode.OAUTH) {
                sfdcUsername = options.sfdcUsername;
                if (sfdcUsername == null || sfdcUsername.isBlank()) {
                    sfdcUsername = System.getenv(SalesforceCredentials.DEFAULT_USERNAME_ENV);
                }
                if (sfdcUsername == null || sfdcUsername.isBlank()) {
                    System.err.println("Salesforce username is required for OAuth");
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

            SalesforceToDatabaseProcessConfigGenerator.write(workDir,
                    new SalesforceToDatabaseProcessConfigGenerator.Target(
                            options.entity, options.soql, options.mappingFile, statusDir,
                            options.authMode, sfdcUsername, encryptedPassword, encryptionKeyFile,
                            options.sfdcEndpoint, options.oauthTimeoutSeconds, options.batchSize));

            System.out.println("Data Loader config directory: " + workDir.toAbsolutePath());
            System.out.println("Status directory: " + statusDir.toAbsolutePath());
            System.out.println("Launching existing Data Loader extract -> databaseWrite process...");
            ProcessBuilder builder = new ProcessBuilder(command(workDir, tmpDir));
            builder.environment().put("JAVA_HOME", System.getProperty("java.home"));
            builder.environment().put("TMP", tmpDir.toString());
            builder.environment().put("TEMP", tmpDir.toString());
            builder.inheritIO();
            Process process = builder.start();
            int exit = process.waitFor();
            System.out.println("Data Loader exit code: " + exit);
            System.out.println("Success/error files are in: " + statusDir.toAbsolutePath());
            return exit;
        } catch (Exception e) {
            System.err.println("Salesforce-to-database operation failed: " + e.getMessage());
            return 4;
        } finally {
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
        command.add("process.name=dl2SfToDb");
        command.add("run.mode=batch");
        return command;
    }

    private static Path defaultWorkDir() {
        String localAppData = System.getenv("LOCALAPPDATA");
        Path root = localAppData == null || localAppData.isBlank()
                ? Path.of(System.getProperty("user.home"), "AppData", "Local")
                : Path.of(localAppData);
        return root.resolve("DL2").resolve("DataLoader").resolve("runs")
                .resolve("sf-to-db-" + LocalDateTime.now().format(RUN_STAMP)
                        + "-" + UUID.randomUUID().toString().substring(0, 8));
    }

    private static void printUsage() {
        System.out.println("""
                DL2 Salesforce extract -> databaseWrite
                Usage: SalesforceToDatabaseCommand --direction salesforce-to-db
                       --dialect <postgresql|sqlserver|snowflake|mysql>
                       --host <host> --database <db> --db-user <user>
                       --target-table <table> --mapping-file <file.sdl>
                       --entity <SObject> --soql <query> --sfdc-username <user> [options]
                  --write-mode <insert|update>     default: insert
                  --key-column <column>            default: ID (update mode)
                  --target-schema <schema>         default: database
                  --batch-size <n>                 default: 200
                  --auth <password|oauth>          default: password
                  --oauth-timeout-seconds <n>      default: 300
                  --sfdc-password-env <name>       default: DL2_SFDC_PASSWORD
                  --sfdc-security-token-env <name> default: DL2_SFDC_SECURITY_TOKEN
                  --sfdc-key-file <path>
                  --sfdc-endpoint <url>            default: https://login.salesforce.com
                  --db-password-env <name>         default: DL2_DB_PASSWORD
                  --work-dir <dir>
                  --help
                """);
    }

    private static final class Options {
        private String direction = "salesforce-to-db";
        private JdbcDialect dialect = JdbcDialect.MYSQL;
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
        private String targetSchema;
        private String targetTable;
        private String mappingFile;
        private String entity;
        private String soql;
        private String writeMode = "insert";
        private String keyColumn = "Id";
        private SalesforceAuthMode authMode = SalesforceAuthMode.PASSWORD;
        private String sfdcUsername;
        private String sfdcPasswordEnv = SalesforceCredentials.DEFAULT_PASSWORD_ENV;
        private String sfdcSecurityTokenEnv = SalesforceCredentials.DEFAULT_SECURITY_TOKEN_ENV;
        private String sfdcKeyFile;
        private String sfdcEndpoint = "https://login.salesforce.com";
        private int oauthTimeoutSeconds = 300;
        private int batchSize = 200;
        private Path workDir;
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
                    case "--direction" -> options.direction = value;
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
                    case "--target-schema" -> options.targetSchema = value;
                    case "--target-table" -> options.targetTable = value;
                    case "--mapping-file" -> options.mappingFile = value;
                    case "--entity" -> options.entity = value;
                    case "--soql", "--query" -> options.soql = value;
                    case "--write-mode" -> options.writeMode = value;
                    case "--key-column" -> options.keyColumn = value;
                    case "--auth" -> options.authMode = SalesforceAuthMode.parse(value);
                    case "--sfdc-username" -> options.sfdcUsername = value;
                    case "--sfdc-password-env" -> options.sfdcPasswordEnv = value;
                    case "--sfdc-security-token-env" -> options.sfdcSecurityTokenEnv = value;
                    case "--sfdc-key-file" -> options.sfdcKeyFile = value;
                    case "--sfdc-endpoint" -> options.sfdcEndpoint = value;
                    case "--oauth-timeout-seconds" -> options.oauthTimeoutSeconds = Integer.parseInt(value);
                    case "--batch-size" -> options.batchSize = Integer.parseInt(value);
                    case "--work-dir" -> options.workDir = Path.of(value);
                    default -> throw new IllegalArgumentException("Unknown option: " + name);
                }
            }
            if (!options.help) {
                require(options.dbUser, "--db-user");
                require(options.targetTable, "--target-table");
                require(options.mappingFile, "--mapping-file");
                require(options.entity, "--entity");
                require(options.soql, "--soql");
                require(options.sfdcUsername, "--sfdc-username");
                if (options.url == null) {
                    require(options.host, "--host");
                    require(options.database, "--database");
                }
                if (!options.writeMode.equalsIgnoreCase("insert")
                        && !options.writeMode.equalsIgnoreCase("update")) {
                    throw new IllegalArgumentException("--write-mode must be insert or update");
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
