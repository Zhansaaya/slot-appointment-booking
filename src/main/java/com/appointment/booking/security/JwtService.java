package com.appointment.booking.security;

import com.appointment.booking.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * Создание и проверка JWT.
 * JWT = header.payload.signature. Payload (subject=username, role, iat, exp) НЕ зашифрован,
 * а подписан секретом HMAC-SHA256: подделать токен без секрета нельзя, но прочитать можно —
 * поэтому в токен не кладём ничего секретного.
 */
@Service
public class JwtService {

    private final SecretKey key;
    private final long expirationMinutes;
    private final Clock clock;

    public JwtService(JwtProperties properties, Clock clock) {
        this.key = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
        this.expirationMinutes = properties.expirationMinutes();
        this.clock = clock;
    }

    public String generateToken(AppUserDetails user) {
        Instant now = clock.instant();
        return Jwts.builder()
                .subject(user.getUsername())
                .claim("uid", user.getId())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt(now)))
                .signWith(key)
                .compact();
    }

    public Instant expiresAt(Instant issuedAt) {
        return issuedAt.plusSeconds(expirationMinutes * 60);
    }

    /** Возвращает username из токена, если подпись верна и срок не истёк. */
    public Optional<String> extractValidUsername(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return Optional.ofNullable(claims.getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty(); // подпись неверна, токен истёк или испорчен
        }
    }
}
