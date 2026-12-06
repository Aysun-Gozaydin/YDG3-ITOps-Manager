package com.itops.manager.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Zamanlanmış işler (günlük bildirim üretimi). app.scheduling.enabled=false ile kapatılabilir
 * (test profilinde kapalı: testler gerçek zamanlayıcıya bağlı olmasın).
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
