package com.appointment.booking.service;

import com.appointment.booking.config.BookingProperties;
import com.appointment.booking.dto.*;
import com.appointment.booking.entity.*;
import com.appointment.booking.exception.BadRequestException;
import com.appointment.booking.exception.ConflictException;
import com.appointment.booking.exception.ForbiddenException;
import com.appointment.booking.exception.NotFoundException;
import com.appointment.booking.repository.AppointmentHistoryRepository;
import com.appointment.booking.repository.AppointmentRepository;
import com.appointment.booking.repository.MasterRepository;
import com.appointment.booking.repository.ServiceItemRepository;
import com.appointment.booking.repository.UserRepository;
import com.appointment.booking.security.AppUserDetails;
import jakarta.persistence.criteria.Join;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/**
 * Главная бизнес-логика: создание, перенос и отмена записей.
 *
 * <h3>Как устроена защита от двойного бронирования (3 уровня)</h3>
 * <ol>
 *   <li><b>Проверка в Java</b> — existsOverlapping(): даёт клиенту понятную ошибку 409.</li>
 *   <li><b>Блокировка строки мастера</b> — findByIdForUpdate() = SELECT ... FOR UPDATE.
 *       Две транзакции, бронирующие одного мастера, выполняются строго по очереди:
 *       вторая ждёт, пока первая сделает COMMIT, и уже видит её запись.
 *       Без блокировки обе могли бы одновременно увидеть "свободно" и обе сохранить запись
 *       (состояние гонки, race condition).</li>
 *   <li><b>EXCLUDE-ограничение в PostgreSQL</b> (V1__init_schema.sql) — последний рубеж:
 *       даже если запись попадёт в базу в обход этого сервиса, пересечение невозможно.
 *       Ошибку базы ловим и превращаем в 409.</li>
 * </ol>
 */
@Service
public class AppointmentService {

    private static final Map<String, String> ADMIN_SORT = Map.of(
            "startTime", "startTime", "createdAt", "createdAt", "status", "status", "price", "price",
            "bookingCode", "bookingCode");

    private final AppointmentRepository appointmentRepository;
    private final AppointmentHistoryRepository historyRepository;
    private final MasterRepository masterRepository;
    private final ServiceItemRepository serviceRepository;
    private final UserRepository userRepository;
    private final ScheduleCalculator calculator;
    private final BookingCodeGenerator codeGenerator;
    private final BookingProperties properties;
    private final Clock clock;

    public AppointmentService(AppointmentRepository appointmentRepository,
                              AppointmentHistoryRepository historyRepository,
                              MasterRepository masterRepository,
                              ServiceItemRepository serviceRepository,
                              UserRepository userRepository,
                              ScheduleCalculator calculator,
                              BookingCodeGenerator codeGenerator,
                              BookingProperties properties,
                              Clock clock) {
        this.appointmentRepository = appointmentRepository;
        this.historyRepository = historyRepository;
        this.masterRepository = masterRepository;
        this.serviceRepository = serviceRepository;
        this.userRepository = userRepository;
        this.calculator = calculator;
        this.codeGenerator = codeGenerator;
        this.properties = properties;
        this.clock = clock;
    }

    // ============================== СОЗДАНИЕ ==============================

    /**
     * @Transactional: всё внутри метода — одна транзакция. Блокировка мастера держится до COMMIT,
     * а при любом исключении все изменения откатываются (ROLLBACK).
     */
    @Transactional
    public AppointmentResponse create(Long userId, AppointmentRequest request) {
        // 1. Блокируем мастера: параллельные бронирования к нему ждут здесь своей очереди
        Master master = masterRepository.findByIdForUpdate(request.masterId())
                .filter(Master::isActive)
                .orElseThrow(() -> new NotFoundException("Master not found"));
        ServiceItem service = serviceRepository.findById(request.serviceId())
                .filter(ServiceItem::isActive)
                .orElseThrow(() -> new NotFoundException("Service not found"));
        if (master.getServices().stream().noneMatch(s -> s.getId().equals(service.getId()))) {
            throw new BadRequestException("This master doesn't offer this service");
        }

        LocalDateTime start = LocalDateTime.of(request.date(), normalize(request.startTime()));
        LocalDateTime end = start.plusMinutes(service.getDurationMinutes());

        // 2. Правила расписания: прошлое, горизонт записи, выходной, рабочие часы, перерыв
        validateTime(master, start, service.getDurationMinutes());
        // 3. Пересечение с другими подтверждёнными записями этого мастера
        ensureFree(master.getId(), start, end, -1L);

        User user = userRepository.getReferenceById(userId); // прокси без SELECT: нужен только id для FK
        Appointment appointment = new Appointment();
        appointment.setBookingCode(uniqueCode());
        appointment.setUser(user);
        appointment.setMaster(master);
        appointment.setService(service);
        appointment.setStartTime(start);
        appointment.setEndTime(end);
        appointment.setPrice(service.getPrice());
        appointment.setStatus(AppointmentStatus.CONFIRMED);

        Appointment saved = saveChecked(appointment);
        writeHistory(saved, HistoryAction.CREATED, null, null, start, end, user, null);
        return toResponse(appointmentRepository.findWithDetailsById(saved.getId()).orElseThrow());
    }

