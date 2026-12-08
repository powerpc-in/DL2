package com.dl2.salesforce;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SalesforceModuleTest {
    @Test
    void keepsClassicNamespaceProtected() {
        assertTrue(SalesforceModule.isProtectedClassicPackage(
                "com.salesforce.dataloader.client.PartnerClient"));
        assertFalse(SalesforceModule.isProtectedClassicPackage("com.dl2.salesforce"));
        assertEquals("foundation-only", SalesforceModule.status());
    }
}
