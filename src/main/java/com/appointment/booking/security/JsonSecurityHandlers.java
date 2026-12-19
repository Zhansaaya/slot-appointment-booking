package com.appointment.booking.security;

import com.appointment.booking.dto.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;

/**
 * Ответы 401/403, которые формируются в фильтрах безопасности (до контроллера),
 * поэтому GlobalExceptionHandler их не видит. Делаем их в том же JSON-формате.
 */
@Component
public class JsonSecurityHandlers {

    private final ObjectMapper objectMapper;

    public JsonSecurityHandlers(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** 401: запрос к защищённому адресу без токена или с недействительным токеном. */
    public AuthenticationEntryPoint entryPoint() {
        return (request, response, ex) ->
                write(response, request, HttpStatus.UNAUTHORIZED, "Please sign in");
    }

    /** 403: пользователь вошёл, но его роли не хватает (USER -> /api/admin/**). */
    public AccessDeniedHandler accessDeniedHandler() {
        return (request, response, ex) ->
                write(response, request, HttpStatus.FORBIDDEN, "You don't have permission for this action");
    }

    private void write(HttpServletResponse response, HttpServletRequest request, HttpStatus status, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ErrorResponse body = new ErrorResponse(Instant.now(), status.value(), status.getReasonPhrase(),
                message, request.getRequestURI(), null);
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
