package com.itops.manager.service;

import com.itops.manager.dto.HealthResponse;
import com.itops.manager.repository.AssetCategoryRepository;
import com.itops.manager.repository.DepartmentRepository;
import com.itops.manager.repository.EmployeeRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Veritabanı bağlantısını ve JPA eşlemesini kontrol eder. YALNIZCA OKUR.
 * Hata yakalanmaz: bağlantı sorunu varsa istisna yukarı çıkar ve gizlenmez.
 */
@Service
public class HealthService {

    private final JdbcTemplate jdbcTemplate;
    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;
    private final AssetCategoryRepository assetCategoryRepository;

    public HealthService(JdbcTemplate jdbcTemplate,
                         DepartmentRepository departmentRepository,
                         EmployeeRepository employeeRepository,
                         AssetCategoryRepository assetCategoryRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.departmentRepository = departmentRepository;
        this.employeeRepository = employeeRepository;
        this.assetCategoryRepository = assetCategoryRepository;
    }

    @Transactional(readOnly = true)
    public HealthResponse check() {
        String database = jdbcTemplate.queryForObject("SELECT current_database()", String.class);
        String version = jdbcTemplate.queryForObject("SHOW server_version", String.class);
        jdbcTemplate.queryForObject("SELECT department_id FROM departments WHERE name = 'Muhasebe'", Integer.class);
        return new HealthResponse(
                "UP",
                database,
                version,
                departmentRepository.count(),
                employeeRepository.count(),
                assetCategoryRepository.count());
    }
}
