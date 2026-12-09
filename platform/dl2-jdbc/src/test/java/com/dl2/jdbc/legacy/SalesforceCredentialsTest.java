package com.dl2.jdbc.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.salesforce.dataloader.security.EncryptionAesUtil;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SalesforceCredentialsTest {
    @TempDir
    Path tempDir;

    @Test
    void appendsSecurityTokenOnlyWhenProvided() {
        assertEquals("passwordTOKEN", SalesforceCredentials.appendSecurityToken(
                "password", "TOKEN"));
        assertEquals("password", SalesforceCredentials.appendSecurityToken("password", ""));
        assertEquals("password", SalesforceCredentials.appendSecurityToken("password", null));
    }

    @Test
    void encryptsWithOfficialKeyFileAndDoesNotExposePlaintext() throws Exception {
        Path keyFile = tempDir.resolve("keys").resolve("dataLoader.key");
        SalesforceCredentials.Encrypted encrypted =
                SalesforceCredentials.encrypt("integration@example.com", "test-password", keyFile);

        assertTrue(Files.exists(keyFile));
        assertFalse(encrypted.encryptedPassword().contains("test-password"));
        assertEquals("integration@example.com", encrypted.username());

        EncryptionAesUtil decrypter = new EncryptionAesUtil();
        decrypter.setCipherKeyFromFilePath(keyFile.toString());
        assertEquals("test-password", decrypter.decryptMsg(encrypted.encryptedPassword()));
    }
}
