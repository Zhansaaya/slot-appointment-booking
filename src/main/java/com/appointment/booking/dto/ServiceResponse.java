package com.appointment.booking.dto;

import java.math.BigDecimal;

public record ServiceResponse(Long id, String name, String description, String category,
                              Integer durationMinutes, BigDecimal price, boolean active) {
}
