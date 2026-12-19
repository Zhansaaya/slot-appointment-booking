package com.appointment.booking.service;

import com.appointment.booking.dto.SlotResponse;
import com.appointment.booking.entity.MasterSchedule;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Чистая логика расписания без базы данных: её легко покрыть unit-тестами.
 *
 * Время внутри считаем в минутах от полуночи (int), а не через LocalTime.plusMinutes():
 * LocalTime "заворачивается" через полночь (23:30 + 60 мин = 00:30), и проверка
 * "конец <= конец смены" молча сломалась бы.
 */
@Component
public class ScheduleCalculator {

    /** Интервал [start, end) — начало включено, конец нет. */
    public record Interval(LocalDateTime start, LocalDateTime end) {
        public boolean overlaps(LocalDateTime otherStart, LocalDateTime otherEnd) {
            // Главная формула проекта: A пересекается с B, если A.start < B.end И A.end > B.start
            return start.isBefore(otherEnd) && end.isAfter(otherStart);
        }
    }

    /**
     * Все слоты дня с шагом step: каждый либо свободен, либо помечен причиной занятости.
     *
     * @param schedule расписание мастера на этот день недели (null = выходной -> пустой список)
     * @param busy     подтверждённые записи мастера в этот день
     * @param now      текущее время салона (слоты в прошлом недоступны)
     */
    public List<SlotResponse> buildSlots(MasterSchedule schedule, LocalDate date, int durationMinutes,
                                         int stepMinutes, List<Interval> busy, LocalDateTime now) {
        List<SlotResponse> slots = new ArrayList<>();
        if (schedule == null) {
            return slots;
        }
        int workStart = minutes(schedule.getWorkStart());
        int workEnd = minutes(schedule.getWorkEnd());

        for (int start = workStart; start + durationMinutes <= workEnd; start += stepMinutes) {
            int end = start + durationMinutes;
            LocalDateTime slotStart = date.atStartOfDay().plusMinutes(start);
            LocalDateTime slotEnd = date.atStartOfDay().plusMinutes(end);

            String reason = null;
            if (!slotStart.isAfter(now)) {
                reason = "PAST";
            } else if (overlapsBreak(schedule, start, end)) {
                reason = "BREAK";
            } else if (busy.stream().anyMatch(b -> b.overlaps(slotStart, slotEnd))) {
                reason = "BOOKED";
            }
            slots.add(new SlotResponse(slotStart.toLocalTime(), slotEnd.toLocalTime(), reason == null, reason));
        }
        return slots;
    }

    /**
     * Проверка конкретного времени (при создании и переносе записи).
     * Возвращает null, если время подходит под расписание, иначе — текст ошибки для клиента.
     * Занятость другими записями здесь НЕ проверяется: это делает база данных под блокировкой.
     */
    public String validateAgainstSchedule(MasterSchedule schedule, LocalTime startTime, int durationMinutes,
                                          int stepMinutes) {
        if (schedule == null) {
            return "The master is off on this day";
        }
        int workStart = minutes(schedule.getWorkStart());
        int workEnd = minutes(schedule.getWorkEnd());
        int start = minutes(startTime);
        int end = start + durationMinutes;

        if (start < workStart || end > workEnd) {
            return "The time is outside the master's working hours (" + schedule.getWorkStart() + "–" + schedule.getWorkEnd()
                    + "). The service takes " + durationMinutes + " min.";
        }
        if ((start - workStart) % stepMinutes != 0) {
            return "The start time must match the slot grid (step " + stepMinutes + " min)";
        }
        if (overlapsBreak(schedule, start, end)) {
            return "The time overlaps the master's break (" + schedule.getBreakStart() + "–"
                    + schedule.getBreakEnd() + ")";
        }
        return null;
    }

    /** Рабочие минуты за день без перерыва (для расчёта загруженности). */
    public long workingMinutes(MasterSchedule schedule) {
        if (schedule == null) {
            return 0;
        }
        long total = minutes(schedule.getWorkEnd()) - minutes(schedule.getWorkStart());
        if (schedule.hasBreak()) {
            total -= minutes(schedule.getBreakEnd()) - minutes(schedule.getBreakStart());
        }
        return total;
    }

    private boolean overlapsBreak(MasterSchedule schedule, int start, int end) {
        if (!schedule.hasBreak()) {
            return false;
        }
        return start < minutes(schedule.getBreakEnd()) && end > minutes(schedule.getBreakStart());
    }

    private static int minutes(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }
}
