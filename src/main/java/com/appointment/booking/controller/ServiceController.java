package com.appointment.booking.controller;

import com.appointment.booking.dto.ActiveRequest;
import com.appointment.booking.dto.ServiceRequest;
import com.appointment.booking.dto.ServiceResponse;
import com.appointment.booking.security.AppUserDetails;
import com.appointment.booking.service.ServiceItemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/services")
@Tag(name = "Services", description = "Service catalog. Read — everyone, write — ADMIN")
public class ServiceController {

    private final ServiceItemService service;

    public ServiceController(ServiceItemService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Active services (optional category filter)")
    public List<ServiceResponse> list(@RequestParam(required = false) String category) {
        return service.listActive(category);
    }

    @GetMapping("/categories")
    @Operation(summary = "Categories of active services")
    public List<String> categories() {
        return service.categories();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Service by id (inactive visible to ADMIN only)")
    public ServiceResponse get(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails principal) {
        return service.get(id, principal != null && principal.isAdmin());
    }

    /** @PreAuthorize — проверка роли прямо на методе (дублирует правило в SecurityConfig). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create service (ADMIN)")
    public ServiceResponse create(@Valid @RequestBody ServiceRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update service (ADMIN)")
    public ServiceResponse update(@PathVariable Long id, @Valid @RequestBody ServiceRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete service (soft: active=false) (ADMIN)")
    public void delete(@PathVariable Long id) {
        service.deactivate(id);
    }

    @PatchMapping("/{id}/active")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Enable/disable service (ADMIN)")
    public ServiceResponse setActive(@PathVariable Long id, @Valid @RequestBody ActiveRequest request) {
        return service.setActive(id, request.active());
    }
}
