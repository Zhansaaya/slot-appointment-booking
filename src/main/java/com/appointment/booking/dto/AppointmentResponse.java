package com.appointment.booking.dto;

import com.appointment.booking.entity.AppointmentStatus;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Запись для ответа API.
 * upcoming = подтверждена и ещё не началась; visited = подтверждена и уже прошла.
 */
public record AppointmentResponse(
        Long id,
        String bookingCode,
        Long masterId, String masterName, String masterPhotoUrl, String masterSpecialization,
        Long serviceId, String serviceName, String serviceCategory, int durationMinutes,
        Long userId, String username, String userEmail,
        LocalDate date,
        @JsonFormat(pattern = "HH:mm") LocalTime startTime,
        @JsonFormat(pattern = "HH:mm") LocalTime endTime,
        BigDecimal price,
        AppointmentStatus status,
        boolean upcoming,
        boolean visited,
        LocalDateTime createdAt
) {
}
