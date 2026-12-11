package com.dl2.jdbc.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dl2.jdbc.JdbcConnectionProfile;
import com.salesforce.dataloader.config.AppConfig;
import com.salesforce.dataloader.dao.database.DatabaseWriter;
import com.salesforce.dataloader.exception.DataAccessObjectException;
import com.salesforce.dataloader.model.Row;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Opt-in PostgreSQL writer test. It uses the generated upstream DatabaseConfig
 * and the existing DatabaseWriter, not a new JDBC writer.
 */
class PostgresWriteIntegrationTest {
    @TempDir
    Path tempDir;

    @Test
    void writesAndRollsBackThroughExistingDatabaseWriter() throws Exception {
        String url = System.getenv("DL2_PG_URL");
        String user = System.getenv("DL2_PG_USER");
        Assumptions.assumeTrue(url != null && !url.isBlank(), "DL2_PG_URL not set");
        Assumptions.assumeTrue(user != null && !user.isBlank(), "DL2_PG_USER not set");
        String schema = System.getenv().getOrDefault("DL2_PG_SCHEMA", "public");
        JdbcConnectionProfile profile = new JdbcConnectionProfile(
                "postgresql", "org.postgresql.Driver", url, user,
                System.getenv().getOrDefault("DL2_PG_PASSWORD", "").toCharArray());
        String table = "dl2_r5_writer_test";

        Class.forName(profile.driverClass());
        try (Connection connection = DriverManager.getConnection(url, user,
                new String(profile.passwordCopy()));
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS " + schema + "." + table);
            statement.execute("CREATE TABLE " + schema + "." + table
                    + " (ID VARCHAR(18) PRIMARY KEY, NAME VARCHAR(80),"
                    + " TEST_AMOUNT NUMERIC(16,2), TEST_ACTIVE VARCHAR(5))");
        }

        try {
            Path databaseConf = DatabaseWriteConfGenerator.write(tempDir, profile, schema, table,
                    List.of("ID", "NAME", "TEST_AMOUNT", "TEST_ACTIVE"),
                    Map.of("ID", "java.lang.String", "NAME", "java.lang.String",
                            "TEST_AMOUNT", "java.math.BigDecimal",
                            "TEST_ACTIVE", "java.lang.String"),
                    DatabaseWriteConfGenerator.WriteMode.INSERT, "ID");

            AppConfig appConfig = AppConfig.getInstance(Map.of(
                    AppConfig.CLI_OPTION_CONFIG_DIR_PROP, tempDir.toAbsolutePath().toString(),
                    AppConfig.CLI_OPTION_RUN_MODE, AppConfig.RUN_MODE_BATCH_VAL,
                    "config.properties.readonly", "true",
                    "dataAccess.name", "dl2Target"));

            DatabaseWriter writer = new DatabaseWriter(appConfig);
            writer.open();
            Row row = new Row();
            row.put("ID", "R5PG000000000001");
            row.put("NAME", "PostgreSQL writer");
            row.put("TEST_AMOUNT", new java.math.BigDecimal("123.45"));
            row.put("TEST_ACTIVE", "true");
            assertTrue(writer.writeRowList(List.of(row)));
            writer.close();

            assertEquals(1, count(url, user, new String(profile.passwordCopy()), schema, table));

            DatabaseWriter duplicate = new DatabaseWriter(appConfig);
            duplicate.open();
            Row duplicateRow = new Row();
            duplicateRow.put("ID", "R5PG000000000001");
            duplicateRow.put("NAME", "Duplicate");
            duplicateRow.put("TEST_AMOUNT", new java.math.BigDecimal("1.00"));
            duplicateRow.put("TEST_ACTIVE", "false");
            assertThrows(DataAccessObjectException.class,
                    () -> duplicate.writeRowList(List.of(duplicateRow)));
            duplicate.close();

            assertEquals(1, count(url, user, new String(profile.passwordCopy()), schema, table));
            FilesDelete.deleteQuietly(databaseConf);
        } finally {
            try (Connection connection = DriverManager.getConnection(url, user,
                    new String(profile.passwordCopy()));
                 Statement statement = connection.createStatement()) {
                statement.execute("DROP TABLE IF EXISTS " + schema + "." + table);
            }
        }
    }

    private static int count(String url, String user, String password, String schema, String table)
            throws Exception {
        try (Connection connection = DriverManager.getConnection(url, user, password);
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM " + schema + "." + table)) {
            result.next();
            return result.getInt(1);
        }
    }

    private static final class FilesDelete {
        private static void deleteQuietly(Path path) {
            try {
                java.nio.file.Files.deleteIfExists(path);
            } catch (java.io.IOException ignored) {
                // best effort
            }
        }
    }
}
