package com.appointment.booking.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * Номер брони вида SL-7F3K9Q. Без похожих символов (0/O, 1/I/L), чтобы его было легко продиктовать.
 * Уникальность гарантирует UNIQUE-ограничение в базе; сервис проверяет и повторяет генерацию.
 */
@Component
public class BookingCodeGenerator {

    private static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private final SecureRandom random = new SecureRandom();

    public String generate() {
        StringBuilder sb = new StringBuilder("SL-");
        for (int i = 0; i < 6; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
