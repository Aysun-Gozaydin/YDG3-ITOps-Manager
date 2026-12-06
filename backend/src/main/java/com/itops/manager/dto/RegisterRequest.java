package com.itops.manager.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** POST /api/v1/auth/register. Çalışan e-posta ile eşleştirilir (employees.email). */
public record RegisterRequest(
        @NotBlank(message = "E-posta zorunludur") @Email(message = "Geçerli bir e-posta girin") String email,
        @NotBlank(message = "Parola zorunludur") String password) {
}
