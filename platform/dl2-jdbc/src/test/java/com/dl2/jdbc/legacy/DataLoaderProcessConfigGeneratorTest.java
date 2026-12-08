package com.dl2.jdbc.legacy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class DataLoaderProcessConfigGeneratorTest {
    @Test
    void generatesExistingProcessRunnerDatabaseReadConfig() {
        String xml = DataLoaderProcessConfigGenerator.generate(
                new DataLoaderProcessConfigGenerator.Target(
                        "Account", "upsert", "integration@example.com",
                        "ENCRYPTED_TEST_VALUE", Path.of("C:\\keys\\dataLoader.key"),
                        "External_Id__c", "C:\\maps\\account.sdl",
                        "https://test.salesforce.com", Path.of("C:\\status")));
        assertTrue(xml.contains("com.salesforce.dataloader.process.ProcessRunner"));
        assertTrue(xml.contains("dataAccess.type"));
        assertTrue(xml.contains("databaseRead"));
        assertTrue(xml.contains("dataAccess.name"));
        assertTrue(xml.contains("dl2Source"));
        assertTrue(xml.contains("process.operation"));
        assertTrue(xml.contains("upsert"));
        assertTrue(xml.contains("ENCRYPTED_TEST_VALUE"));
        assertTrue(xml.contains("sfdc.externalIdField"));
        assertTrue(xml.contains("process.encryptionKeyFile"));
        assertTrue(xml.contains("sfdc.endpoint.Sandbox"));
        assertTrue(xml.contains("sfdc.oauth.environment"));
        assertTrue(xml.contains("account.sdl"));
        assertFalse(xml.contains("__DL2_SFDC_ENCRYPTED_PASSWORD__"));
    }
}
