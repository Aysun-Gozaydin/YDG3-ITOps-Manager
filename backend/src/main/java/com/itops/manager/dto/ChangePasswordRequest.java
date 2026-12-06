package com.itops.manager.dto;

import jakarta.validation.constraints.NotBlank;

/** Parola değiştirme isteği: mevcut parola + yeni parola. */
public record ChangePasswordRequest(
        @NotBlank(message = "Mevcut parola zorunludur") String currentPassword,
        @NotBlank(message = "Yeni parola zorunludur") String newPassword) {
}
