package com.appointment.booking.dto;

import jakarta.validation.constraints.NotBlank;

/** login — имя пользователя или email. */
public record LoginRequest(
        @NotBlank(message = "Enter your username or email") String login,
        @NotBlank(message = "Enter a password") String password
) {
}
