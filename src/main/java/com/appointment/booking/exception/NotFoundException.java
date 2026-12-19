package com.appointment.booking.exception;

import org.springframework.http.HttpStatus;

/** 404 — объект не найден. */
public class NotFoundException extends ApiException {

    public NotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, message);
    }
}
