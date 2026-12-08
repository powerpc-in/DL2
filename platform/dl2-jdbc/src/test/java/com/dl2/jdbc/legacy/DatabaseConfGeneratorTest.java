package com.dl2.jdbc.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class DatabaseConfGeneratorTest {
    @Test
    void generatesUpstreamDatabaseConfigAndEscapesValues() {
        DatabaseConfGenerator.JdbcConnectionProfileView profile =
                new DatabaseConfGenerator.JdbcConnectionProfileView(
                        "org.postgresql.Driver",
                        "jdbc:postgresql://localhost/db?a=1&b=2",
                        "dl2",
                        "p<&\"'");
        String xml = DatabaseConfGenerator.generate(profile,
                "select id, name from accounts where name = 'A&B'",
                List.of("id", "name"));

        assertTrue(xml.contains("org.postgresql.Driver"));
        assertTrue(xml.contains("jdbc:postgresql://localhost/db?a=1&amp;b=2"));
        assertTrue(xml.contains("p&lt;&amp;&quot;&apos;"));
        assertTrue(xml.contains("A&amp;B"));
        assertTrue(xml.contains("<value>id</value>"));
        assertTrue(xml.contains("com.salesforce.dataloader.dao.database.DatabaseConfig"));
    }

    @Test
    void onlyAcceptsSingleReadOnlyQuery() {
        assertEquals("ok", run("select 1"));
        assertEquals("ok", run("WITH x AS (select 1) select * from x"));
        assertThrows(IllegalArgumentException.class, () -> run("delete from accounts"));
        assertThrows(IllegalArgumentException.class, () -> run("select 1; select 2"));
    }

    private String run(String sql) {
        DatabaseConfGenerator.requireReadOnlyQuery(sql);
        return "ok";
    }
}
