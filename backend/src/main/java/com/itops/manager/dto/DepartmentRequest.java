package com.itops.manager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * POST / PUT /api/v1/departments (yalnızca ADMIN). Uzunluklar departments kolonlarıyla aynıdır.
 * Aktiflik burada değişmez; PATCH /api/v1/departments/{id}/status kullanılır.
 */
public record DepartmentRequest(
        @NotBlank(message = "Departman adı zorunludur") @Size(max = 100, message = "Departman adı en fazla 100 karakter") String name,
        @Size(max = 255, message = "Açıklama en fazla 255 karakter") String description) {
}
