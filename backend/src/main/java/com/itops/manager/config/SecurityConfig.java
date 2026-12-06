package com.itops.manager.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itops.manager.dto.ErrorResponse;
import com.itops.manager.security.AppUserDetailsService;
import com.itops.manager.security.AuthenticatedUser;
import com.itops.manager.security.JwtAuthenticationFilter;
import com.itops.manager.security.JwtService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;

/**
 * Güvenlik yapılandırması: durumsuz (stateless) JWT + endpoint bazlı rol yetkisi.
 *
 * Herkese açık: POST /api/v1/auth/login, POST /api/v1/auth/register, GET /api/health, /error.
 * Parola değiştirmesi gereken kullanıcı (PASSWORD_CHANGE_REQUIRED): yalnızca GET /api/v1/auth/me,
 *   POST /api/v1/auth/change-password, POST /api/v1/auth/logout.
 * Kullanıcı yönetimi: GET /api/v1/users/** ADMIN + IT_STAFF (salt okunur); diğer /api/v1/users/** yalnızca ADMIN.
 * Departman: GET tüm roller; diğer yalnızca ADMIN.
 * Çalışan: GET liste ADMIN + IT_STAFF; GET tek kayıt tüm roller (EMPLOYEE yalnızca kendisi); diğer yalnızca ADMIN.
 * Cihaz: GET /my ve GET tek kayıt tüm roller (EMPLOYEE yalnızca kendisine zimmetli); liste ve yazma ADMIN + IT_STAFF.
 * Cihaz konumu ekleme: yalnızca ADMIN. Kategoriler: GET tüm roller, yazma ADMIN + IT_STAFF.
 * Tedarikçi / satın alma: GET ADMIN + IT_STAFF, yazma yalnızca ADMIN.
 * Bildirim: kendi bildirimleri tüm roller; üretimi tetikleme ve denetim kayıtları yalnızca ADMIN.
 * Bakım / arıza / garanti servis: ADMIN + IT_STAFF.
 * Raporlar: /me tüm roller; /costs ve /recent-activity yalnızca ADMIN; diğer raporlar ADMIN + IT_STAFF.
 * Talep: sınıflandırma/atama/durum/is yükü ADMIN + IT_STAFF; liste/detay/açma/yorum tüm roller (Service satır kontrolü).
 * Zimmet: liste/zimmet/iade/devir ADMIN + IT_STAFF; /my, tek kayıt ve teslim onayı tüm roller (Service satır kontrolü).
 * Geri kalan her şey: rolü olan (parolasını değiştirmiş) herhangi bir kullanıcı.
 * Satır bazlı görünürlük (çalışan yalnızca kendi verisi) Service katmanında uygulanır.
 *
 * Logout durumsuzdur: sunucu tokeni iptal etmez, istemci siler. Token süresi dolana kadar
 * (varsayılan 30 dk) geçerli kalır; ancak her istekte kullanıcı DB'den okunduğu için
 * DISABLED/kilitli/pasif hesap tokeni hemen geçersiz olur.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        // Varsayılan maliyet 10 -> "$2a$10$..." üretir; ck_users_password_bcrypt ile uyumlu.
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService,
                                                   AppUserDetailsService userDetailsService,
                                                   ObjectMapper objectMapper) throws Exception {
        http
                .csrf(csrf -> csrf.disable())   // çerez/oturum yok; token başlıktan gelir
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())   // /api/v1/auth/logout kendi controller'imizda
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(response, objectMapper, HttpStatus.UNAUTHORIZED,
                                        "Kimlik doğrulaması gerekli veya token geçersiz", request.getRequestURI()))
                        .accessDeniedHandler((request, response, ex) ->
                                writeError(response, objectMapper, HttpStatus.FORBIDDEN,
                                        mustChangePassword()
                                                ? "Devam etmeden önce parolanızı değiştirmelisiniz"
                                                : "Bu işlem için yetkiniz yok",
                                        request.getRequestURI())))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/register").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers("/error").permitAll()
                        // Parolasını değiştirmesi gereken kullanıcının da erişebildiği yollar:
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/me").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/change-password", "/api/v1/auth/logout").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/users", "/api/v1/users/**").hasAnyRole("ADMIN", "IT_STAFF")
                        .requestMatchers("/api/v1/users", "/api/v1/users/**").hasRole("ADMIN")
                        // Departmanlar: okuma tüm roller, yazma yalnızca ADMIN.
                        .requestMatchers(HttpMethod.GET, "/api/v1/departments", "/api/v1/departments/*")
                                .hasAnyRole("ADMIN", "IT_STAFF", "EMPLOYEE")
                        .requestMatchers("/api/v1/departments", "/api/v1/departments/**").hasRole("ADMIN")
                        // Calisanlar: liste ADMIN + IT_STAFF; tek kayıt tüm roller (EMPLOYEE yalnızca kendisi,
                        // Service'te); yazma yalnızca ADMIN.
                        // Zimmet: kendi listesi, tek kayıt ve teslim onayı tüm roller (EMPLOYEE yalnızca kendi
                        // kaydı, AssignmentService); çalışan bazlı geçmiş tüm roller (EMPLOYEE yalnızca kendisi).
                        .requestMatchers(HttpMethod.GET, "/api/v1/assignments/my", "/api/v1/assignments/*",
                                "/api/v1/employees/*/assignments").hasAnyRole("ADMIN", "IT_STAFF", "EMPLOYEE")
                        .requestMatchers(HttpMethod.POST, "/api/v1/assignments/*/acknowledge")
                                .hasAnyRole("ADMIN", "IT_STAFF", "EMPLOYEE")
                        .requestMatchers("/api/v1/assignments", "/api/v1/assignments/**").hasAnyRole("ADMIN", "IT_STAFF")
                        // Talepler: liste/detay/oluşturma/yorum tüm roller (EMPLOYEE yalnızca kendi talebi, Service);
                        // sınıflandırma, atama, durum ve is yükü yalnızca ADMIN + IT_STAFF.
                        .requestMatchers(HttpMethod.GET, "/api/v1/tickets/workload").hasAnyRole("ADMIN", "IT_STAFF")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/tickets/**").hasAnyRole("ADMIN", "IT_STAFF")
                        // Raporlar: /me herkes; maliyet, departman maliyeti ve son işlemler yalnızca ADMIN; diğerleri ADMIN + IT_STAFF.
                        .requestMatchers(HttpMethod.GET, "/api/v1/reports/me").hasAnyRole("ADMIN", "IT_STAFF", "EMPLOYEE")
                        .requestMatchers("/api/v1/reports/costs", "/api/v1/reports/department-costs",
                                "/api/v1/reports/recent-activity").hasRole("ADMIN")
                        .requestMatchers("/api/v1/reports", "/api/v1/reports/**").hasAnyRole("ADMIN", "IT_STAFF")
                        // Bakım, arıza, garanti servis: yalnızca ADMIN + IT_STAFF.
                        .requestMatchers("/api/v1/maintenance", "/api/v1/maintenance/**", "/api/v1/faults",
                                "/api/v1/faults/**", "/api/v1/warranty-services", "/api/v1/warranty-services/**")
                                .hasAnyRole("ADMIN", "IT_STAFF")
                        // Bildirim üretimini elle tetikleme ve denetim kayıtları yalnızca ADMIN;
                        // diğer /notifications yollari tüm roller (yalnızca kendi bildirimleri).
                        .requestMatchers(HttpMethod.POST, "/api/v1/notifications/generate").hasRole("ADMIN")
                        .requestMatchers("/api/v1/audit-logs", "/api/v1/audit-logs/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/employees").hasAnyRole("ADMIN", "IT_STAFF")
                        .requestMatchers(HttpMethod.GET, "/api/v1/employees/*").hasAnyRole("ADMIN", "IT_STAFF", "EMPLOYEE")
                        .requestMatchers("/api/v1/employees", "/api/v1/employees/**").hasRole("ADMIN")
                        // Cihazlar: GET /my ve GET /{id} tüm roller (EMPLOYEE yalnızca kendisine zimmetli
                        // cihaz, Service'te); liste ve tüm yazma işlemleri ADMIN + IT_STAFF.
                        .requestMatchers(HttpMethod.GET, "/api/v1/assets/*").hasAnyRole("ADMIN", "IT_STAFF", "EMPLOYEE")
                        // Konum değiştirme YALNIZCA ADMIN (AssetService de kontrol eder).
                        .requestMatchers(HttpMethod.POST, "/api/v1/assets/*/locations").hasRole("ADMIN")
                        .requestMatchers("/api/v1/assets", "/api/v1/assets/**").hasAnyRole("ADMIN", "IT_STAFF")
                        // Kategoriler: okuma tüm roller, yazma ADMIN + IT_STAFF.
                        .requestMatchers(HttpMethod.GET, "/api/v1/asset-categories").hasAnyRole("ADMIN", "IT_STAFF", "EMPLOYEE")
                        .requestMatchers("/api/v1/asset-categories", "/api/v1/asset-categories/**").hasAnyRole("ADMIN", "IT_STAFF")
                        // Tedarikçi ve satın alma: okuma ADMIN + IT_STAFF, yazma yalnızca ADMIN.
                        .requestMatchers(HttpMethod.GET, "/api/v1/suppliers", "/api/v1/suppliers/**",
                                "/api/v1/purchases", "/api/v1/purchases/**").hasAnyRole("ADMIN", "IT_STAFF")
                        .requestMatchers("/api/v1/suppliers", "/api/v1/suppliers/**",
                                "/api/v1/purchases", "/api/v1/purchases/**").hasRole("ADMIN")
                        .anyRequest().hasAnyRole("ADMIN", "IT_STAFF", "EMPLOYEE"))
                .addFilterBefore(new JwtAuthenticationFilter(jwtService, userDetailsService),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private static boolean mustChangePassword() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof AuthenticatedUser user && user.mustChangePassword();
    }

    private static void writeError(HttpServletResponse response, ObjectMapper objectMapper,
                                   HttpStatus status, String message, String path) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(),
                ErrorResponse.of(status.value(), status.getReasonPhrase(), message, path));
    }
}
