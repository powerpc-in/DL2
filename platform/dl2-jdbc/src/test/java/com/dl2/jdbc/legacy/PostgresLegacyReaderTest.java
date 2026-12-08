package com.dl2.jdbc.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dl2.jdbc.JdbcConnectionProfile;
import com.dl2.jdbc.JdbcConnectionTester;
import com.salesforce.dataloader.model.TableRow;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Opt-in real PostgreSQL test. Requires DL2_PG_URL and DL2_PG_USER; the local
 * trust-auth cluster uses an empty password. This is intentionally skipped
 * when no database is configured, so it does not break offline builds.
 */
class PostgresLegacyReaderTest {
    @TempDir
    Path tempDir;

    @Test
    void readsPostgresThroughExistingDatabaseReader() throws Exception {
        String url = System.getenv("DL2_PG_URL");
        String user = System.getenv("DL2_PG_USER");
        Assumptions.assumeTrue(url != null && !url.isBlank(), "DL2_PG_URL not set");
        Assumptions.assumeTrue(user != null && !user.isBlank(), "DL2_PG_USER not set");

        JdbcConnectionProfile profile = JdbcConnectionProfile.postgres(url, user,
                System.getenv().getOrDefault("DL2_PG_PASSWORD", "").toCharArray());
        JdbcConnectionTester.TestResult connection = new JdbcConnectionTester().test(profile);
        assertTrue(connection.success(), connection.message());

        Path configDir = tempDir.resolve("dl2-config");
        try (LegacyDatabaseReader source = LegacyDatabaseReader.open(profile,
                "select id, external_id, name, annual_revenue, active from accounts order by id",
                configDir, 2)) {
            assertEquals(List.of("id", "external_id", "name", "annual_revenue", "active"),
                    source.columns());
            List<TableRow> first = source.readNextBatch(2);
            List<TableRow> second = source.readNextBatch(2);
            List<TableRow> end = source.readNextBatch(2);
            assertEquals(2, first.size());
            assertEquals(1, second.size());
            assertTrue(end.isEmpty());
            assertEquals("A-1001", first.get(0).get("external_id"));
            assertEquals("Acme Industrial", first.get(0).get("name"));
            assertNotNull(first.get(0).get("annual_revenue"));
            assertNotNull(source.appConfig());
        }
    }
}
