package com.dl2.jdbc.legacy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.sql.Types;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads the target table metadata and derives SqlConfig parameter types. */
public final class DatabaseTargetTable {
    private DatabaseTargetTable() {
    }

    public static Map<String, String> describe(com.dl2.jdbc.JdbcConnectionProfile profile,
                                               String schema, String table,
                                               List<String> expectedColumns) throws Exception {
        DataLoaderMapping.validateIdentifier(schema, "target schema");
        DataLoaderMapping.validateIdentifier(table, "target table");
        Class.forName(profile.driverClass());
        String qualified = schema + "." + table;
        Map<String, String> byLabel = new LinkedHashMap<>();
        try (Connection connection = DriverManager.getConnection(profile.jdbcUrl(),
                profile.username(), new String(profile.passwordCopy()));
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT * FROM " + qualified + " WHERE 1=0")) {
            ResultSetMetaData meta = result.getMetaData();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                byLabel.put(meta.getColumnLabel(i), javaType(meta.getColumnType(i)));
            }
        }
        Map<String, String> types = new LinkedHashMap<>();
        for (String expected : expectedColumns) {
            String type = byLabel.get(expected);
            if (type == null) {
                for (Map.Entry<String, String> entry : byLabel.entrySet()) {
                    if (entry.getKey().equalsIgnoreCase(expected)) {
                        type = entry.getValue();
                        break;
                    }
                }
            }
            if (type == null) {
                throw new IllegalArgumentException("Target column not found: " + expected
                        + " (available: " + byLabel.keySet() + ")");
            }
            types.put(expected, type);
        }
        return types;
    }

    private static String javaType(int sqlType) {
        return switch (sqlType) {
            case Types.DECIMAL, Types.NUMERIC -> "java.math.BigDecimal";
            case Types.INTEGER, Types.SMALLINT, Types.TINYINT, Types.BIT, Types.BOOLEAN ->
                    "java.lang.Integer";
            case Types.BIGINT -> "java.lang.Long";
            case Types.FLOAT, Types.REAL, Types.DOUBLE -> "java.lang.Double";
            case Types.DATE -> "java.sql.Date";
            case Types.TIME -> "java.sql.Time";
            case Types.TIMESTAMP -> "java.sql.Timestamp";
            default -> "java.lang.String";
        };
    }
}
