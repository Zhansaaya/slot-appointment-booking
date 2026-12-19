package com.appointment.booking.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** app.jwt.*: секрет подписи (HMAC-SHA256 требует минимум 32 байта) и время жизни токена. */
@Validated
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
        @Size(min = 32, message = "app.jwt.secret must be at least 32 characters long") String secret,
        @Min(5) long expirationMinutes
) {
}
