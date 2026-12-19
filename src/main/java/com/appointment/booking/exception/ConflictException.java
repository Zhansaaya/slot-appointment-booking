package com.appointment.booking.exception;

import org.springframework.http.HttpStatus;

/** 409 — конфликт с текущим состоянием (время занято, запись уже отменена, email занят). */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
