package com.dl2.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class MigrationModuleTest {
    @Test
    void milestoneOneDoesNotImplementMigrationFeatures() {
        assertEquals("foundation-only", MigrationModule.status());
        assertFalse(MigrationModule.migrationFeaturesImplemented());
    }
}
