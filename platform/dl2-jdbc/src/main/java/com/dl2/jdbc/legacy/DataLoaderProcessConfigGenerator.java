package com.dl2.jdbc.legacy;

import com.dl2.jdbc.JdbcConnectionProfile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Produces the two Spring files the existing Data Loader batch path expects:
 * database-conf.xml and process-conf.xml. The process config uses a password
 * placeholder; the operator must replace it with an encrypted Data Loader
 * password before execution.
 */
public final class DataLoaderProcessConfigGenerator {
    public record Target(String entity, String operation, String username,
                         String mappingFile, String endpoint) {
    }

    public record FilesResult(Path databaseConf, Path processConf) {
    }

    private DataLoaderProcessConfigGenerator() {
    }

    public static FilesResult write(Path dir, JdbcConnectionProfile profile, String sql,
                                    List<String> columns, Target target) throws Exception {
        Files.createDirectories(dir);
        Path databaseConf = DatabaseConfGenerator.write(dir,
                DatabaseConfGenerator.view(profile), sql, columns);
        Path processConf = dir.resolve("process-conf.xml");
        Files.writeString(processConf, generate(target), StandardCharsets.UTF_8);
        return new FilesResult(databaseConf, processConf);
    }

    static String generate(Target target) {
        require(target.entity(), "entity");
        require(target.operation(), "operation");
        require(target.username(), "username");
        String endpoint = target.endpoint() == null || target.endpoint().isBlank()
                ? "https://login.salesforce.com" : target.endpoint();
        String mapping = target.mappingFile() == null ? "" : target.mappingFile();
        StringBuilder xml = new StringBuilder(1024);
        xml.append("<!DOCTYPE beans PUBLIC \"-//SPRING//DTD BEAN 2.0//EN\" ")
                .append("\"http://www.springframework.org/dtd/spring-beans-2.0.dtd\">\n")
                .append("<beans>\n")
                .append("  <bean id=\"dl2DbToSalesforce\" class=\"")
                .append("com.salesforce.dataloader.process.ProcessRunner\" scope=\"prototype\">\n")
                .append("    <property name=\"name\" value=\"dl2DbToSalesforce\"/>\n")
                .append("    <property name=\"configOverrideMap\"><map>\n")
                .append("      <entry key=\"process.operation\" value=\"")
                .append(escape(target.operation())).append("\"/>\n")
                .append("      <entry key=\"sfdc.entity\" value=\"")
                .append(escape(target.entity())).append("\"/>\n")
                .append("      <entry key=\"sfdc.username\" value=\"")
                .append(escape(target.username())).append("\"/>\n")
                .append("      <!-- Replace with the encrypted password from Data Loader's encrypt utility. -->\n")
                .append("      <entry key=\"sfdc.password\" value=\"__DL2_SFDC_ENCRYPTED_PASSWORD__\"/>\n")
                .append("      <entry key=\"sfdc.endpoint\" value=\"")
                .append(escape(endpoint)).append("\"/>\n")
                .append("      <entry key=\"dataAccess.type\" value=\"databaseRead\"/>\n")
                .append("      <entry key=\"dataAccess.name\" value=\"dl2Source\"/>\n");
        if (!mapping.isBlank()) {
            xml.append("      <entry key=\"process.mappingFile\" value=\"")
                    .append(escape(mapping)).append("\"/>\n");
        }
        xml.append("    </map></property>\n")
                .append("  </bean>\n")
                .append("</beans>\n");
        return xml.toString();
    }

    private static void require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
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
}
