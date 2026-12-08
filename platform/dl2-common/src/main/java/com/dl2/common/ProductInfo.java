package com.dl2.common;

import java.util.Objects;

/**
 * Stable DL2 product identity. New DL2 code uses this class instead of
 * hard-coded product names.
 */
public final class ProductInfo {
    public static final String PRODUCT_NAME = "DL2";
    public static final String PRODUCT_DESCRIPTION =
            "DL2 - Salesforce Data Loader extension and data migration platform";
    public static final String VERSION = "0.1.0-M1";
    public static final String SALESFORCE_BASELINE = "67.0.0";
    public static final String SALESFORCE_BASELINE_COMMIT =
            "6cc5719ff4bbe9d240ec5de0ae6c21b3d2ac422a";

    private ProductInfo() {
    }

    public static String requireProductName(String value) {
        Objects.requireNonNull(value, "value");
        if (!PRODUCT_NAME.equals(value)) {
            throw new IllegalArgumentException("Expected product name " + PRODUCT_NAME);
        }
        return value;
    }
}
