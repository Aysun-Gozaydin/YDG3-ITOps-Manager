package com.itops.manager.dto;

import com.itops.manager.entity.UserRole;
import jakarta.validation.constraints.NotNull;

/** Rol değiştirme isteği (yalnızca ADMIN): ADMIN / IT_STAFF / EMPLOYEE. */
public record UpdateRoleRequest(@NotNull(message = "Rol zorunludur") UserRole role) {
}
