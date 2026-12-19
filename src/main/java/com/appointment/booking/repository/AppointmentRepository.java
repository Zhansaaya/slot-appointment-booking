package com.appointment.booking.repository;

import com.appointment.booking.dto.NameCount;
import com.appointment.booking.entity.Appointment;
import com.appointment.booking.entity.AppointmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AppointmentRepository extends JpaRepository<Appointment, Long>, JpaSpecificationExecutor<Appointment> {

    /**
     * Проверка пересечения интервалов. Два интервала [s1, e1) и [s2, e2) пересекаются,
     * если s1 < e2 И e1 > s2. Пример: 10:00-11:00 и 10:30-11:30 -> 10:00 < 11:30 и 11:00 > 10:30 -> да.
     * Учитываются только CONFIRMED: отменённые записи время не занимают.
     * excludeId нужен при переносе: запись не должна конфликтовать сама с собой.
     */
    @Query("""
            select case when count(a) > 0 then true else false end
            from Appointment a
            where a.master.id = :masterId
              and a.status = com.appointment.booking.entity.AppointmentStatus.CONFIRMED
              and a.startTime < :end
              and a.endTime > :start
              and a.id <> :excludeId
            """)
    boolean existsOverlapping(@Param("masterId") Long masterId,
                              @Param("start") LocalDateTime start,
                              @Param("end") LocalDateTime end,
                              @Param("excludeId") Long excludeId);

    /** Подтверждённые записи мастера, пересекающие период [from, to) — для расчёта слотов. */
    @Query("""
            select a from Appointment a
            where a.master.id = :masterId
              and a.status = com.appointment.booking.entity.AppointmentStatus.CONFIRMED
              and a.startTime < :to
              and a.endTime > :from
            order by a.startTime
            """)
    List<Appointment> findConfirmedForMaster(@Param("masterId") Long masterId,
                                             @Param("from") LocalDateTime from,
                                             @Param("to") LocalDateTime to);

    @EntityGraph(attributePaths = {"master", "service", "user"})
    @Query("select a from Appointment a where a.user.id = :userId order by a.startTime desc")
    List<Appointment> findAllByUserWithDetails(@Param("userId") Long userId);

    @EntityGraph(attributePaths = {"master", "service", "user"})
    @Query("select a from Appointment a where a.id = :id")
    Optional<Appointment> findWithDetailsById(@Param("id") Long id);

    /** Для админ-таблицы: фильтры (Specification) + страница + сортировка, связи одним запросом. */
    @Override
    @EntityGraph(attributePaths = {"master", "service", "user"})
    Page<Appointment> findAll(Specification<Appointment> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"master", "service", "user"})
    List<Appointment> findTop8ByOrderByCreatedAtDesc();

    boolean existsByBookingCode(String bookingCode);

    long countByStatus(AppointmentStatus status);

    long countByStatusAndStartTimeAfter(AppointmentStatus status, LocalDateTime time);

    long countByStatusAndEndTimeBefore(AppointmentStatus status, LocalDateTime time);

    /** JPQL-конструктор: результат группировки сразу превращается в record NameCount. */
    @Query("""
            select new com.appointment.booking.dto.NameCount(s.name, count(a))
            from Appointment a join a.service s
            where a.status = com.appointment.booking.entity.AppointmentStatus.CONFIRMED
            group by s.name
            order by count(a) desc
            """)
    List<NameCount> countPopularServices(Pageable pageable);
}
