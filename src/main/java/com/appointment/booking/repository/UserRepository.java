package com.appointment.booking.repository;

import com.appointment.booking.entity.Role;
import com.appointment.booking.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

/**
 * Spring Data сам пишет реализацию по имени метода:
 * findByUsername -> SELECT ... WHERE username = ?
 * JpaSpecificationExecutor добавляет поиск по динамическим условиям (фильтры админки).
 */
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);
}
