package com.dl2.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class JdbcModuleTest {
    @Test
    void exposesMultiDatabaseSelectSource() {
        assertEquals("multi-database-select-source", JdbcModule.status());
        assertEquals(4, JdbcModule.PLANNED_DIALECTS.size());
        assertFalse(JdbcModule.PLANNED_DIALECTS.contains("h2"));
    }
}
