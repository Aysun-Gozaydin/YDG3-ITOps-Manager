package com.itops.manager.service;

import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.UserRole;
import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.UserRepository;
import org.springframework.stereotype.Component;

/**
 * "Son aktif ADMIN" koruması (yalnızca Service'in zorladığı kural; DB trigger'i zorlamaz).
 * Iki yerden çağrılır: UserService (hesabı pasifleştirme / rol düşürme) ve EmployeeService
 * (çalışanı pasife alma -> fn_employees_deactivate bağlı hesabı da DISABLED yapar).
 * Aktif ADMIN satırları kilitlenir (FOR UPDATE); es zamanlı iki istekte ikincisi bekler.
 * Çağıranın açık bir transaction'i olmalıdır.
 */
@Component
public class LastAdminGuard {

    static final String MESSAGE =
            "Sistemdeki son aktif ADMIN pasifleştirilemez veya rolü düşürülemez; önce başka bir ADMIN atayın";

    private final UserRepository userRepository;

    public LastAdminGuard(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public void ensureAnotherActiveAdmin(Integer excludedUserId) {
        boolean anotherExists = userRepository
                .lockUsersByRoleAndStatus(UserRole.ADMIN, AccountStatus.ACTIVE).stream()
                .anyMatch(admin -> !admin.getUserId().equals(excludedUserId));
        if (!anotherExists) {
            throw ApiException.conflict(MESSAGE);
        }
    }
}
