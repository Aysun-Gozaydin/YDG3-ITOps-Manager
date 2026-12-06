package com.itops.manager.dto;

import com.itops.manager.entity.UserRole;

/** mustChangePassword = true ise token yalnızca /me ve /change-password için çalışır. */
public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        UserRole role,
        boolean mustChangePassword) {
}
