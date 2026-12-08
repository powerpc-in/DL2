package com.dl2.jdbc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JdbcConnectionProfileTest {
    @Test
    void redactsPasswordInToString() {
        JdbcConnectionProfile profile = JdbcConnectionProfile.postgres(
                "jdbc:postgresql://localhost/db", "dl2", "secret".toCharArray());
        assertTrue(profile.toString().contains("[REDACTED]"));
        assertFalse(profile.toString().contains("secret"));
    }

    @Test
    void connectionFailureIsReportedClearly() {
        JdbcConnectionProfile profile = new JdbcConnectionProfile(
                "bad", "not.a.Driver", "jdbc:postgresql://127.0.0.1:1/nope", "x",
                new char[0]);
        JdbcConnectionTester.TestResult result = new JdbcConnectionTester().test(profile);
        assertFalse(result.success());
        assertTrue(result.message().contains("driver"));
    }
}
