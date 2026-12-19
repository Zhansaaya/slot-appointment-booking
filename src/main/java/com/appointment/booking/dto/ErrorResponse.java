package com.appointment.booking.dto;

import java.time.Instant;
import java.util.Map;

/** Единый формат ошибки API. fieldErrors заполняется при ошибках валидации (400). */
public record ErrorResponse(Instant timestamp, int status, String error, String message, String path,
                            Map<String, String> fieldErrors) {
}
