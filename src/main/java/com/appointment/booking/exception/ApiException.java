package com.appointment.booking.exception;

import org.springframework.http.HttpStatus;

/**
 * Базовое исключение бизнес-логики. Каждый наследник знает свой HTTP-статус,
 * а GlobalExceptionHandler превращает его в JSON-ответ.
 * RuntimeException (unchecked): не нужно писать throws в каждом методе,
 * и Spring откатывает @Transactional-транзакцию при таком исключении.
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;

    protected ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
