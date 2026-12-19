package com.appointment.booking.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalTime;

/** Слот времени. available=false -> reason: BOOKED, BREAK, PAST. */
public record SlotResponse(@JsonFormat(pattern = "HH:mm") LocalTime start,
                           @JsonFormat(pattern = "HH:mm") LocalTime end,
                           boolean available,
                           String reason) {
}
