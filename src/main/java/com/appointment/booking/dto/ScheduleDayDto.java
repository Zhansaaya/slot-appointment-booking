package com.appointment.booking.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalTime;

/** Один рабочий день мастера. Перерыв необязателен (оба поля null). */
public record ScheduleDayDto(
        @NotNull(message = "Choose a day of the week") DayOfWeek dayOfWeek,
        @NotNull(message = "Enter the start time") @JsonFormat(pattern = "HH:mm") LocalTime workStart,
        @NotNull(message = "Enter the end time") @JsonFormat(pattern = "HH:mm") LocalTime workEnd,
        @JsonFormat(pattern = "HH:mm") LocalTime breakStart,
        @JsonFormat(pattern = "HH:mm") LocalTime breakEnd
) {
}
