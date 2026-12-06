package com.itops.manager;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Spring Boot uygulamasının başlangıç sınıfı (zamanlanmış görevler config/SchedulingConfig.java içinde açılır). */
@SpringBootApplication
public class ItOpsManagerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ItOpsManagerApplication.class, args);
    }
}
