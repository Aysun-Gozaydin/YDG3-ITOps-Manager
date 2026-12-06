package com.itops.manager.security;

import com.itops.manager.entity.AccountStatus;
import com.itops.manager.entity.User;
import com.itops.manager.repository.UserRepository;
import com.itops.manager.service.EmailNormalizer;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Spring Security'nin UserDetailsService'i: kullanıcıyı veritabanından okuyup AuthenticatedUser'a çevirir.
 *
 * - enabled          = account_status ACTIVE ve bağlı çalışan aktif (pasif / onay bekleyen giremez)
 * - accountNonLocked = locked_until geçmişte veya boş
 *
 * Giriş adı employees.email'dir (şemada username kolonu yok). JWT filtresi tokendaki user_id ile
 * loadUserById'yi kullanır; e-posta değişse bile token aynı kullanıcıyı gösterir.
 */
@Service
public class AppUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final Clock clock;

    public AppUserDetailsService(UserRepository userRepository, Clock clock) {
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public AuthenticatedUser loadUserByUsername(String email) {
        return userRepository.findByEmailWithEmployee(EmailNormalizer.normalize(email))
                .map(this::toPrincipal)
                .orElseThrow(() -> new UsernameNotFoundException("Kullanıcı bulunamadı"));
    }

    @Transactional(readOnly = true)
    public Optional<AuthenticatedUser> loadUserById(Integer userId) {
        return userRepository.findByIdWithEmployee(userId).map(this::toPrincipal);
    }

    private AuthenticatedUser toPrincipal(User user) {
        boolean enabled = user.getAccountStatus() == AccountStatus.ACTIVE && user.getEmployee().isActive();
        boolean nonLocked = !user.isLockedAt(OffsetDateTime.now(clock));
        return new AuthenticatedUser(user.getUserId(), user.getEmployee().getEmail(), user.getRole(),
                user.isMustChangePassword(), enabled, nonLocked, user.getEmployee().getEmployeeId());
    }
}
