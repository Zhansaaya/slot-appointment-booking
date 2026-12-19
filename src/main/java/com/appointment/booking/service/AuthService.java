package com.appointment.booking.service;

import com.appointment.booking.dto.AuthResponse;
import com.appointment.booking.dto.LoginRequest;
import com.appointment.booking.dto.RegisterRequest;
import com.appointment.booking.entity.Role;
import com.appointment.booking.entity.User;
import com.appointment.booking.exception.ConflictException;
import com.appointment.booking.repository.UserRepository;
import com.appointment.booking.security.AppUserDetails;
import com.appointment.booking.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/** Регистрация и вход. */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final Clock clock;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, JwtService jwtService, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.clock = clock;
    }

    /**
     * Новый пользователь всегда получает роль USER: роль нельзя выбрать при регистрации,
     * иначе любой мог бы зарегистрироваться администратором.
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new ConflictException("This username is already taken");
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("This email is already registered");
        }
        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.password())); // храним только хеш
        user.setFullName(blankToNull(request.fullName()));
        user.setPhone(blankToNull(request.phone()));
        user.setRole(Role.USER);
        User saved = userRepository.save(user);
        return issueToken(new AppUserDetails(saved), saved);
    }

    /** AuthenticationManager сам сверяет пароль с BCrypt-хешем; при ошибке бросит AuthenticationException (401). */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.login().trim(), request.password()));
        AppUserDetails principal = (AppUserDetails) auth.getPrincipal();
        User user = userRepository.findById(principal.getId()).orElseThrow();
        return issueToken(principal, user);
    }

    private AuthResponse issueToken(AppUserDetails principal, User user) {
        String token = jwtService.generateToken(principal);
        Instant expiresAt = jwtService.expiresAt(clock.instant());
        return new AuthResponse(token, "Bearer", expiresAt, DtoMapper.toUser(user));
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
