package com.appointment.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

/** Тело POST /api/appointments. Время — локальное время салона. */
public record AppointmentRequest(
        @NotNull(message = "Choose a master") Long masterId,
        @NotNull(message = "Choose a service") Long serviceId,
        @NotNull(message = "Choose a date") LocalDate date,
        @NotNull(message = "Choose a time") LocalTime startTime
) {
}
