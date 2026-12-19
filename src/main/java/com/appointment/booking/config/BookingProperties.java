package com.appointment.booking.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Настройки бронирования из application.properties (префикс app.booking).
 * app.booking.slot-step-minutes -> slotStepMinutes. Spring сам свяжет имена.
 */
@Validated
@ConfigurationProperties(prefix = "app.booking")
public record BookingProperties(
        @Min(5) @Max(120) int slotStepMinutes,
        @Min(1) @Max(365) int maxDaysAhead
) {
}
