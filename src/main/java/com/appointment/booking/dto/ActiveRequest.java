package com.appointment.booking.dto;

import jakarta.validation.constraints.NotNull;

/** Включить/выключить (мастера, услугу, пользователя). */
public record ActiveRequest(@NotNull(message = "Provide the active value") Boolean active) {
}
