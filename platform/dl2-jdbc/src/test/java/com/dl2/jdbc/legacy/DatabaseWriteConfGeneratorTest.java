package com.dl2.jdbc.legacy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dl2.jdbc.JdbcConnectionProfile;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseWriteConfGeneratorTest {
    @TempDir
    Path tempDir;

    @Test
    void generatesInsertDatabaseWriterConfig() throws Exception {
        JdbcConnectionProfile profile = new JdbcConnectionProfile(
                "mysql", "org.mariadb.jdbc.Driver",
                "jdbc:mariadb://localhost:3306/demo", "dl2", "secret".toCharArray());
        Path conf = DatabaseWriteConfGenerator.write(tempDir, profile, "demo",
                "dl2_extract", List.of("ID", "NAME", "AMOUNT"),
                Map.of("ID", "java.lang.String", "NAME", "java.lang.String",
                        "AMOUNT", "java.math.BigDecimal"),
                DatabaseWriteConfGenerator.WriteMode.INSERT, "ID");
        String xml = java.nio.file.Files.readString(conf);
        assertTrue(xml.contains("com.salesforce.dataloader.dao.database.DatabaseConfig"));
        assertTrue(xml.contains("com.salesforce.dataloader.dao.database.SqlConfig"));
        assertTrue(xml.contains("INSERT INTO demo.dl2_extract"));
        assertTrue(xml.contains("@ID@"));
        assertTrue(xml.contains("@AMOUNT@"));
        assertFalse(xml.contains("UPDATE demo.dl2_extract"));
    }

    @Test
    void generatesUpdateDatabaseWriterConfig() throws Exception {
        JdbcConnectionProfile profile = new JdbcConnectionProfile(
                "mysql", "org.mariadb.jdbc.Driver",
                "jdbc:mariadb://localhost:3306/demo", "dl2", "secret".toCharArray());
        Path conf = DatabaseWriteConfGenerator.write(tempDir, profile, "demo",
                "dl2_extract", List.of("ID", "NAME", "AMOUNT"),
                Map.of("ID", "java.lang.String", "NAME", "java.lang.String",
                        "AMOUNT", "java.math.BigDecimal"),
                DatabaseWriteConfGenerator.WriteMode.UPDATE, "ID");
        String xml = java.nio.file.Files.readString(conf);
        assertTrue(xml.contains("UPDATE demo.dl2_extract SET"));
        assertTrue(xml.contains("NAME = @NAME@"));
        assertTrue(xml.contains("AMOUNT = @AMOUNT@"));
        assertTrue(xml.contains("WHERE ID = @ID@"));
        assertFalse(xml.contains("SET ID = @ID@"));
    }
}
