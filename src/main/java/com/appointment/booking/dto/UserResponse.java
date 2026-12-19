package com.appointment.booking.dto;

import com.appointment.booking.entity.Role;

import java.time.LocalDateTime;

/** Пользователь для ответа API. Пароля здесь нет намеренно. */
public record UserResponse(Long id, String username, String email, String fullName, String phone,
                           Role role, boolean enabled, LocalDateTime createdAt) {
}