    // ============================== ПРОСМОТР ==============================

    /**
     * Записи текущего пользователя.
     * scope: upcoming — будущие подтверждённые; history — прошедшие визиты;
     * cancelled — отменённые; all (по умолчанию) — все.
     */
    @Transactional(readOnly = true)
    public List<AppointmentResponse> findMine(Long userId, String scope) {
        LocalDateTime now = LocalDateTime.now(clock);
        String s = scope == null ? "all" : scope.toLowerCase();
        List<Appointment> all = appointmentRepository.findAllByUserWithDetails(userId);
        return all.stream()
                .filter(a -> switch (s) {
                    case "upcoming" -> a.getStatus() == AppointmentStatus.CONFIRMED && a.getStartTime().isAfter(now);
                    case "history" -> a.getStatus() == AppointmentStatus.CONFIRMED && !a.getStartTime().isAfter(now);
                    case "cancelled" -> a.getStatus() == AppointmentStatus.CANCELLED;
                    case "all" -> true;
                    default -> throw new BadRequestException("scope: upcoming, history, cancelled or all");
                })
                // ближайшие будущие — по возрастанию времени, остальное — сначала новые
                .sorted("upcoming".equals(s)
                        ? java.util.Comparator.comparing(Appointment::getStartTime)
                        : java.util.Comparator.comparing(Appointment::getStartTime).reversed())
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AppointmentResponse getById(Long id, AppUserDetails currentUser) {
        Appointment a = findWithDetails(id);
        checkAccess(a, currentUser);
        return toResponse(a);
    }

    @Transactional(readOnly = true)
    public List<HistoryResponse> history(Long id, AppUserDetails currentUser) {
        Appointment a = findWithDetails(id);
        checkAccess(a, currentUser);
        return historyRepository.findByAppointmentIdOrderByChangedAtAscIdAsc(id).stream()
                .map(DtoMapper::toHistory).toList();
    }

    // ============================== ОТМЕНА ==============================

    /** Пользователь отменяет СВОЮ запись. Чужую — 403, уже отменённую — 409, прошедшую — 400. */
    @Transactional
    public AppointmentResponse cancel(Long id, Long userId) {
        Appointment a = findWithDetails(id);
        if (!a.getUser().getId().equals(userId)) {
            throw new ForbiddenException("You can't cancel someone else's appointment");
        }
        return doCancel(a, userId, null);
    }

    /** Администратор может отменить любую запись. */
    @Transactional
    public AppointmentResponse cancelByAdmin(Long id, Long adminId) {
        return doCancel(findWithDetails(id), adminId, "Cancelled by an administrator");
    }

    private AppointmentResponse doCancel(Appointment a, Long actorId, String comment) {
        if (a.getStatus() == AppointmentStatus.CANCELLED) {
            throw new ConflictException("This appointment is already cancelled");
        }
        if (!a.getStartTime().isAfter(LocalDateTime.now(clock))) {
            throw new BadRequestException("You can't cancel an appointment that has already started");
        }
        a.setStatus(AppointmentStatus.CANCELLED); // время мастера снова свободно: занимают только CONFIRMED
        writeHistory(a, HistoryAction.CANCELLED, a.getStartTime(), a.getEndTime(), null, null,
                userRepository.getReferenceById(actorId), comment);
        return toResponse(a);
    }

    // ============================== ПЕРЕНОС ==============================

    /**
     * Перенос своей записи на другую дату/время у того же мастера.
     * Проверки те же, что при создании; при поиске пересечений сама запись исключается (excludeId).
     */
    @Transactional
    public AppointmentResponse reschedule(Long id, Long userId, RescheduleRequest request) {
        Appointment a = findWithDetails(id);
        if (!a.getUser().getId().equals(userId)) {
            throw new ForbiddenException("You can't reschedule someone else's appointment");
        }
        if (a.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new ConflictException("A cancelled appointment can't be rescheduled");
        }
        if (!a.getStartTime().isAfter(LocalDateTime.now(clock))) {
            throw new BadRequestException("You can't reschedule an appointment that has already started");
        }

        Master master = masterRepository.findByIdForUpdate(a.getMaster().getId())
                .filter(Master::isActive)
                .orElseThrow(() -> new BadRequestException("This master no longer accepts bookings"));
        int duration = a.getService().getDurationMinutes();
        LocalDateTime newStart = LocalDateTime.of(request.date(), normalize(request.startTime()));
        LocalDateTime newEnd = newStart.plusMinutes(duration);
        if (newStart.equals(a.getStartTime())) {
            throw new BadRequestException("Choose a time different from the current one");
        }

        validateTime(master, newStart, duration);
        ensureFree(master.getId(), newStart, newEnd, a.getId());

        LocalDateTime oldStart = a.getStartTime();
        LocalDateTime oldEnd = a.getEndTime();
        a.setStartTime(newStart);
        a.setEndTime(newEnd);
        saveChecked(a);
        writeHistory(a, HistoryAction.RESCHEDULED, oldStart, oldEnd, newStart, newEnd,
                userRepository.getReferenceById(userId), null);
        return toResponse(a);
    }

    // ============================== АДМИНКА ==============================

    @Transactional(readOnly = true)
    public PageResponse<AppointmentResponse> search(String query, AppointmentStatus status, Long masterId,
                                                    LocalDate from, LocalDate to,
                                                    int page, int size, String sort, String dir) {
        Pageable pageable = PageRequests.of(page, size, sort, dir, ADMIN_SORT, "startTime");
        String like = PageRequests.likePattern(query);
        Specification<Appointment> spec = (root, q, cb) -> cb.conjunction();
        if (like != null) {
            spec = spec.and((root, q, cb) -> {
                Join<Appointment, User> user = root.join("user");
                return cb.or(
                        cb.like(cb.lower(root.<String>get("bookingCode")), like, '\\'),
                        cb.like(cb.lower(user.<String>get("username")), like, '\\'),
                        cb.like(cb.lower(user.<String>get("email")), like, '\\'));
            });
        }
        if (status != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("status"), status));
        }
        if (masterId != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("master").get("id"), masterId));
        }
        if (from != null) {
            spec = spec.and((root, q, cb) -> cb.greaterThanOrEqualTo(root.<LocalDateTime>get("startTime"), from.atStartOfDay()));
        }
        if (to != null) {
            spec = spec.and((root, q, cb) -> cb.lessThan(root.<LocalDateTime>get("startTime"), to.plusDays(1).atStartOfDay()));
        }
        return PageResponse.of(appointmentRepository.findAll(spec, pageable), this::toResponse);
    }

    // ============================== ВСПОМОГАТЕЛЬНОЕ ==============================

    private void validateTime(Master master, LocalDateTime start, int durationMinutes) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (!start.isAfter(now)) {
            throw new BadRequestException("You can't book a time in the past");
        }
        if (start.toLocalDate().isAfter(now.toLocalDate().plusDays(properties.maxDaysAhead()))) {
            throw new BadRequestException("Booking is only open " + properties.maxDaysAhead() + " days ahead");
        }
        MasterSchedule schedule = AvailabilityService.scheduleFor(master, start.toLocalDate());
        String error = calculator.validateAgainstSchedule(schedule, start.toLocalTime(), durationMinutes,
                properties.slotStepMinutes());
        if (error != null) {
            throw new BadRequestException(error);
        }
    }

    private void ensureFree(Long masterId, LocalDateTime start, LocalDateTime end, Long excludeId) {
        if (appointmentRepository.existsOverlapping(masterId, start, end, excludeId)) {
            throw new ConflictException("This time is already booked. Please choose another slot.");
        }
    }

    /**
     * saveAndFlush отправляет INSERT/UPDATE в базу сразу, внутри try:
     * если сработает EXCLUDE-ограничение, мы поймаем ошибку здесь и вернём понятный 409.
     */
    private Appointment saveChecked(Appointment appointment) {
        try {
            return appointmentRepository.saveAndFlush(appointment);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("This time was just taken. Please choose another slot.");
        }
    }

    private String uniqueCode() {
        for (int i = 0; i < 10; i++) {
            String code = codeGenerator.generate();
            if (!appointmentRepository.existsByBookingCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate a unique booking code");
    }

    private static LocalTime normalize(LocalTime time) {
        return time.withSecond(0).withNano(0);
    }

    private void writeHistory(Appointment a, HistoryAction action, LocalDateTime oldStart, LocalDateTime oldEnd,
                              LocalDateTime newStart, LocalDateTime newEnd, User actor, String comment) {
        AppointmentHistory h = new AppointmentHistory();
        h.setAppointment(a);
        h.setAction(action);
        h.setOldStart(oldStart);
        h.setOldEnd(oldEnd);
        h.setNewStart(newStart);
        h.setNewEnd(newEnd);
        h.setChangedBy(actor);
        h.setComment(comment);
        h.setChangedAt(LocalDateTime.now(clock));
        historyRepository.save(h);
    }

    private void checkAccess(Appointment a, AppUserDetails user) {
        if (!user.isAdmin() && !a.getUser().getId().equals(user.getId())) {
            throw new ForbiddenException("This is someone else's appointment");
        }
    }

    private Appointment findWithDetails(Long id) {
        return appointmentRepository.findWithDetailsById(id)
                .orElseThrow(() -> new NotFoundException("Appointment not found"));
    }

    private AppointmentResponse toResponse(Appointment a) {
        return DtoMapper.toAppointment(a, LocalDateTime.now(clock));
    }
}
