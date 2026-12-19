package com.appointment.booking.service;

import com.appointment.booking.dto.*;
import com.appointment.booking.entity.Master;
import com.appointment.booking.entity.MasterSchedule;
import com.appointment.booking.entity.ServiceItem;
import com.appointment.booking.exception.BadRequestException;
import com.appointment.booking.exception.NotFoundException;
import com.appointment.booking.repository.MasterRepository;
import com.appointment.booking.repository.ServiceItemRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.*;

/** Мастера: публичный список, карточка, управление и расписание (ADMIN). */
@Service
public class MasterService {

    private static final Map<String, String> SORT_FIELDS = Map.of(
            "name", "name", "rating", "rating", "specialization", "specialization", "createdAt", "createdAt");

    private final MasterRepository masterRepository;
    private final ServiceItemRepository serviceRepository;

    public MasterService(MasterRepository masterRepository, ServiceItemRepository serviceRepository) {
        this.masterRepository = masterRepository;
        this.serviceRepository = serviceRepository;
    }

    /** Активные мастера; если указан serviceId — только те, кто выполняет эту услугу. */
    @Transactional(readOnly = true)
    public List<MasterResponse> listActive(Long serviceId) {
        return masterRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(m -> serviceId == null || m.getServices().stream().anyMatch(s -> s.getId().equals(serviceId)))
                .map(DtoMapper::toMaster)
                .toList();
    }

    @Transactional(readOnly = true)
    public MasterResponse get(Long id, boolean includeInactive) {
        Master master = masterRepository.findWithDetailsById(id)
                .orElseThrow(() -> new NotFoundException("Master not found"));
        if (!master.isActive() && !includeInactive) {
            throw new NotFoundException("Master not found");
        }
        return DtoMapper.toMaster(master);
    }

    @Transactional(readOnly = true)
    public PageResponse<MasterResponse> search(String query, Boolean active, int page, int size, String sort, String dir) {
        Pageable pageable = PageRequests.of(page, size, sort, dir, SORT_FIELDS, "name");
        String like = PageRequests.likePattern(query);
        Specification<Master> spec = (root, q, cb) -> cb.conjunction();
        if (like != null) {
            spec = spec.and((root, q, cb) -> cb.or(
                    cb.like(cb.lower(root.<String>get("name")), like, '\\'),
                    cb.like(cb.lower(root.<String>get("specialization")), like, '\\')));
        }
        if (active != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("active"), active));
        }
        return PageResponse.of(masterRepository.findAll(spec, pageable), DtoMapper::toMaster);
    }

    @Transactional
    public MasterResponse create(MasterRequest request) {
        Master master = new Master();
        apply(master, request);
        return DtoMapper.toMaster(masterRepository.save(master));
    }

    @Transactional
    public MasterResponse update(Long id, MasterRequest request) {
        Master master = find(id);
        apply(master, request);
        return DtoMapper.toMaster(master);
    }

    /** Деактивация: мастер пропадает из записи, но его прошлые записи и история сохраняются. */
    @Transactional
    public MasterResponse setActive(Long id, boolean active) {
        Master master = find(id);
        master.setActive(active);
        return DtoMapper.toMaster(master);
    }

    /**
     * Полная замена недельного расписания. Дни, которых нет в запросе, становятся выходными.
     * Уже существующие записи не трогаем: админ видит их в разделе "Записи" и решает сам.
     */
    @Transactional
    public MasterResponse updateSchedule(Long id, ScheduleUpdateRequest request) {
        Master master = find(id);
        Set<DayOfWeek> seen = EnumSet.noneOf(DayOfWeek.class);
        for (ScheduleDayDto day : request.days()) {
            validateDay(day);
            if (!seen.add(day.dayOfWeek())) {
                throw new BadRequestException("Day " + day.dayOfWeek() + " is listed twice");
            }
        }
        // Сначала удаляем старые строки и сразу выполняем DELETE (flush).
        // Без flush Hibernate сделал бы INSERT раньше DELETE, и сработало бы UNIQUE(master_id, day_of_week).
        master.getSchedules().clear();
        masterRepository.flush();
        for (ScheduleDayDto day : request.days()) {
            MasterSchedule schedule = new MasterSchedule();
            schedule.setMaster(master);
            schedule.setDayOfWeek(day.dayOfWeek());
            schedule.setWorkStart(day.workStart());
            schedule.setWorkEnd(day.workEnd());
            schedule.setBreakStart(day.breakStart());
            schedule.setBreakEnd(day.breakEnd());
            master.getSchedules().add(schedule);
        }
        masterRepository.flush();
        return DtoMapper.toMaster(master);
    }

    private void validateDay(ScheduleDayDto d) {
        if (!d.workStart().isBefore(d.workEnd())) {
            throw new BadRequestException(d.dayOfWeek() + ": start time must be earlier than end time");
        }
        boolean hasStart = d.breakStart() != null;
        boolean hasEnd = d.breakEnd() != null;
        if (hasStart != hasEnd) {
            throw new BadRequestException(d.dayOfWeek() + ": set both break start and end");
        }
        if (hasStart && (!d.breakStart().isBefore(d.breakEnd())
                || d.breakStart().isBefore(d.workStart()) || d.breakEnd().isAfter(d.workEnd()))) {
            throw new BadRequestException(d.dayOfWeek() + ": the break must be within working hours");
        }
    }

    private void apply(Master master, MasterRequest r) {
        master.setName(r.name().trim());
        master.setPhotoUrl(AuthService.blankToNull(r.photoUrl()));
        master.setSpecialization(r.specialization().trim());
        master.setDescription(AuthService.blankToNull(r.description()));
        if (r.rating() != null) {
            master.setRating(r.rating());
        } else if (master.getRating() == null) {
            master.setRating(new BigDecimal("5.0"));
        }
        if (r.active() != null) {
            master.setActive(r.active());
        }
        List<ServiceItem> services = serviceRepository.findAllById(r.serviceIds());
        if (services.size() != r.serviceIds().size()) {
            throw new NotFoundException("One or more services were not found");
        }
        master.getServices().clear();
        master.getServices().addAll(services);
    }

    Master find(Long id) {
        return masterRepository.findById(id).orElseThrow(() -> new NotFoundException("Master not found"));
    }
}
