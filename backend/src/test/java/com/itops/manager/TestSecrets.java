package com.itops.manager;

import org.springframework.test.context.DynamicPropertyRegistry;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * Testler için rastgele JWT secret'i (her çalıştırmada yeni). Gerçek secret dosyaya yazılmaz.
 */
public final class TestSecrets {

    private TestSecrets() {
    }

    public static String randomJwtSecret() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    public static void register(DynamicPropertyRegistry registry) {
        String secret = randomJwtSecret();
        registry.add("app.security.jwt.secret", () -> secret);
    }
}
