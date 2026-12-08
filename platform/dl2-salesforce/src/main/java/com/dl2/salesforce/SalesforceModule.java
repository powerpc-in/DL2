package com.dl2.salesforce;

/**
 * Milestone 1 module marker. Salesforce adapters intentionally contain no
 * migration or bulk implementation in this milestone.
 */
public final class SalesforceModule {
    public static final String MODULE_NAME = "dl2-salesforce";
    public static final String CLASSIC_PACKAGE = "com.salesforce.dataloader";

    private SalesforceModule() {
    }

    public static String status() {
        return "foundation-only";
    }

    public static boolean isProtectedClassicPackage(String packageName) {
        return packageName != null && packageName.startsWith(CLASSIC_PACKAGE);
    }
}
