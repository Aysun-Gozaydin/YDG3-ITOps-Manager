package com.itops.manager.dto;

/**
 * GET /api/health cevabı. Entity değil DTO döner (CLAUDE.md: Entity API'de doğrudan dönmez).
 */
public record HealthResponse(
        String status,
        String database,
        String serverVersion,
        long departmentCount,
        long employeeCount,
        long assetCategoryCount) {
}
