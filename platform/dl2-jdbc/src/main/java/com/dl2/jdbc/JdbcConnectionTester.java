package com.dl2.jdbc;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Small connection test built on JDBC. This is intentionally not a pool or a
 * connection manager; the existing Data Loader BasicDataSource is used for
 * actual DAO reads.
 */
public final class JdbcConnectionTester {
    public record TestResult(boolean success, String message, String productName,
                             String productVersion, long elapsedMillis) {
    }

    public TestResult test(JdbcConnectionProfile profile) {
        long start = System.nanoTime();
        try {
            Class.forName(profile.driverClass());
            DriverManager.setLoginTimeout(10);
            try (Connection connection = DriverManager.getConnection(
                    profile.jdbcUrl(), profile.username(), new String(profile.passwordCopy()))) {
                if (!connection.isValid(5)) {
                    return result(false, "JDBC connection is not valid", null, null, start);
                }
                DatabaseMetaData meta = connection.getMetaData();
                return result(true, "Connection successful", meta.getDatabaseProductName(),
                        meta.getDatabaseProductVersion(), start);
            }
        } catch (ClassNotFoundException e) {
            return result(false, "JDBC driver not found: " + profile.driverClass(),
                    null, null, start);
        } catch (SQLException e) {
            return result(false, sqlMessage(e), null, null, start);
        } catch (RuntimeException e) {
            return result(false, e.getClass().getSimpleName() + ": " + e.getMessage(),
                    null, null, start);
        }
    }

    private static TestResult result(boolean success, String message, String product,
                                     String version, long startNanos) {
        long elapsed = (System.nanoTime() - startNanos) / 1_000_000L;
        return new TestResult(success, message, product, version, elapsed);
    }

    static String sqlMessage(SQLException e) {
        StringBuilder message = new StringBuilder();
        message.append(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        if (e.getSQLState() != null) {
            message.append(" [SQLState=").append(e.getSQLState()).append(']');
        }
        if (e.getErrorCode() != 0) {
            message.append(" [errorCode=").append(e.getErrorCode()).append(']');
        }
        return message.toString();
    }
}
