package com.dl2.jdbc.legacy;

import com.salesforce.dataloader.security.EncryptionAesUtil;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;

/**
 * Uses the official Data Loader AES key file and encryption utility. The
 * Salesforce password is read from an environment variable, encrypted, and
 * never written in plaintext to process-conf.xml.
 */
public final class SalesforceCredentials {
    public static final String DEFAULT_PASSWORD_ENV = "DL2_SFDC_PASSWORD";
    public static final String DEFAULT_USERNAME_ENV = "DL2_SFDC_USERNAME";
    public static final String DEFAULT_KEY_ENV = "DL2_SFDC_KEY_FILE";
    public static final String DEFAULT_SECURITY_TOKEN_ENV = "DL2_SFDC_SECURITY_TOKEN";

    public record Encrypted(String username, String encryptedPassword, Path keyFile) {
    }

    private SalesforceCredentials() {
    }

    public static Encrypted fromEnvironment(String usernameOverride, String passwordEnv,
                                            String keyFileOverride) throws GeneralSecurityException {
        return fromEnvironment(usernameOverride, passwordEnv, keyFileOverride,
                DEFAULT_SECURITY_TOKEN_ENV);
    }

    public static Encrypted fromEnvironment(String usernameOverride, String passwordEnv,
                                            String keyFileOverride, String securityTokenEnv)
            throws GeneralSecurityException {
        String username = usernameOverride;
        if (username == null || username.isBlank()) {
            username = System.getenv().getOrDefault(DEFAULT_USERNAME_ENV, "");
        }
        if (username.isBlank()) {
            throw new IllegalArgumentException(
                    "Salesforce username is required (argument or " + DEFAULT_USERNAME_ENV + ")");
        }

        String envName = passwordEnv == null || passwordEnv.isBlank()
                ? DEFAULT_PASSWORD_ENV : passwordEnv;
        String password = System.getenv(envName);
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException(
                    "Salesforce password is not set in environment variable " + envName);
        }
        String tokenEnv = securityTokenEnv == null || securityTokenEnv.isBlank()
                ? DEFAULT_SECURITY_TOKEN_ENV : securityTokenEnv;
        password = appendSecurityToken(password, System.getenv(tokenEnv));

        String keyPath = keyFileOverride;
        if (keyPath == null || keyPath.isBlank()) {
            keyPath = System.getenv(DEFAULT_KEY_ENV);
        }
        Path keyFile;
        if (keyPath == null || keyPath.isBlank()) {
            keyFile = Path.of(System.getProperty("user.home"), ".dataloader",
                    EncryptionAesUtil.DEFAULT_KEYFILE_NAME);
        } else {
            keyFile = Path.of(keyPath);
        }
        return encrypt(username, password, keyFile);
    }

    /**
     * Data Loader/Partner API expects the security token to be appended to the
     * password when the login IP is not trusted.
     */
    static String appendSecurityToken(String password, String securityToken) {
        if (securityToken == null || securityToken.isBlank()) {
            return password;
        }
        return password + securityToken;
    }

    static Encrypted encrypt(String username, String password, Path keyFile)
            throws GeneralSecurityException {
        keyFile = keyFile.toAbsolutePath().normalize();
        if (keyFile.getParent() != null) {
            try {
                Files.createDirectories(keyFile.getParent());
            } catch (Exception e) {
                throw new GeneralSecurityException("Unable to create key directory " + keyFile.getParent(), e);
            }
        }

        EncryptionAesUtil encrypter = new EncryptionAesUtil();
        String actualKeyFile = encrypter.createKeyFileIfNotExisting(keyFile.toString());
        String encrypted = encrypter.encryptMsg(password);
        return new Encrypted(username, encrypted, Path.of(actualKeyFile).toAbsolutePath().normalize());
    }
}
