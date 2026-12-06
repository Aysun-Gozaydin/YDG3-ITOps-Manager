package com.itops.manager.dto;

import com.itops.manager.entity.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * POST /api/v1/users (yalnızca ADMIN). Mevcut bir çalışana hesap açar.
 * Hesap ACTIVE başlar, onaylayan = oluşturan Admin, ilk girişte parola değişimi zorunludur.
 */
public record UserCreateRequest(
        @NotNull(message = "Çalışan zorunludur") Integer employeeId,
        @NotNull(message = "Rol zorunludur") UserRole role,
        @NotBlank(message = "Geçici parola zorunludur") String temporaryPassword) {
}
