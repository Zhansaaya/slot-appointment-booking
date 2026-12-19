package com.appointment.booking.service;

import com.appointment.booking.dto.*;
import com.appointment.booking.entity.AppointmentStatus;
import com.appointment.booking.entity.Master;
import com.appointment.booking.entity.Role;
import com.appointment.booking.repository.AppointmentRepository;
import com.appointment.booking.repository.MasterRepository;
import com.appointment.booking.repository.ServiceItemRepository;
import com.appointment.booking.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Статистика: dashboard админа и показатели для главной страницы. Все цифры — из базы. */
@Service
public class StatsService {

    private static final int LOAD_DAYS = 7;

    private final UserRepository userRepository;
    private final AppointmentRepository appointmentRepository;
    private final MasterRepository masterRepository;
    private final ServiceItemRepository serviceRepository;
    private final ScheduleCalculator calculator;
    private final Clock clock;

    public StatsService(UserRepository userRepository, AppointmentRepository appointmentRepository,
                        MasterRepository masterRepository, ServiceItemRepository serviceRepository,
                        ScheduleCalculator calculator, Clock clock) {
        this.userRepository = userRepository;
        this.appointmentRepository = appointmentRepository;
        this.masterRepository = masterRepository;
        this.serviceRepository = serviceRepository;
        this.calculator = calculator;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DashboardResponse dashboard() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<NameCount> popular = appointmentRepository.countPopularServices(PageRequest.of(0, 5));
        List<AppointmentResponse> latest = appointmentRepository.findTop8ByOrderByCreatedAtDesc().stream()
                .map(a -> DtoMapper.toAppointment(a, now)).toList();
        return new DashboardResponse(
                userRepository.count(),
                appointmentRepository.count(),
                appointmentRepository.countByStatusAndStartTimeAfter(AppointmentStatus.CONFIRMED, now),
                appointmentRepository.countByStatus(AppointmentStatus.CANCELLED),
                appointmentRepository.countByStatusAndEndTimeBefore(AppointmentStatus.CONFIRMED, now),
                popular,
                masterLoad(now.toLocalDate()),
                latest);
    }

    /**
     * Загруженность на 7 дней вперёд (начиная с сегодняшнего):
     * сумма минут подтверждённых записей / сумма рабочих минут по расписанию.
     */
    private List<MasterLoad> masterLoad(LocalDate today) {
        LocalDateTime from = today.atStartOfDay();
        LocalDateTime to = today.plusDays(LOAD_DAYS).atStartOfDay();
        List<MasterLoad> result = new ArrayList<>();
        for (Master m : masterRepository.findByActiveTrueOrderByNameAsc()) {
            long working = 0;
            for (int i = 0; i < LOAD_DAYS; i++) {
                working += calculator.workingMinutes(AvailabilityService.scheduleFor(m, today.plusDays(i)));
            }
            long booked = appointmentRepository.findConfirmedForMaster(m.getId(), from, to).stream()
                    .mapToLong(a -> Duration.between(a.getStartTime(), a.getEndTime()).toMinutes())
                    .sum();
            int percent = working == 0 ? 0 : (int) Math.min(100, Math.round(booked * 100.0 / working));
            result.add(new MasterLoad(m.getId(), m.getName(), booked, working, percent));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public PublicStatsResponse publicStats() {
        LocalDateTime now = LocalDateTime.now(clock);
        Specification<com.appointment.booking.entity.User> clients =
                (root, q, cb) -> cb.equal(root.get("role"), Role.USER);
        return new PublicStatsResponse(
                masterRepository.countByActiveTrue(),
                serviceRepository.findByActiveTrueOrderByCategoryAscNameAsc().size(),
                userRepository.count(clients),
                appointmentRepository.countByStatusAndEndTimeBefore(AppointmentStatus.CONFIRMED, now));
    }
}
