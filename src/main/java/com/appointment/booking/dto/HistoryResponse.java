package com.appointment.booking.dto;

import com.appointment.booking.entity.HistoryAction;

import java.time.LocalDateTime;

public record HistoryResponse(HistoryAction action, LocalDateTime oldStart, LocalDateTime oldEnd,
                              LocalDateTime newStart, LocalDateTime newEnd,
                              String changedBy, String comment, LocalDateTime changedAt) {
}
