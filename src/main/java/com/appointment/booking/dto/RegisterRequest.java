package com.appointment.booking.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Тело запроса POST /api/auth/register.
 * record = неизменяемый класс: конструктор, геттеры, equals/hashCode/toString пишет компилятор.
 * Аннотации Bean Validation проверяются, когда в контроллере стоит @Valid.
 */
public record RegisterRequest(
        @NotBlank(message = "Enter a username")
        @Size(min = 3, max = 50, message = "Username: 3 to 50 characters")
        @Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "Username: Latin letters, digits, dot, _ and - only")
        String username,

        @NotBlank(message = "Enter your email")
        @Email(message = "Invalid email")
        @Size(max = 120)
        String email,

        @NotBlank(message = "Enter a password")
        @Size(min = 8, max = 72, message = "Password: 8 to 72 characters")
        String password,

        @Size(max = 120, message = "Name: max 120 characters")
        String fullName,

        @Pattern(regexp = "^$|^[+0-9 ()-]{6,30}$", message = "Invalid phone number")
        String phone
) {
}
