package com.appointment.booking.exception;

import org.springframework.http.HttpStatus;

/** 400 — запрос нарушает бизнес-правило (прошлое, выходной, вне рабочего времени). */
public class BadRequestException extends ApiException {

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
