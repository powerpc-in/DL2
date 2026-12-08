package com.dl2.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JdbcDialectTest {
    @Test
    void parsesFriendlyNames() {
        assertEquals(JdbcDialect.POSTGRESQL, JdbcDialect.parse("postgres"));
        assertEquals(JdbcDialect.SQL_SERVER, JdbcDialect.parse("sql-server"));
        assertEquals(JdbcDialect.SNOWFLAKE, JdbcDialect.parse("snowflake"));
        assertEquals(JdbcDialect.MYSQL, JdbcDialect.parse("mariadb"));
        assertThrows(IllegalArgumentException.class, () -> JdbcDialect.parse("oracle"));
    }

    @Test
    void buildsPostgresAndSqlServerUrls() {
        assertEquals("jdbc:postgresql://db.local:5432/demo",
                JdbcUrlBuilder.build(JdbcDialect.POSTGRESQL, "db.local", 0, "demo",
                        null, null, null, null));
        assertTrue(JdbcUrlBuilder.build(JdbcDialect.SQL_SERVER, "sql.local", 0, "demo",
                        null, null, null, null)
                .contains("jdbc:sqlserver://sql.local:1433;databaseName=demo"));
    }

    @Test
    void buildsSnowflakeContextAndMysqlUrl() {
        String snowflake = JdbcUrlBuilder.build(JdbcDialect.SNOWFLAKE, null, 0,
                "ANALYTICS", "PUBLIC", "WH_XS", "ROLE_XS", "acct-1");
        assertTrue(snowflake.startsWith("jdbc:snowflake://acct-1.snowflakecomputing.com/"));
        assertTrue(snowflake.contains("db=ANALYTICS"));
        assertTrue(snowflake.contains("schema=PUBLIC"));
        assertTrue(snowflake.contains("warehouse=WH_XS"));
        assertTrue(snowflake.contains("role=ROLE_XS"));

        assertTrue(JdbcUrlBuilder.build(JdbcDialect.MYSQL, "mysql.local", 3307, "demo",
                        null, null, null, null)
                .startsWith("jdbc:mariadb://mysql.local:3307/demo"));
    }

    @Test
    void driversAreOnTheClasspath() {
        for (JdbcDialect dialect : JdbcDialect.values()) {
            try {
                Class.forName(dialect.driverClass());
            } catch (ClassNotFoundException e) {
                throw new AssertionError("Missing driver " + dialect.driverClass(), e);
            }
        }
    }
}
