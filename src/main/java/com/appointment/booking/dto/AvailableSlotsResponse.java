package com.appointment.booking.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Ответ GET /api/appointments/available: расписание дня и все слоты (свободные и занятые). */
public record AvailableSlotsResponse(Long masterId, Long serviceId, LocalDate date, int durationMinutes,
                                     boolean working,
                                     @JsonFormat(pattern = "HH:mm") LocalTime workStart,
                                     @JsonFormat(pattern = "HH:mm") LocalTime workEnd,
                                     @JsonFormat(pattern = "HH:mm") LocalTime breakStart,
                                     @JsonFormat(pattern = "HH:mm") LocalTime breakEnd,
                                     List<SlotResponse> slots,
                                     List<TimeRange> busy) {
}
