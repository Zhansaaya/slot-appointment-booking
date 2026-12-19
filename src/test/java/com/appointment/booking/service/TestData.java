package com.appointment.booking.service;

import com.appointment.booking.entity.*;

import java.math.BigDecimal;
import java.time.*;

/** Фабрика тестовых объектов для unit-тестов. */
final class TestData {

    /** "Сейчас" во всех unit-тестах: понедельник 2030-01-07, 08:00 по Ташкенту. */
    static final ZoneId ZONE = ZoneId.of("Asia/Tashkent");
    static final Clock CLOCK = Clock.fixed(LocalDateTime.of(2030, 1, 7, 8, 0).atZone(ZONE).toInstant(), ZONE);
    static final LocalDate MONDAY = LocalDate.of(2030, 1, 7);
    static final LocalDate TUESDAY = MONDAY.plusDays(1);
    static final LocalDate SUNDAY = MONDAY.plusDays(6);

    private TestData() {
    }

    static User user(long id) {
        User u = new User();
        u.setId(id);
        u.setUsername("user" + id);
        u.setEmail("user" + id + "@test.kz");
        u.setRole(Role.USER);
        return u;
    }

    static ServiceItem service(long id, int minutes) {
        ServiceItem s = new ServiceItem();
        s.setId(id);
        s.setName("Услуга " + id);
        s.setCategory("Тест");
        s.setDurationMinutes(minutes);
        s.setPrice(new BigDecimal("5000.00"));
        return s;
    }

    /** Мастер: пн–пт 09:00–18:00, перерыв 13:00–14:00, выполняет переданные услуги. */
    static Master master(long id, ServiceItem... services) {
        Master m = new Master();
        m.setId(id);
        m.setName("Мастер " + id);
        m.setSpecialization("Тест");
        for (DayOfWeek day : new DayOfWeek[]{DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY}) {
            m.getSchedules().add(schedule(m, day, "09:00", "18:00", "13:00", "14:00"));
        }
        for (ServiceItem s : services) {
            m.getServices().add(s);
        }
        return m;
    }

    static MasterSchedule schedule(Master m, DayOfWeek day, String start, String end, String breakStart, String breakEnd) {
        MasterSchedule s = new MasterSchedule();
        s.setMaster(m);
        s.setDayOfWeek(day);
        s.setWorkStart(LocalTime.parse(start));
        s.setWorkEnd(LocalTime.parse(end));
        s.setBreakStart(breakStart == null ? null : LocalTime.parse(breakStart));
        s.setBreakEnd(breakEnd == null ? null : LocalTime.parse(breakEnd));
        return s;
    }

    static Appointment appointment(long id, User user, Master master, ServiceItem service, LocalDateTime start) {
        Appointment a = new Appointment();
        a.setId(id);
        a.setBookingCode("SL-TEST" + id);
        a.setUser(user);
        a.setMaster(master);
        a.setService(service);
        a.setStartTime(start);
        a.setEndTime(start.plusMinutes(service.getDurationMinutes()));
        a.setPrice(service.getPrice());
        a.setStatus(AppointmentStatus.CONFIRMED);
        return a;
    }
}
