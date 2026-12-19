package com.appointment.booking.service;

import com.appointment.booking.config.JwtProperties;
import com.appointment.booking.dto.AuthResponse;
import com.appointment.booking.dto.LoginRequest;
import com.appointment.booking.dto.RegisterRequest;
import com.appointment.booking.entity.Role;
import com.appointment.booking.entity.User;
import com.appointment.booking.exception.ConflictException;
import com.appointment.booking.repository.UserRepository;
import com.appointment.booking.security.AppUserDetails;
import com.appointment.booking.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    @Mock UserRepository userRepository;
    @Mock AuthenticationManager authenticationManager;

    final PasswordEncoder encoder = new BCryptPasswordEncoder(4); // 4 раунда — быстро для тестов
    JwtService jwtService;
    AuthService authService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(new JwtProperties("test-secret-key-that-is-at-least-32-bytes-long!", 60), TestData.CLOCK);
        authService = new AuthService(userRepository, encoder, authenticationManager, jwtService, TestData.CLOCK);
        when(userRepository.save(any())).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(42L);
            return u;
        });
    }

    @Test
    @DisplayName("Успешная регистрация: роль USER, пароль сохранён как BCrypt-хеш, выдан рабочий JWT")
    void registers() {
        AuthResponse response = authService.register(
                new RegisterRequest("aigerim", "Aigerim@Mail.KZ", "secret123", "Айгерим", "+7 700 111 22 33"));

        assertThat(response.user().role()).isEqualTo(Role.USER);
        assertThat(response.user().email()).isEqualTo("aigerim@mail.kz"); // email нормализован
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(jwtService.extractValidUsername(response.token())).contains("aigerim");
        verify(userRepository).save(argThat((User u) -> !u.getPassword().equals("secret123")
                && encoder.matches("secret123", u.getPassword())));
    }

    @Test
    @DisplayName("Занятое имя пользователя -> 409")
    void duplicateUsername() {
        when(userRepository.existsByUsernameIgnoreCase("aigerim")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest("aigerim", "a@b.kz", "secret123", null, null)))
                .isInstanceOf(ConflictException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Занятый email -> 409")
    void duplicateEmail() {
        when(userRepository.existsByEmailIgnoreCase("a@b.kz")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest("newuser", "a@b.kz", "secret123", null, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    @DisplayName("Успешный вход возвращает токен")
    void logsIn() {
        User user = TestData.user(5);
        user.setPassword(encoder.encode("secret123"));
        AppUserDetails principal = new AppUserDetails(user);
        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));

        AuthResponse response = authService.login(new LoginRequest("user5", "secret123"));

        assertThat(jwtService.extractValidUsername(response.token())).contains("user5");
        assertThat(response.user().id()).isEqualTo(5L);
    }

    @Test
    @DisplayName("Неверный пароль -> исключение аутентификации (GlobalExceptionHandler вернёт 401)")
    void wrongPassword() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("user5", "wrong")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    @DisplayName("Подделанный или испорченный токен не принимается")
    void tamperedTokenIsRejected() {
        User user = TestData.user(5);
        user.setPassword("x");
        String token = jwtService.generateToken(new AppUserDetails(user));
        String tampered = token.substring(0, token.length() - 3) + (token.endsWith("aaa") ? "bbb" : "aaa");

        assertThat(jwtService.extractValidUsername(tampered)).isEmpty();
        assertThat(jwtService.extractValidUsername("not-a-jwt")).isEmpty();
    }
}
