package com.itops.manager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * PUT /api/v1/users/{id} (yalnızca ADMIN). users tablosunda profil alanı olmadığı için bağlı
 * çalışanın (employees) profil alanlarını günceller. E-posta (giriş adı), departman ve aktiflik
 * burada DEGISMEZ; bunlar Employee modülünün işidir. Rol ve durum ayrı endpoint'lerdedir.
 * Uzunluklar employees kolonlarıyla aynıdır.
 */
public record UserUpdateRequest(
        @NotBlank(message = "Ad zorunludur") @Size(max = 100, message = "Ad en fazla 100 karakter") String firstName,
        @NotBlank(message = "Soyad zorunludur") @Size(max = 100, message = "Soyad en fazla 100 karakter") String lastName,
        @Size(max = 30, message = "Telefon en fazla 30 karakter") String phone,
        @Size(max = 100, message = "Unvan en fazla 100 karakter") String jobTitle) {
}
