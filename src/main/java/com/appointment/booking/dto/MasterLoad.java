package com.appointment.booking.dto;

/** Загруженность мастера на ближайшие 7 дней: занятые минуты / рабочие минуты. */
public record MasterLoad(Long masterId, String name, long bookedMinutes, long workingMinutes, int percent) {
}
