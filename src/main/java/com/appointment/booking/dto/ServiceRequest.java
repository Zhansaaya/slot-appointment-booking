package com.appointment.booking.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/** Создание/изменение услуги (только ADMIN). */
public record ServiceRequest(
        @NotBlank(message = "Enter a name") @Size(max = 100) String name,
        @Size(max = 1000) String description,
        @NotBlank(message = "Enter a category") @Size(max = 60) String category,
        @NotNull(message = "Enter a duration")
        @Min(value = 15, message = "Duration: at least 15 minutes")
        @Max(value = 480, message = "Duration: at most 480 minutes")
        Integer durationMinutes,
        @NotNull(message = "Enter a price")
        @DecimalMin(value = "0.00", message = "Price cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Price: up to 10 digits and 2 decimals")
        BigDecimal price,
        Boolean active
) {
}
