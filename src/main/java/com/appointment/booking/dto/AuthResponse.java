package com.appointment.booking.dto;

import java.time.Instant;

/** Ответ на вход/регистрацию: JWT-токен и данные пользователя. */
public record AuthResponse(String token, String tokenType, Instant expiresAt, UserResponse user) {
}
