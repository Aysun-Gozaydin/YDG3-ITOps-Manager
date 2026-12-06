package com.itops.manager.security;

import com.itops.manager.TestSecrets;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final Instant T0 = Instant.parse("2026-11-15T10:00:00Z");
    private final String secret = TestSecrets.randomJwtSecret();

    private JwtService service(Instant now) {
        return new JwtService(secret, Duration.ofMinutes(30), Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void secretShorterThan32BytesIsRejectedAtStartup() {
        assertThatThrownBy(() -> new JwtService("31-bytes-secret-xxxxxxxxxxxxxxx", Duration.ofMinutes(30), Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("en az 32 bayt")
                .hasMessageNotContaining("31-bytes-secret");   // secret mesaja yazılmaz
    }

    @Test
    void nonPositiveExpirationIsRejected() {
        assertThatThrownBy(() -> new JwtService(secret, Duration.ZERO, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void tokenRoundTripReturnsUserId() {
        JwtService jwt = service(T0);
        assertThat(jwt.parseUserId(jwt.generateToken(42))).contains(42);
        assertThat(jwt.getExpirationSeconds()).isEqualTo(1800);
    }

    @Test
    void expiredTokenIsRejected() {
        String token = service(T0).generateToken(42);
        assertThat(service(T0.plus(Duration.ofMinutes(29))).parseUserId(token)).contains(42);
        assertThat(service(T0.plus(Duration.ofMinutes(31))).parseUserId(token)).isEmpty();
    }

    @Test
    void tamperedOrForeignTokenIsRejected() {
        JwtService jwt = service(T0);
        String token = jwt.generateToken(42);
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("AA") ? "BB" : "AA");
        assertThat(jwt.parseUserId(tampered)).isEmpty();

        JwtService other = new JwtService(TestSecrets.randomJwtSecret(), Duration.ofMinutes(30),
                Clock.fixed(T0, ZoneOffset.UTC));
        assertThat(jwt.parseUserId(other.generateToken(42))).isEmpty();
        assertThat(jwt.parseUserId("not-a-jwt")).isEmpty();
    }
}
