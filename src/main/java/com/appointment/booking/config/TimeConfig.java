package com.appointment.booking.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Часы приложения в часовом поясе салона.
 * Все проверки "сейчас/прошлое" берут время из этого Clock, а не из LocalDateTime.now():
 * 1) сервер может стоять в другом поясе (например, UTC) — расписание при этом не сдвинется;
 * 2) в тестах можно подставить Clock.fixed(...) и получить предсказуемое "сейчас".
 */
@Configuration
public class TimeConfig {

    @Bean
    public Clock clock(@Value("${app.timezone}") String timezone) {
        return Clock.system(ZoneId.of(timezone));
    }
}
