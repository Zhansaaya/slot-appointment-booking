package com.appointment.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Полная замена недельного расписания мастера. Дни, которых нет в списке, — выходные. */
public record ScheduleUpdateRequest(
        @NotNull @Size(max = 7, message = "A week has at most 7 days") List<@Valid ScheduleDayDto> days
) {
}
