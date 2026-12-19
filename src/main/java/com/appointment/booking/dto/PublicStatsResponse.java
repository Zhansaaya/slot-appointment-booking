package com.appointment.booking.dto;

/** Показатели для главной страницы — считаются из базы, не выдуманы. */
public record PublicStatsResponse(long masters, long services, long clients, long visits) {
}
