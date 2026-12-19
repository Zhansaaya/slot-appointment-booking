package com.appointment.booking.repository;

import com.appointment.booking.entity.AppointmentHistory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AppointmentHistoryRepository extends JpaRepository<AppointmentHistory, Long> {

    @EntityGraph(attributePaths = "changedBy")
    List<AppointmentHistory> findByAppointmentIdOrderByChangedAtAscIdAsc(Long appointmentId);
}
