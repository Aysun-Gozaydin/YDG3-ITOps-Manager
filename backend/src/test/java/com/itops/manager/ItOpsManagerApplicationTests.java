package com.itops.manager;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Uygulama bağlamı açılır mi? (ddl-auto=validate: Entity'ler şemayla uyumlu mu?) Test veritabanında. */
@SpringBootTest
@ActiveProfiles("test")
class ItOpsManagerApplicationTests {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Test
    void contextLoads() {
    }
}
