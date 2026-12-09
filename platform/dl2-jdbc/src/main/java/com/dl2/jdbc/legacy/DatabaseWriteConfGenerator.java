package com.dl2.jdbc.legacy;

import com.dl2.jdbc.JdbcConnectionProfile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Generates upstream-compatible database-conf.xml for DatabaseWriter. */
public final class DatabaseWriteConfGenerator {
    public enum WriteMode {
        INSERT,
        UPDATE;

        public static WriteMode parse(String value) {
            return "update".equalsIgnoreCase(value) ? UPDATE : INSERT;
        }
    }

    private DatabaseWriteConfGenerator() {
    }

    public static Path write(Path dir, JdbcConnectionProfile profile, String schema,
                             String table, List<String> columns, Map<String, String> columnTypes,
                             WriteMode mode, String keyColumn) throws Exception {
        DataLoaderMapping.validateIdentifier(schema, "target schema");
        DataLoaderMapping.validateIdentifier(table, "target table");
        if (columns.isEmpty()) {
            throw new IllegalArgumentException("At least one target column is required");
        }
        if (mode == WriteMode.UPDATE) {
            DataLoaderMapping.validateIdentifier(keyColumn, "key column");
            if (!columns.contains(keyColumn)) {
                throw new IllegalArgumentException("Key column is not in mapping: " + keyColumn);
            }
        }
        String qualified = schema + "." + table;
        String sql = mode == WriteMode.INSERT
                ? insertSql(qualified, columns)
                : updateSql(qualified, columns, keyColumn);
        StringBuilder xml = new StringBuilder(2048);
        xml.append("<!DOCTYPE beans PUBLIC \"-//SPRING//DTD BEAN 2.0//EN\" ")
                .append("\"http://www.springframework.org/dtd/spring-beans-2.0.dtd\">\n")
                .append("<beans>\n")
                .append("  <bean id=\"dl2TargetDataSource\" class=\"org.apache.commons.dbcp2.BasicDataSource\" ")
                .append("destroy-method=\"close\" scope=\"prototype\">\n")
                .append("    <property name=\"driverClassName\" value=\"")
                .append(escape(profile.driverClass())).append("\"/>\n")
                .append("    <property name=\"url\" value=\"")
                .append(escape(profile.jdbcUrl())).append("\"/>\n")
                .append("    <property name=\"username\" value=\"")
                .append(escape(profile.username())).append("\"/>\n")
                .append("    <property name=\"password\" value=\"")
                .append(escape(new String(profile.passwordCopy()))).append("\"/>\n")
                .append("  </bean>\n")
                .append("  <bean id=\"dl2Target\" class=\"com.salesforce.dataloader.dao.database.DatabaseConfig\" ")
                .append("scope=\"singleton\">\n")
                .append("    <property name=\"sqlConfig\" ref=\"dl2TargetSql\"/>\n")
                .append("    <property name=\"dataSource\" ref=\"dl2TargetDataSource\"/>\n")
                .append("  </bean>\n")
                .append("  <bean id=\"dl2TargetSql\" class=\"com.salesforce.dataloader.dao.database.SqlConfig\" ")
                .append("scope=\"singleton\">\n")
                .append("    <property name=\"sqlString\"><value><![CDATA[")
                .append(sql)
                .append("]]></value></property>\n")
                .append("    <property name=\"sqlParams\"><map>\n");
        for (String column : columns) {
            xml.append("      <entry key=\"").append(escape(column)).append("\" value=\"")
                    .append(escape(columnTypes.get(column))).append("\"/>\n");
        }
        xml.append("    </map></property>\n")
                .append("  </bean>\n")
                .append("</beans>\n");
        Files.createDirectories(dir);
        Path conf = dir.resolve("database-conf.xml");
        Files.writeString(conf, xml.toString(), StandardCharsets.UTF_8);
        return conf;
    }

    private static String insertSql(String table, List<String> columns) {
        return "INSERT INTO " + table + " (" + String.join(", ", columns) + ") VALUES ("
                + String.join(", ", columns.stream().map(c -> "@" + c + "@").toList()) + ")";
    }

    private static String updateSql(String table, List<String> columns, String keyColumn) {
        String set = String.join(", ", columns.stream()
                .filter(c -> !c.equals(keyColumn))
                .map(c -> c + " = @" + c + "@")
                .toList());
        return "UPDATE " + table + " SET " + set + " WHERE " + keyColumn + " = @" + keyColumn + "@";
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
