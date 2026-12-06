package com.itops.manager.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * "Authorization: Bearer <token>" başlığını okur. Token geçerliyse (imza + süre) kullanıcıyı
 * AppUserDetailsService ile VERITABANINDAN yeniden yükler ve yalnızca hesap kullanılabilir durumdaysa
 * (enabled + kilitsiz) kimlik doğrulanmış sayar. Aksi halde istek kimliksiz devam eder; korumalı
 * endpoint 401 döner.
 *
 * Bilerek @Component DEGIL: Spring Boot Filter tipindeki bean'leri servlet filtresi olarak da
 * kaydeder; filtre yalnızca SecurityConfig'te güvenlik zincirine eklenir.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final AppUserDetailsService userDetailsService;

    public JwtAuthenticationFilter(JwtService jwtService, AppUserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER_PREFIX)
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            jwtService.parseUserId(token)
                    .flatMap(userDetailsService::loadUserById)
                    .filter(user -> user.isEnabled() && user.isAccountNonLocked())
                    .ifPresent(user -> SecurityContextHolder.getContext().setAuthentication(
                            new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities())));
        }
        chain.doFilter(request, response);
    }
}
