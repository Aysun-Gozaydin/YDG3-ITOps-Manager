package com.itops.manager.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Zaman kaynağı. Service'ler "şu an"i OffsetDateTime.now(clock) ile alır; testlerde sabit/ileri
 * sarılmış bir Clock verilerek kilit süresi ve token süresi denenebilir.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
