package com.appointment.booking.dto;

import java.time.LocalDate;

/**
 * Один день календаря записи.
 * available = можно записаться (рабочий день, не в прошлом, есть хотя бы один свободный слот).
 * reason — почему нельзя: DAY_OFF, PAST, FULLY_BOOKED, TOO_FAR.
 */
public record DayAvailability(LocalDate date, boolean working, boolean available, int freeSlots, String reason) {
}
