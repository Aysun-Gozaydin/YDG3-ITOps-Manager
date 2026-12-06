package com.itops.manager.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * POST /api/v1/employees (yalnızca ADMIN). E-posta giriş adıdır; Service küçük harfe çevirir
 * (Locale.ROOT) ve bir daha DEGISTIRILEMEZ (EmployeeUpdateRequest'te e-posta alanı yoktur).
 * Çalışan aktif olarak doğar; hesap açmak ayrı istir (POST /api/v1/users).
 */
public record EmployeeCreateRequest(
        @NotNull(message = "Departman zorunludur") Integer departmentId,
        @NotBlank(message = "Ad zorunludur") @Size(max = 100, message = "Ad en fazla 100 karakter") String firstName,
        @NotBlank(message = "Soyad zorunludur") @Size(max = 100, message = "Soyad en fazla 100 karakter") String lastName,
        @NotBlank(message = "E-posta zorunludur") @Email(message = "Geçerli bir e-posta adresi girin")
        @Size(max = 255, message = "E-posta en fazla 255 karakter") String email,
        @Size(max = 30, message = "Telefon en fazla 30 karakter") String phone,
        @Size(max = 100, message = "Unvan en fazla 100 karakter") String jobTitle,
        @NotNull(message = "İşe giriş tarihi zorunludur") LocalDate hireDate) {
}
