package com.appointment.booking.dto;

import com.appointment.booking.entity.Role;
import jakarta.validation.constraints.NotNull;

public record RoleUpdateRequest(@NotNull(message = "Choose a role") Role role) {
}
