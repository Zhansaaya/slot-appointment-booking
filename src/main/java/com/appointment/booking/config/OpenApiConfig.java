package com.appointment.booking.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger / OpenAPI. Документация: /swagger-ui.html, JSON-описание: /v3/api-docs.
 * @SecurityScheme добавляет кнопку Authorize: вставьте токен из /api/auth/login,
 * и Swagger будет отправлять заголовок "Authorization: Bearer <токен>".
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "Slot. Appointment Booking API", version = "1.0",
                description = "REST API for booking clients with masters: JWT, USER/ADMIN roles, "
                        + "master schedules, overlap checks, rescheduling and cancellation."),
        security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {
}
