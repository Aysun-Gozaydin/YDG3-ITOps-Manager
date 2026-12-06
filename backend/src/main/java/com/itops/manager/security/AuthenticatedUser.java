package com.itops.manager.security;

import com.itops.manager.entity.UserRole;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * Kimligi doğrulanmış kullanıcı (Spring Security UserDetails). AppUserDetailsService her istekte
 * veritabanından okuyarak oluşturur; tokendaki eski bilgiye güvenilmez.
 * Controller'larda @AuthenticationPrincipal AuthenticatedUser ile alınır.
 *
 * Parola hash'i bilerek TASINMAZ (getPassword() null): giriş kontrolü AuthService'te yapılır,
 * principal yalnızca kimlik ve yetki bilgisidir.
 *
 * employeeId: kullanıcının bağlı olduğu çalışan; tablolardaki aktör alanları (assigned_by_id,
 * updated_by_id ...) çalışan id'si tuttuğu için her istekte DB'den doldurulur.
 *
 * Yetki: must_change_password = true ise rol verilmez, yalnızca PASSWORD_CHANGE_REQUIRED verilir;
 * SecurityConfig bu durumda sadece /me, /change-password ve /logout'a izin verir.
 */
public record AuthenticatedUser(
        Integer userId,
        String email,
        UserRole role,
        boolean mustChangePassword,
        boolean enabled,
        boolean accountNonLocked,
        Integer employeeId) implements UserDetails {

    public static final String PASSWORD_CHANGE_REQUIRED = "PASSWORD_CHANGE_REQUIRED";

    /** Çalışan id'si bilinmeyen (birim testi) kullanım için. */
    public AuthenticatedUser(Integer userId, String email, UserRole role, boolean mustChangePassword,
                             boolean enabled, boolean accountNonLocked) {
        this(userId, email, role, mustChangePassword, enabled, accountNonLocked, null);
    }

    public boolean isEmployee() { return role == UserRole.EMPLOYEE; }
    public boolean isAdmin() { return role == UserRole.ADMIN; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(
                mustChangePassword ? PASSWORD_CHANGE_REQUIRED : "ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public boolean isAccountNonLocked() {
        return accountNonLocked;
    }
}
