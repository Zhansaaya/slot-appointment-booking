package com.appointment.booking.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalTime;

/** Занятый интервал дня (без данных о клиенте) — для визуальной шкалы дня. */
public record TimeRange(@JsonFormat(pattern = "HH:mm") LocalTime start, @JsonFormat(pattern = "HH:mm") LocalTime end) {
}
