package com.appointment.booking.service;

import com.appointment.booking.dto.*;
import com.appointment.booking.entity.*;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * Перевод Entity -> DTO. Обычные статические методы, без библиотек вроде MapStruct,
 * чтобы было видно, какие поля уходят клиенту.
 * Вызывается внутри @Transactional-методов сервисов, пока ленивые связи можно подгрузить.
 */
public final class DtoMapper {

    private DtoMapper() {
    }

    public static UserResponse toUser(User u) {
        return new UserResponse(u.getId(), u.getUsername(), u.getEmail(), u.getFullName(), u.getPhone(),
                u.getRole(), u.isEnabled(), u.getCreatedAt());
    }

    public static ServiceResponse toService(ServiceItem s) {
        return new ServiceResponse(s.getId(), s.getName(), s.getDescription(), s.getCategory(),
                s.getDurationMinutes(), s.getPrice(), s.isActive());
    }

    public static ScheduleDayDto toScheduleDay(MasterSchedule s) {
        return new ScheduleDayDto(s.getDayOfWeek(), s.getWorkStart(), s.getWorkEnd(), s.getBreakStart(), s.getBreakEnd());
    }

    public static MasterResponse toMaster(Master m) {
        List<ServiceResponse> services = m.getServices().stream()
                .sorted(Comparator.comparing(ServiceItem::getName))
                .map(DtoMapper::toService)
                .toList();
        List<ScheduleDayDto> schedule = m.getSchedules().stream()
                .sorted(Comparator.comparing(MasterSchedule::getDayOfWeek))
                .map(DtoMapper::toScheduleDay)
                .toList();
        List<String> workDays = schedule.stream().map(ScheduleDayDto::dayOfWeek).map(DayOfWeek::name).toList();
        return new MasterResponse(m.getId(), m.getName(), m.getPhotoUrl(), m.getSpecialization(), m.getDescription(),
                m.getRating(), m.isActive(), services, workDays, schedule);
    }

    public static AppointmentResponse toAppointment(Appointment a, LocalDateTime now) {
        boolean confirmed = a.getStatus() == AppointmentStatus.CONFIRMED;
        Master m = a.getMaster();
        ServiceItem s = a.getService();
        User u = a.getUser();
        int duration = (int) java.time.Duration.between(a.getStartTime(), a.getEndTime()).toMinutes();
        return new AppointmentResponse(
                a.getId(), a.getBookingCode(),
                m.getId(), m.getName(), m.getPhotoUrl(), m.getSpecialization(),
                s.getId(), s.getName(), s.getCategory(), duration,
                u.getId(), u.getUsername(), u.getEmail(),
                a.getStartTime().toLocalDate(), a.getStartTime().toLocalTime(), a.getEndTime().toLocalTime(),
                a.getPrice(), a.getStatus(),
                confirmed && a.getStartTime().isAfter(now),
                confirmed && !a.getStartTime().isAfter(now),
                a.getCreatedAt());
    }

    public static HistoryResponse toHistory(AppointmentHistory h) {
        String who = h.getChangedBy() == null ? null : h.getChangedBy().getUsername();
        return new HistoryResponse(h.getAction(), h.getOldStart(), h.getOldEnd(), h.getNewStart(), h.getNewEnd(),
                who, h.getComment(), h.getChangedAt());
    }
}
