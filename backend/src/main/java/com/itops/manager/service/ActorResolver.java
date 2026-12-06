package com.itops.manager.service;

import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.UserRepository;
import com.itops.manager.security.AuthenticatedUser;
import org.springframework.stereotype.Component;

/**
 * Oturumdaki kullanıcının çalışan id'si. Tablolardaki aktör alanları (assigned_by_id, updated_by_id,
 * changed_by_id, created_by_id) çalışan id'si tutar. Normalde JWT filtresi AuthenticatedUser.employeeId'yi
 * doldurur; dolu değilse (eski token yolu / birim testi) DB'den okunur.
 */
@Component
public class ActorResolver {

    private final UserRepository userRepository;

    public ActorResolver(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Integer employeeId(AuthenticatedUser caller) {
        if (caller.employeeId() != null) {
            return caller.employeeId();
        }
        return userRepository.findEmployeeIdByUserId(caller.userId())
                .orElseThrow(() -> ApiException.forbidden("Kullanıcının bağlı çalışan kaydı yok"));
    }
}
