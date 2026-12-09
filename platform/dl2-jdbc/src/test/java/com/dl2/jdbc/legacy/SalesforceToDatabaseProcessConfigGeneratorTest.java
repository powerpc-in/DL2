package com.dl2.jdbc.legacy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class SalesforceToDatabaseProcessConfigGeneratorTest {
    @Test
    void generatesExtractToDatabaseWriteWithOAuth() {
        String xml = SalesforceToDatabaseProcessConfigGenerator.generate(
                new SalesforceToDatabaseProcessConfigGenerator.Target(
                        "DL2_Migration_Test__c",
                        "SELECT Id, Name FROM DL2_Migration_Test__c",
                        "C:\\mapping.sdl", Path.of("C:\\status"),
                        SalesforceAuthMode.OAUTH, "integration@example.com",
                        null, null, "https://login.salesforce.com", 300, 200));
        assertTrue(xml.contains("process.operation"));
        assertTrue(xml.contains("extract"));
        assertTrue(xml.contains("dataAccess.type"));
        assertTrue(xml.contains("databaseWrite"));
        assertTrue(xml.contains("dataAccess.name"));
        assertTrue(xml.contains("dl2Target"));
        assertTrue(xml.contains("sfdc.extractionSOQL"));
        assertTrue(xml.contains("process.statusOutputDirectory"));
        assertTrue(xml.contains("process.enableExtractStatusOutput"));
        assertTrue(xml.contains("DataLoaderPartnerUI/"));
        assertFalse(xml.contains("sfdc.password"));
        assertFalse(xml.contains("sfdc.oauth.accesstoken"));
    }
}
