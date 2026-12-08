package com.dl2.studio;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StudioModuleTest {
    @Test
    void studioIsFoundationOnly() {
        assertEquals("com.dl2.studio.StudioMain", StudioMain.class.getName());
        assertEquals("dl2-studio", StudioModule.MODULE_NAME);
        assertEquals("foundation-only", StudioModule.status());
    }
}
