package com.itops.manager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * PUT /api/v1/employees/{id} (yalnızca ADMIN). E-posta alanı BILEREK YOKTUR: e-posta giriş adıdır,
 * bu modülde değiştirilemez. Govdede "email" gönderilirse yok sayılır. Aktiflik ayrı endpoint'tedir.
 */
public record EmployeeUpdateRequest(
        @NotNull(message = "Departman zorunludur") Integer departmentId,
        @NotBlank(message = "Ad zorunludur") @Size(max = 100, message = "Ad en fazla 100 karakter") String firstName,
        @NotBlank(message = "Soyad zorunludur") @Size(max = 100, message = "Soyad en fazla 100 karakter") String lastName,
        @Size(max = 30, message = "Telefon en fazla 30 karakter") String phone,
        @Size(max = 100, message = "Unvan en fazla 100 karakter") String jobTitle,
        @NotNull(message = "İşe giriş tarihi zorunludur") LocalDate hireDate) {
}
