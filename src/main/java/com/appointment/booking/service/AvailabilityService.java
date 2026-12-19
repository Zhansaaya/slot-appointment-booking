package com.appointment.booking.service;

import com.appointment.booking.config.BookingProperties;
import com.appointment.booking.dto.AvailableSlotsResponse;
import com.appointment.booking.dto.DayAvailability;
import com.appointment.booking.dto.SlotResponse;
import com.appointment.booking.dto.TimeRange;
import com.appointment.booking.entity.Master;
import com.appointment.booking.entity.MasterSchedule;
import com.appointment.booking.entity.ServiceItem;
import com.appointment.booking.exception.BadRequestException;
import com.appointment.booking.exception.NotFoundException;
import com.appointment.booking.repository.AppointmentRepository;
import com.appointment.booking.repository.MasterRepository;
import com.appointment.booking.repository.ServiceItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Свободное время: слоты на конкретный день и календарь доступности на несколько недель.
 * Только чтение. Окончательная проверка при бронировании — в AppointmentService под блокировкой.
 */
@Service
public class AvailabilityService {

    private static final int MAX_CALENDAR_DAYS = 62;

    private final MasterRepository masterRepository;
    private final ServiceItemRepository serviceRepository;
    private final AppointmentRepository appointmentRepository;
    private final ScheduleCalculator calculator;
    private final BookingProperties properties;
    private final Clock clock;

    public AvailabilityService(MasterRepository masterRepository, ServiceItemRepository serviceRepository,
                               AppointmentRepository appointmentRepository, ScheduleCalculator calculator,
                               BookingProperties properties, Clock clock) {
        this.masterRepository = masterRepository;
        this.serviceRepository = serviceRepository;
        this.appointmentRepository = appointmentRepository;
        this.calculator = calculator;
        this.properties = properties;
        this.clock = clock;
    }

    /** GET /api/appointments/available?masterId&serviceId&date — все слоты дня с пометками. */
    @Transactional(readOnly = true)
    public AvailableSlotsResponse getSlots(Long masterId, Long serviceId, LocalDate date) {
        Master master = activeMaster(masterId);
        ServiceItem service = activeServiceOf(master, serviceId);
        LocalDateTime now = LocalDateTime.now(clock);
        MasterSchedule schedule = scheduleFor(master, date);

        List<SlotResponse> slots = List.of();
        List<TimeRange> busyRanges = List.of();
        if (schedule != null && !date.isBefore(now.toLocalDate()) && !tooFar(date, now.toLocalDate())) {
            List<ScheduleCalculator.Interval> busy = busyIntervals(master.getId(),
                    date.atStartOfDay(), date.plusDays(1).atStartOfDay());
            slots = calculator.buildSlots(schedule, date, service.getDurationMinutes(),
                    properties.slotStepMinutes(), busy, now);
            busyRanges = busy.stream()
                    .map(i -> new TimeRange(i.start().toLocalTime(), i.end().toLocalTime()))
                    .toList();
        }
        return new AvailableSlotsResponse(master.getId(), service.getId(), date, service.getDurationMinutes(),
                schedule != null,
                schedule == null ? null : schedule.getWorkStart(),
                schedule == null ? null : schedule.getWorkEnd(),
                schedule == null ? null : schedule.getBreakStart(),
                schedule == null ? null : schedule.getBreakEnd(),
                slots,
                busyRanges);
    }

    /**
     * Календарь: для каждого дня — рабочий ли он и сколько свободных слотов.
     * Все записи за период берём ОДНИМ запросом и раскладываем по дням в памяти.
     */
    @Transactional(readOnly = true)
    public List<DayAvailability> getCalendar(Long masterId, Long serviceId, LocalDate from, int days) {
        if (days < 1 || days > MAX_CALENDAR_DAYS) {
            throw new BadRequestException("The days parameter must be between 1 and " + MAX_CALENDAR_DAYS);
        }
        Master master = activeMaster(masterId);
        ServiceItem service = activeServiceOf(master, serviceId);
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        LocalDate start = from == null ? today : from;
        LocalDate end = start.plusDays(days);

        Map<LocalDate, List<ScheduleCalculator.Interval>> busyByDay = new HashMap<>();
        for (ScheduleCalculator.Interval i : busyIntervals(master.getId(), start.atStartOfDay(), end.atStartOfDay())) {
            busyByDay.computeIfAbsent(i.start().toLocalDate(), d -> new ArrayList<>()).add(i);
        }

        List<DayAvailability> result = new ArrayList<>();
        for (LocalDate date = start; date.isBefore(end); date = date.plusDays(1)) {
            MasterSchedule schedule = scheduleFor(master, date);
            if (date.isBefore(today)) {
                result.add(new DayAvailability(date, schedule != null, false, 0, "PAST"));
            } else if (tooFar(date, today)) {
                result.add(new DayAvailability(date, schedule != null, false, 0, "TOO_FAR"));
            } else if (schedule == null) {
                result.add(new DayAvailability(date, false, false, 0, "DAY_OFF"));
            } else {
                long free = calculator.buildSlots(schedule, date, service.getDurationMinutes(),
                                properties.slotStepMinutes(), busyByDay.getOrDefault(date, List.of()), now)
                        .stream().filter(SlotResponse::available).count();
                result.add(new DayAvailability(date, true, free > 0, (int) free, free > 0 ? null : "FULLY_BOOKED"));
            }
        }
        return result;
    }

    boolean tooFar(LocalDate date, LocalDate today) {
        return date.isAfter(today.plusDays(properties.maxDaysAhead()));
    }

    private List<ScheduleCalculator.Interval> busyIntervals(Long masterId, LocalDateTime from, LocalDateTime to) {
        return appointmentRepository.findConfirmedForMaster(masterId, from, to).stream()
                .map(a -> new ScheduleCalculator.Interval(a.getStartTime(), a.getEndTime()))
                .toList();
    }

    static MasterSchedule scheduleFor(Master master, LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return master.getSchedules().stream().filter(s -> s.getDayOfWeek() == day).findFirst().orElse(null);
    }

    private Master activeMaster(Long id) {
        return masterRepository.findWithDetailsById(id)
                .filter(Master::isActive)
                .orElseThrow(() -> new NotFoundException("Master not found"));
    }

    private ServiceItem activeServiceOf(Master master, Long serviceId) {
        ServiceItem service = serviceRepository.findById(serviceId)
                .filter(ServiceItem::isActive)
                .orElseThrow(() -> new NotFoundException("Service not found"));
        boolean provides = master.getServices().stream().anyMatch(s -> s.getId().equals(service.getId()));
        if (!provides) {
            throw new BadRequestException("This master doesn't offer this service");
        }
        return service;
    }
}
