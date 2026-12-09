package com.dl2.jdbc.legacy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class DataLoaderProcessConfigGeneratorTest {
    @Test
    void generatesPasswordModeConfig() {
        String xml = DataLoaderProcessConfigGenerator.generate(
                new DataLoaderProcessConfigGenerator.Target(
                        "Account", "upsert", "integration@example.com",
                        "ENCRYPTED_TEST_VALUE", Path.of("C:\\keys\\dataLoader.key"),
                        "External_Id__c", "C:\\maps\\account.sdl",
                        "https://test.salesforce.com", Path.of("C:\\status"),
                        SalesforceAuthMode.PASSWORD, 300));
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
        assertTrue(xml.contains("process.statusOutputDirectory"));
        assertTrue(xml.contains("account.sdl"));
        assertFalse(xml.contains("__DL2_SFDC_ENCRYPTED_PASSWORD__"));
    }

    @Test
    void generatesOAuthModeWithoutPasswordOrAesKey() {
        String xml = DataLoaderProcessConfigGenerator.generate(
                new DataLoaderProcessConfigGenerator.Target(
                        "DL2_Migration_Test__c", "upsert", "integration@example.com",
                        null, null, "External_ID__c", "C:\\maps\\r3.sdl",
                        "https://login.salesforce.com", Path.of("C:\\status"),
                        SalesforceAuthMode.OAUTH, 240));
        assertTrue(xml.contains("sfdc.oauth.environment"));
        assertTrue(xml.contains("Production"));
        assertTrue(xml.contains("sfdc.oauth.Production.partner.clientid"));
        assertTrue(xml.contains("DataLoaderPartnerUI/"));
        assertTrue(xml.contains("sfdc.oauth.timeout.seconds"));
        assertTrue(xml.contains("240"));
        assertFalse(xml.contains("sfdc.password"));
        assertFalse(xml.contains("process.encryptionKeyFile"));
        assertFalse(xml.contains("sfdc.oauth.accesstoken"));
        assertFalse(xml.contains("sfdc.oauth.refreshtoken"));
    }
}
