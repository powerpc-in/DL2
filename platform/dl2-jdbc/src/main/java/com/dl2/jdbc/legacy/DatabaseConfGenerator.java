package com.dl2.jdbc.legacy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Generates the upstream Data Loader database-conf.xml shape instead of
 * introducing a parallel DAO implementation.
 */
public final class DatabaseConfGenerator {
    private DatabaseConfGenerator() {
    }

    public static String generate(JdbcConnectionProfileView profile, String sql,
                                  List<String> columns) {
        if (columns == null || columns.isEmpty()) {
            throw new IllegalArgumentException("At least one selected column is required");
        }
        StringBuilder xml = new StringBuilder(1024);
        xml.append("<!DOCTYPE beans PUBLIC \"-//SPRING//DTD BEAN 2.0//EN\" ")
                .append("\"http://www.springframework.org/dtd/spring-beans-2.0.dtd\">\n")
                .append("<beans>\n")
                .append("  <bean id=\"dl2DataSource\" class=\"org.apache.commons.dbcp2.BasicDataSource\" ")
                .append("destroy-method=\"close\" scope=\"prototype\">\n")
                .append("    <property name=\"driverClassName\" value=\"")
                .append(escape(profile.driverClass())).append("\"/>\n")
                .append("    <property name=\"url\" value=\"")
                .append(escape(profile.jdbcUrl())).append("\"/>\n")
                .append("    <property name=\"username\" value=\"")
                .append(escape(profile.username())).append("\"/>\n")
                .append("    <property name=\"password\" value=\"")
                .append(escape(profile.password())).append("\"/>\n")
                .append("  </bean>\n")
                .append("  <bean id=\"dl2SourceSql\" class=\"com.salesforce.dataloader.dao.database.SqlConfig\" ")
                .append("scope=\"singleton\">\n")
                .append("    <property name=\"sqlString\"><value>")
                .append(escape(sql)).append("</value></property>\n")
                .append("    <property name=\"columnNames\"><list>\n");
        for (String column : columns) {
            xml.append("      <value>").append(escape(column)).append("</value>\n");
        }
        xml.append("    </list></property>\n")
                .append("  </bean>\n")
                .append("  <bean id=\"dl2Source\" class=\"com.salesforce.dataloader.dao.database.DatabaseConfig\" ")
                .append("scope=\"singleton\">\n")
                .append("    <property name=\"sqlConfig\" ref=\"dl2SourceSql\"/>\n")
                .append("    <property name=\"dataSource\" ref=\"dl2DataSource\"/>\n")
                .append("  </bean>\n")
                .append("</beans>\n");
        return xml.toString();
    }

    public static Path write(Path configDir, JdbcConnectionProfileView profile,
                             String sql, List<String> columns) throws Exception {
        Files.createDirectories(configDir);
        Path file = configDir.resolve("database-conf.xml");
        Files.writeString(file, generate(profile, sql, columns), StandardCharsets.UTF_8);
        Path config = configDir.resolve("config.properties");
        if (!Files.exists(config)) {
            Files.writeString(config, "config.properties.readonly=true\n", StandardCharsets.UTF_8);
        }
        return file;
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    /**
     * Read-only view used by the generator so the password cannot be logged by
     * a caller accidentally.
     */
    public record JdbcConnectionProfileView(String driverClass, String jdbcUrl,
                                            String username, String password) {
    }

    public static JdbcConnectionProfileView view(com.dl2.jdbc.JdbcConnectionProfile profile) {
        return new JdbcConnectionProfileView(profile.driverClass(), profile.jdbcUrl(),
                profile.username(), new String(profile.passwordCopy()));
    }

    public static void requireReadOnlyQuery(String sql) {
        String stripped = sql == null ? "" : sql.stripLeading();
        String lower = stripped.toLowerCase(java.util.Locale.ROOT);
        if (!(lower.startsWith("select") || lower.startsWith("with"))) {
            throw new IllegalArgumentException("Only SELECT/WITH queries are allowed");
        }
        String withoutTrailing = stripped.stripTrailing();
        if (withoutTrailing.endsWith(";")) {
            withoutTrailing = withoutTrailing.substring(0, withoutTrailing.length() - 1);
        }
        if (withoutTrailing.contains(";")) {
            throw new IllegalArgumentException("Multiple SQL statements are not allowed");
        }
    }
}
