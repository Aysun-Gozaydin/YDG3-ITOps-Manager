package com.itops.manager.dto;

import jakarta.validation.constraints.Size;

/**
 * PUT /api/v1/auth/me: kullanıcının KENDI bilgisini güncellemesi. Yalnızca telefon;
 * ad/soyad/unvan kurumsal kayıttır ve ADMIN tarafından değiştirilir. Boş değer telefonu siler.
 */
public record ProfileUpdateRequest(
        @Size(max = 30, message = "Telefon en fazla 30 karakter") String phone) {
}
