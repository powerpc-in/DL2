package com.dl2.jdbc.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dl2.jdbc.JdbcConnectionProfile;
import com.dl2.jdbc.JdbcConnectionTester;
import com.dl2.jdbc.JdbcDialect;
import com.salesforce.dataloader.model.TableRow;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Opt-in real MySQL-compatible test using MariaDB Connector/J. Requires
 * DL2_MYSQL_URL and DL2_MYSQL_USER.
 */
class MysqlLegacyReaderTest {
    @TempDir
    Path tempDir;

    @Test
    void readsMysqlCompatibleDatabaseThroughExistingDatabaseReader() throws Exception {
        String url = System.getenv("DL2_MYSQL_URL");
        String user = System.getenv("DL2_MYSQL_USER");
        Assumptions.assumeTrue(url != null && !url.isBlank(), "DL2_MYSQL_URL not set");
        Assumptions.assumeTrue(user != null && !user.isBlank(), "DL2_MYSQL_USER not set");

        JdbcConnectionProfile profile = new JdbcConnectionProfile(
                JdbcDialect.MYSQL.id(), JdbcDialect.MYSQL.driverClass(), url, user,
                System.getenv().getOrDefault("DL2_MYSQL_PASSWORD", "").toCharArray());
        JdbcConnectionTester.TestResult connection = new JdbcConnectionTester().test(profile);
        assertTrue(connection.success(), connection.message());

        try (LegacyDatabaseReader source = LegacyDatabaseReader.open(profile,
                "select id, external_id, name, annual_revenue, active from accounts order by id",
                tempDir.resolve("mysql-config"), 2)) {
            List<TableRow> first = source.readNextBatch(2);
            List<TableRow> second = source.readNextBatch(2);
            assertEquals(2, first.size());
            assertEquals(1, second.size());
            assertEquals("A-2001", first.get(0).get("external_id"));
            assertEquals("Delta Foods", first.get(0).get("name"));
            assertNotNull(first.get(0).get("annual_revenue"));
            assertTrue(source.readNextBatch(2).isEmpty());
        }
    }
}
