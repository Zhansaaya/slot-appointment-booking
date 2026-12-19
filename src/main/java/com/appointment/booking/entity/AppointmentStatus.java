package com.appointment.booking.entity;

/**
 * Статус записи. Перенос не меняет статус (запись остаётся CONFIRMED, меняется время).
 * "Посещённая" запись = CONFIRMED, у которой время уже прошло: отдельный статус не нужен.
 */
public enum AppointmentStatus {
    CONFIRMED,
    CANCELLED
}
