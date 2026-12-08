package com.dl2.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ProductInfoTest {
    @Test
    void exposesDl2Identity() {
        assertEquals("DL2", ProductInfo.PRODUCT_NAME);
        assertEquals("67.0.0", ProductInfo.SALESFORCE_BASELINE);
        assertEquals("6cc5719ff4bbe9d240ec5de0ae6c21b3d2ac422a",
                ProductInfo.SALESFORCE_BASELINE_COMMIT);
    }

    @Test
    void rejectsForeignProductName() {
        assertThrows(IllegalArgumentException.class,
                () -> ProductInfo.requireProductName("NotDL2"));
    }
}
