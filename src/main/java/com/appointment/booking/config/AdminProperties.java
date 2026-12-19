package com.appointment.booking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** app.admin.*: данные первого администратора. Пароль лучше задавать переменной ADMIN_PASSWORD. */
@ConfigurationProperties(prefix = "app.admin")
public record AdminProperties(String username, String email, String password) {
}
