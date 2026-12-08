package com.dl2.jdbc.legacy;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DataLoaderProcessConfigGeneratorTest {
    @Test
    void generatesExistingProcessRunnerDatabaseReadConfig() {
        String xml = DataLoaderProcessConfigGenerator.generate(
                new DataLoaderProcessConfigGenerator.Target(
                        "Account", "upsert", "integration@example.com",
                        "C:\\maps\\account.sdl", "https://test.salesforce.com"));
        assertTrue(xml.contains("com.salesforce.dataloader.process.ProcessRunner"));
        assertTrue(xml.contains("dataAccess.type"));
        assertTrue(xml.contains("databaseRead"));
        assertTrue(xml.contains("dataAccess.name"));
        assertTrue(xml.contains("dl2Source"));
        assertTrue(xml.contains("process.operation"));
        assertTrue(xml.contains("upsert"));
        assertTrue(xml.contains("__DL2_SFDC_ENCRYPTED_PASSWORD__"));
        assertTrue(xml.contains("account.sdl"));
    }
}
