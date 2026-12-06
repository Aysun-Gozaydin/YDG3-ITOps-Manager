package com.itops.manager.dto;

import jakarta.validation.constraints.NotBlank;

/** POST /api/v1/auth/login. Giriş adı çalışanın e-postasıdır (employees.email). */
public record LoginRequest(
        @NotBlank(message = "E-posta zorunludur") String email,
        @NotBlank(message = "Parola zorunludur") String password) {
}
