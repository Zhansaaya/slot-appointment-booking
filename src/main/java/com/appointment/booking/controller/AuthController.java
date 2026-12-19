package com.appointment.booking.controller;

import com.appointment.booking.dto.AuthResponse;
import com.appointment.booking.dto.LoginRequest;
import com.appointment.booking.dto.RegisterRequest;
import com.appointment.booking.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * @RestController = @Controller + @ResponseBody: возвращаемые объекты превращаются в JSON.
 * Контроллер только принимает запрос, проверяет его (@Valid) и вызывает сервис — логики здесь нет.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Registration and sign-in (issues JWT)")
@SecurityRequirements // публичные методы: замок в Swagger не нужен
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED) // 201 Created
    @Operation(summary = "Register a new user (USER role)")
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in with username or email, returns JWT")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }
}
