package com.appointment.booking.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.Set;

/** Создание/изменение мастера (только ADMIN). */
public record MasterRequest(
        @NotBlank(message = "Enter a name") @Size(max = 100) String name,
        @Size(max = 500) @Pattern(regexp = "^$|^(https?://|/).*", message = "Ссылка на фото должна начинаться с http(s):// или /")
        String photoUrl,
        @NotBlank(message = "Enter a specialty") @Size(max = 120) String specialization,
        @Size(max = 1000) String description,
        @DecimalMin(value = "0.0") @DecimalMax(value = "5.0") @Digits(integer = 1, fraction = 1) BigDecimal rating,
        Boolean active,
        @NotNull(message = "Choose at least one service") @Size(min = 1, message = "Choose at least one service")
        Set<@NotNull Long> serviceIds
) {
}
