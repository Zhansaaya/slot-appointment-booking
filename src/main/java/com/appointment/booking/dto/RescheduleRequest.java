package com.appointment.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

/** Тело PATCH /api/appointments/{id}/reschedule: новая дата и время у того же мастера. */
public record RescheduleRequest(
        @NotNull(message = "Choose a new date") LocalDate date,
        @NotNull(message = "Choose a new time") LocalTime startTime
) {
}
