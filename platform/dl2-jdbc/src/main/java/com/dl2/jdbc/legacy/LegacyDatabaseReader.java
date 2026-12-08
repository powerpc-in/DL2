package com.dl2.jdbc.legacy;

import com.dl2.jdbc.JdbcConnectionProfile;
import com.salesforce.dataloader.config.AppConfig;
import com.salesforce.dataloader.dao.database.DatabaseReader;
import com.salesforce.dataloader.model.TableRow;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reuses the upstream DatabaseReader for a JDBC SELECT by generating the
 * database-conf.xml it already expects. No upstream class is modified.
 */
public final class LegacyDatabaseReader implements AutoCloseable {
    public record QueryResult(List<String> columns, List<TableRow> rows,
                              long elapsedMillis, AppConfig appConfig) {
    }

    private final DatabaseReader reader;
    private final List<String> columns;
    private final AppConfig appConfig;
    private final java.nio.file.Path databaseConf;

    private LegacyDatabaseReader(DatabaseReader reader, List<String> columns,
                                 AppConfig appConfig, java.nio.file.Path databaseConf) {
        this.reader = reader;
        this.columns = List.copyOf(columns);
        this.appConfig = appConfig;
        this.databaseConf = databaseConf;
    }

    public static LegacyDatabaseReader open(JdbcConnectionProfile profile, String sql,
                                            java.nio.file.Path configDir, int batchSize)
            throws Exception {
        DatabaseConfGenerator.requireReadOnlyQuery(sql);
        List<String> columns = discoverColumns(profile, sql);
        java.nio.file.Path databaseConf =
                DatabaseConfGenerator.write(configDir, DatabaseConfGenerator.view(profile), sql, columns);

        AppConfig appConfig = AppConfig.getInstance(Map.of(
                AppConfig.CLI_OPTION_CONFIG_DIR_PROP, configDir.toAbsolutePath().toString(),
                AppConfig.CLI_OPTION_RUN_MODE, AppConfig.RUN_MODE_BATCH_VAL,
                "config.properties.readonly", "true",
                AppConfig.PROP_DAO_READ_BATCH_SIZE, Integer.toString(normalizeBatchSize(batchSize))));
        DatabaseReader reader = new DatabaseReader(appConfig, "dl2Source");
        try {
            reader.open();
        } catch (Exception e) {
            try {
                java.nio.file.Files.deleteIfExists(databaseConf);
            } catch (java.io.IOException ignored) {
                // Preserve the original DAO failure.
            }
            throw e;
        }
        return new LegacyDatabaseReader(reader, columns, appConfig, databaseConf);
    }

    public List<String> columns() {
        return columns;
    }

    public List<TableRow> readAll(int batchSize) throws Exception {
        int size = normalizeBatchSize(batchSize);
        List<TableRow> rows = new ArrayList<>();
        while (true) {
            List<TableRow> batch = reader.readTableRowList(size);
            if (batch == null || batch.isEmpty()) {
                break;
            }
            rows.addAll(batch);
        }
        return rows;
    }

    public QueryResult readAllWithConfig(int batchSize) throws Exception {
        long start = System.nanoTime();
        List<TableRow> rows = readAll(batchSize);
        long elapsed = (System.nanoTime() - start) / 1_000_000L;
        return new QueryResult(columns, rows, elapsed, appConfig);
    }

    @Override
    public void close() {
        reader.close();
        try {
            java.nio.file.Files.deleteIfExists(databaseConf);
        } catch (java.io.IOException e) {
            // The file is in a per-session temp directory; a failed cleanup
            // must not hide a successful read.
        }
    }

    private static int normalizeBatchSize(int batchSize) {
        if (batchSize <= 0) {
            return 200;
        }
        return Math.min(batchSize, 10_000);
    }

    private static List<String> discoverColumns(JdbcConnectionProfile profile, String sql)
            throws Exception {
        Class.forName(profile.driverClass());
        try (Connection connection = DriverManager.getConnection(profile.jdbcUrl(),
                profile.username(), new String(profile.passwordCopy()));
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setMaxRows(1);
            ResultSetMetaData meta = statement.getMetaData();
            if (meta == null) {
                try (ResultSet resultSet = statement.executeQuery()) {
                    meta = resultSet.getMetaData();
                    return readColumns(meta);
                }
            }
            return readColumns(meta);
        } catch (SQLException e) {
            throw new SQLException("Unable to describe SQL source: "
                    + JdbcConnectionTesterMessages.message(e), e);
        }
    }

    private static List<String> readColumns(ResultSetMetaData meta) throws SQLException {
        Set<String> columns = new LinkedHashSet<>();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            String label = meta.getColumnLabel(i);
            if (label == null || label.isBlank()) {
                label = meta.getColumnName(i);
            }
            if (label == null || label.isBlank()) {
                label = "column_" + i;
            }
            if (!columns.add(label)) {
                throw new SQLException("Duplicate column label '" + label
                        + "'; alias duplicate columns in the SELECT");
            }
        }
        if (columns.isEmpty()) {
            throw new SQLException("The SELECT returned no columns");
        }
        return List.copyOf(columns);
    }

    private static final class JdbcConnectionTesterMessages {
        private JdbcConnectionTesterMessages() {
        }

        static String message(SQLException e) {
            String value = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            if (e.getSQLState() != null) {
                value += " [SQLState=" + e.getSQLState() + "]";
            }
            return value;
        }
    }
}
