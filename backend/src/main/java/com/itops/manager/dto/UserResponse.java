package com.itops.manager.dto;

import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.User;
import com.itops.manager.entity.UserRole;

import java.time.OffsetDateTime;

/**
 * Kullanıcı bilgisi. Hassas alanlar (password_hash, failed_login_attempts, locked_until,
 * password_reset_requested_at) BILEREK yoktur; IT_STAFF de bu DTO'yu görür.
 */
public record UserResponse(
        Integer userId,
        Integer employeeId,
        String email,
        String firstName,
        String lastName,
        String phone,
        String jobTitle,
        UserRole role,
        AccountStatus accountStatus,
        boolean mustChangePassword,
        OffsetDateTime lastLoginAt,
        Integer approvedById,
        OffsetDateTime approvedAt,
        OffsetDateTime createdAt) {

    /** Çağıran tarafta employee yüklenmiş olmalıdır (join fetch). */
    public static UserResponse from(User user) {
        var e = user.getEmployee();
        return new UserResponse(user.getUserId(), e.getEmployeeId(), e.getEmail(), e.getFirstName(),
                e.getLastName(), e.getPhone(), e.getJobTitle(), user.getRole(), user.getAccountStatus(), user.isMustChangePassword(),
                user.getLastLoginAt(), user.getApprovedById(), user.getApprovedAt(), user.getCreatedAt());
    }
}
