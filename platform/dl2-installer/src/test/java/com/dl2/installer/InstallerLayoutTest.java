package com.dl2.installer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class InstallerLayoutTest {
    @Test
    void machineWidePathsUseDl2Naming() {
        assertEquals("C:\\Program Files\\DL2\\DataLoader", InstallerLayout.INSTALL_ROOT.toString());
        assertEquals("C:\\ProgramData\\DL2\\DataLoader\\Shared",
                InstallerLayout.SHARED_ROOT.toString());
        assertTrue(InstallerLayout.START_MENU_ROOT.toString().contains("DL2 Data Migration"));
        assertEquals("prototype", InstallerLayout.status());
    }
}
