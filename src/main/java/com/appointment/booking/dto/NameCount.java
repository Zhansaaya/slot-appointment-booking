package com.appointment.booking.dto;

/** Пара "название — количество" для статистики (популярные услуги и т.п.). */
public record NameCount(String name, long count) {
}
