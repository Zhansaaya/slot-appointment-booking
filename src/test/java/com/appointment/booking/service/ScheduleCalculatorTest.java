package com.appointment.booking.service;

import com.appointment.booking.dto.SlotResponse;
import com.appointment.booking.entity.Master;
import com.appointment.booking.entity.MasterSchedule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static com.appointment.booking.service.TestData.MONDAY;
import static org.assertj.core.api.Assertions.assertThat;

/** Чистая логика расписания: без Spring и без базы. */
class ScheduleCalculatorTest {

    private final ScheduleCalculator calculator = new ScheduleCalculator();
    private final MasterSchedule day = TestData.schedule(new Master(), DayOfWeek.MONDAY, "09:00", "18:00", "13:00", "14:00");
    private final LocalDateTime earlyMorning = MONDAY.atTime(7, 0);

    private SlotResponse slot(List<SlotResponse> slots, String start) {
        return slots.stream().filter(s -> s.start().equals(LocalTime.parse(start))).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("Слоты идут с шагом 30 минут и заканчиваются не позже конца смены")
    void buildsSlotsWithinWorkingHours() {
        List<SlotResponse> slots = calculator.buildSlots(day, MONDAY, 60, 30, List.of(), earlyMorning);

        assertThat(slots.get(0).start()).isEqualTo(LocalTime.of(9, 0));
        assertThat(slots.get(slots.size() - 1).end()).isEqualTo(LocalTime.of(18, 0));
        assertThat(slots).hasSize(17); // 09:00 ... 17:00 с шагом 30 мин
    }

    @Test
    @DisplayName("Слот, задевающий перерыв, недоступен (BREAK)")
    void slotOverlappingBreakIsUnavailable() {
        List<SlotResponse> slots = calculator.buildSlots(day, MONDAY, 60, 30, List.of(), earlyMorning);

        assertThat(slot(slots, "12:00").available()).isTrue();   // 12:00–13:00 касается перерыва, но не пересекает
        assertThat(slot(slots, "12:30").reason()).isEqualTo("BREAK");
        assertThat(slot(slots, "13:30").reason()).isEqualTo("BREAK");
        assertThat(slot(slots, "14:00").available()).isTrue();
    }

    @Test
    @DisplayName("Любое пересечение с записью делает слот занятым, касание — нет")
    void overlappingAppointmentMakesSlotBooked() {
        var busy = List.of(new ScheduleCalculator.Interval(MONDAY.atTime(10, 0), MONDAY.atTime(11, 0)));
        List<SlotResponse> slots = calculator.buildSlots(day, MONDAY, 60, 30, busy, earlyMorning);

        assertThat(slot(slots, "09:00").available()).isTrue();    // 09:00–10:00 заканчивается ровно в 10:00
        assertThat(slot(slots, "09:30").reason()).isEqualTo("BOOKED"); // 09:30–10:30 пересекает 10:00–11:00
        assertThat(slot(slots, "10:30").reason()).isEqualTo("BOOKED"); // пример из ТЗ: 10:30–11:30
        assertThat(slot(slots, "11:00").available()).isTrue();
    }

    @Test
    @DisplayName("Прошедшие слоты помечаются PAST")
    void pastSlotsAreUnavailable() {
        List<SlotResponse> slots = calculator.buildSlots(day, MONDAY, 30, 30, List.of(), MONDAY.atTime(10, 15));

        assertThat(slot(slots, "10:00").reason()).isEqualTo("PAST");
        assertThat(slot(slots, "10:30").available()).isTrue();
    }

    @Test
    @DisplayName("Выходной день: слотов нет")
    void dayOffHasNoSlots() {
        assertThat(calculator.buildSlots(null, MONDAY, 60, 30, List.of(), earlyMorning)).isEmpty();
    }

    @Test
    @DisplayName("Проверка времени: вне смены, сетка, перерыв, выходной")
    void validatesRequestedTime() {
        assertThat(calculator.validateAgainstSchedule(day, LocalTime.of(10, 0), 60, 30)).isNull();
        assertThat(calculator.validateAgainstSchedule(day, LocalTime.of(8, 30), 60, 30)).contains("outside the master");
        assertThat(calculator.validateAgainstSchedule(day, LocalTime.of(17, 30), 60, 30)).contains("outside the master");
        assertThat(calculator.validateAgainstSchedule(day, LocalTime.of(10, 10), 60, 30)).contains("slot grid");
        assertThat(calculator.validateAgainstSchedule(day, LocalTime.of(12, 30), 60, 30)).contains("break");
        assertThat(calculator.validateAgainstSchedule(null, LocalTime.of(10, 0), 60, 30)).contains("is off");
    }

    @Test
    @DisplayName("Смена до 23:30: услуга не 'заворачивается' через полночь")
    void lateShiftDoesNotWrapAroundMidnight() {
        MasterSchedule late = TestData.schedule(new Master(), DayOfWeek.MONDAY, "20:00", "23:30", null, null);

        assertThat(calculator.validateAgainstSchedule(late, LocalTime.of(23, 0), 60, 30)).contains("outside the master");
        assertThat(calculator.buildSlots(late, MONDAY, 60, 30, List.of(), earlyMorning))
                .allMatch(s -> !s.end().isAfter(LocalTime.of(23, 30)));
    }

    @Test
    @DisplayName("Рабочие минуты считаются без перерыва")
    void workingMinutesExcludeBreak() {
        assertThat(calculator.workingMinutes(day)).isEqualTo(8 * 60);
        assertThat(calculator.workingMinutes(null)).isZero();
    }
}
