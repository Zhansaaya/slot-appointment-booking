package com.appointment.booking.repository;

import com.appointment.booking.entity.Master;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MasterRepository extends JpaRepository<Master, Long>, JpaSpecificationExecutor<Master> {

    /** @EntityGraph = загрузить услуги одним JOIN-запросом вместе с мастерами. */
    @EntityGraph(attributePaths = "services")
    List<Master> findByActiveTrueOrderByNameAsc();

    @EntityGraph(attributePaths = {"services", "schedules"})
    @Query("select m from Master m where m.id = :id")
    Optional<Master> findWithDetailsById(@Param("id") Long id);

    /**
     * SELECT ... FOR UPDATE: блокирует строку мастера до конца транзакции.
     * Пока одна транзакция бронирует время у мастера, вторая транзакция для того же мастера
     * ждёт здесь. Так проверки "время свободно?" выполняются строго по очереди.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Master m where m.id = :id")
    Optional<Master> findByIdForUpdate(@Param("id") Long id);

    long countByActiveTrue();
}
