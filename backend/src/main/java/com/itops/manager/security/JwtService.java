package com.itops.manager.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * JWT üretir ve doğrular (jjwt, HMAC-SHA).
 *
 * Token yalnızca kullanıcı kimliğini (sub = user_id) ve süreyi taşır. Rol, hesap durumu ve
 * "parola değiştirmeli" bilgisi tokena güvenilerek DEGIL, her istekte veritabanından okunur
 * (JwtAuthenticationFilter). Böylece pasifleştirme veya rol değişikliği hemen etkili olur.
 *
 * Secret loglanmaz ve hata mesajlarına yazılmaz.
 */
@Component
public class JwtService {

    static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final Duration expiration;
    private final Clock clock;

    public JwtService(@Value("${app.security.jwt.secret}") String secret,
                      @Value("${app.security.jwt.expiration}") Duration expiration,
                      Clock clock) {
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET en az " + MIN_SECRET_BYTES + " bayt olmalidir (su an " + secretBytes.length + ")");
        }
        if (expiration.isZero() || expiration.isNegative()) {
            throw new IllegalStateException("JWT_EXPIRATION pozitif bir sure olmalidir (ornek: 30m)");
        }
        this.key = Keys.hmacShaKeyFor(secretBytes);   // 32-47 bayt HS256, 48-63 HS384, 64+ HS512
        this.expiration = expiration;
        this.clock = clock;
    }

    public String generateToken(Integer userId) {
        Instant now = clock.instant();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiration)))
                .signWith(key)
                .compact();
    }

    /** Imza ve süre geçerliyse user_id'yi döndürür; aksi halde boş (hata fırlatmaz). */
    public Optional<Integer> parseUserId(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return Optional.of(Integer.valueOf(claims.getSubject()));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public long getExpirationSeconds() {
        return expiration.toSeconds();
    }
}
