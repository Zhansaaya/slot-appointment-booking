package com.appointment.booking.exception;

import org.springframework.http.HttpStatus;

/** 403 — доступ к чужому ресурсу. */
public class ForbiddenException extends ApiException {

    public ForbiddenException(String message) {
        super(HttpStatus.FORBIDDEN, message);
    }
}
