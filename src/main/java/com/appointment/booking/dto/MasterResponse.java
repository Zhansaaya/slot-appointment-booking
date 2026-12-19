package com.appointment.booking.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Мастер для ответа API.
 * workDays — дни недели, когда мастер работает (MONDAY...), schedule — подробное расписание.
 */
public record MasterResponse(Long id, String name, String photoUrl, String specialization, String description,
                             BigDecimal rating, boolean active, List<ServiceResponse> services,
                             List<String> workDays, List<ScheduleDayDto> schedule) {
}
