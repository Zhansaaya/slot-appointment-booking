package com.appointment.booking.service;

import com.appointment.booking.dto.*;
import com.appointment.booking.entity.Role;
import com.appointment.booking.entity.User;
import com.appointment.booking.exception.BadRequestException;
import com.appointment.booking.exception.ConflictException;
import com.appointment.booking.exception.NotFoundException;
import com.appointment.booking.repository.UserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/** Профиль пользователя и управление пользователями для админа. */
@Service
public class UserService {

    private static final Map<String, String> SORT_FIELDS = Map.of(
            "username", "username", "email", "email", "createdAt", "createdAt", "role", "role");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public UserResponse getProfile(Long userId) {
        return DtoMapper.toUser(find(userId));
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = find(userId);
        String email = request.email().trim().toLowerCase();
        if (!email.equalsIgnoreCase(user.getEmail()) && userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("This email is already used by another account");
        }
        user.setEmail(email);
        user.setFullName(AuthService.blankToNull(request.fullName()));
        user.setPhone(AuthService.blankToNull(request.phone()));
        // save() не нужен: объект "managed" внутри транзакции, Hibernate сам сделает UPDATE (dirty checking)
        return DtoMapper.toUser(user);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = find(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new BadRequestException("The current password is incorrect");
        }
        user.setPassword(passwordEncoder.encode(request.newPassword()));
    }

    // ===================== Администрирование =====================

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(String query, Role role, Boolean enabled,
                                             int page, int size, String sort, String dir) {
        Pageable pageable = PageRequests.of(page, size, sort, dir, SORT_FIELDS, "createdAt");
        String like = PageRequests.likePattern(query);
        // Specification — условие WHERE, собранное из кусочков: добавляем только заданные фильтры
        Specification<User> spec = (root, q, cb) -> cb.conjunction();
        if (like != null) {
            spec = spec.and((root, q, cb) -> cb.or(
                    cb.like(cb.lower(root.<String>get("username")), like, '\\'),
                    cb.like(cb.lower(root.<String>get("email")), like, '\\'),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("fullName"), "")), like, '\\')));
        }
        if (role != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("role"), role));
        }
        if (enabled != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("enabled"), enabled));
        }
        return PageResponse.of(userRepository.findAll(spec, pageable), DtoMapper::toUser);
    }

    @Transactional
    public UserResponse changeRole(Long adminId, Long userId, Role role) {
        if (adminId.equals(userId) && role != Role.ADMIN) {
            throw new BadRequestException("You can't remove the ADMIN role from yourself");
        }
        User user = find(userId);
        user.setRole(role);
        return DtoMapper.toUser(user);
    }

    @Transactional
    public UserResponse setEnabled(Long adminId, Long userId, boolean enabled) {
        if (adminId.equals(userId) && !enabled) {
            throw new BadRequestException("You can't block yourself");
        }
        User user = find(userId);
        user.setEnabled(enabled);
        return DtoMapper.toUser(user);
    }

    private User find(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
    }
}
