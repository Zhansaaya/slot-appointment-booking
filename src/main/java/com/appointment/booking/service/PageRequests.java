package com.appointment.booking.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Map;

/**
 * Безопасная сборка Pageable из параметров запроса.
 * Поле сортировки берётся только из белого списка: иначе клиент мог бы передать
 * несуществующее поле и получить 500 вместо понятного поведения.
 */
public final class PageRequests {

    private static final int MAX_SIZE = 100;

    private PageRequests() {
    }

    /**
     * @param allowed ключ — имя, которое присылает клиент; значение — путь к полю Entity
     */
    public static Pageable of(int page, int size, String sort, String direction,
                              Map<String, String> allowed, String defaultProperty) {
        String property = allowed.getOrDefault(sort == null ? "" : sort, defaultProperty);
        Sort.Direction dir = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        int safeSize = Math.max(1, Math.min(size, MAX_SIZE));
        return PageRequest.of(Math.max(page, 0), safeSize, Sort.by(dir, property).and(Sort.by("id")));
    }

    /** "  Анна " -> "%анна%" для поиска LIKE без учёта регистра; пустая строка -> null. */
    public static String likePattern(String query) {
        if (query == null || query.isBlank()) {
            return null;
        }
        String escaped = query.trim().toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
