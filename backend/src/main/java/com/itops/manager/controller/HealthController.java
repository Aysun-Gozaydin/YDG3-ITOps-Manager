package com.itops.manager.controller;

import com.itops.manager.dto.HealthResponse;
import com.itops.manager.service.HealthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sağlık kontrolü (/api/health): uygulama ve veritabanı bağlantısının çalıştığını gösterir (kimlik doğrulama gerekmez). */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping
    public HealthResponse health() {
        return healthService.check();
    }
}
