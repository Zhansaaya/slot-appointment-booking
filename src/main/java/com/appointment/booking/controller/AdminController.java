package com.appointment.booking.controller;

import com.appointment.booking.dto.*;
import com.appointment.booking.entity.AppointmentStatus;
import com.appointment.booking.entity.Role;
import com.appointment.booking.security.AppUserDetails;
import com.appointment.booking.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * Административная панель. Весь класс доступен только ADMIN:
 * правило "/api/admin/**" в SecurityConfig + @PreAuthorize на классе (две линии защиты).
 * Списки поддерживают поиск (q), фильтры, сортировку (sort, dir) и пагинацию (page, size).
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Administration", description = "Dashboard and management (ADMIN only)")
public class AdminController {

    private final StatsService statsService;
    private final UserService userService;
    private final MasterService masterService;
    private final ServiceItemService serviceItemService;
    private final AppointmentService appointmentService;

    public AdminController(StatsService statsService, UserService userService, MasterService masterService,
                           ServiceItemService serviceItemService, AppointmentService appointmentService) {
        this.statsService = statsService;
        this.userService = userService;
        this.masterService = masterService;
        this.serviceItemService = serviceItemService;
        this.appointmentService = appointmentService;
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Summary: users, bookings, popular services, master workload, latest bookings")
    public DashboardResponse dashboard() {
        return statsService.dashboard();
    }

    // ---------- Пользователи ----------

    @GetMapping("/users")
    @Operation(summary = "Users: search, role/enabled filters, sorting, paging")
    public PageResponse<UserResponse> users(@RequestParam(required = false) String q,
                                            @RequestParam(required = false) Role role,
                                            @RequestParam(required = false) Boolean enabled,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "10") int size,
                                            @RequestParam(defaultValue = "createdAt") String sort,
                                            @RequestParam(defaultValue = "desc") String dir) {
        return userService.search(q, role, enabled, page, size, sort, dir);
    }

    @PatchMapping("/users/{id}/role")
    @Operation(summary = "Change user role")
    public UserResponse changeRole(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails admin,
                                   @Valid @RequestBody RoleUpdateRequest request) {
        return userService.changeRole(admin.getId(), id, request.role());
    }

    @PatchMapping("/users/{id}/enabled")
    @Operation(summary = "Block / unblock user")
    public UserResponse setEnabled(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails admin,
                                   @Valid @RequestBody ActiveRequest request) {
        return userService.setEnabled(admin.getId(), id, request.active());
    }

    // ---------- Мастера ----------

    @GetMapping("/masters")
    @Operation(summary = "Masters (incl. inactive): search, filter, sorting, paging")
    public PageResponse<MasterResponse> masters(@RequestParam(required = false) String q,
                                                @RequestParam(required = false) Boolean active,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "10") int size,
                                                @RequestParam(defaultValue = "name") String sort,
                                                @RequestParam(defaultValue = "asc") String dir) {
        return masterService.search(q, active, page, size, sort, dir);
    }

    @GetMapping("/masters/{id}")
    @Operation(summary = "Master by id (incl. inactive)")
    public MasterResponse master(@PathVariable Long id) {
        return masterService.get(id, true);
    }

    @PostMapping("/masters")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add master")
    public MasterResponse createMaster(@Valid @RequestBody MasterRequest request) {
        return masterService.create(request);
    }

    @PutMapping("/masters/{id}")
    @Operation(summary = "Update master")
    public MasterResponse updateMaster(@PathVariable Long id, @Valid @RequestBody MasterRequest request) {
        return masterService.update(id, request);
    }

    @PatchMapping("/masters/{id}/active")
    @Operation(summary = "Activate / deactivate master")
    public MasterResponse setMasterActive(@PathVariable Long id, @Valid @RequestBody ActiveRequest request) {
        return masterService.setActive(id, request.active());
    }

    @PutMapping("/masters/{id}/schedule")
    @Operation(summary = "Replace master's weekly schedule (missing days = days off)")
    public MasterResponse updateSchedule(@PathVariable Long id, @Valid @RequestBody ScheduleUpdateRequest request) {
        return masterService.updateSchedule(id, request);
    }

    // ---------- Услуги ----------

    @GetMapping("/services")
    @Operation(summary = "Services (incl. inactive): search, category, status, sorting, paging")
    public PageResponse<ServiceResponse> services(@RequestParam(required = false) String q,
                                                  @RequestParam(required = false) String category,
                                                  @RequestParam(required = false) Boolean active,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "10") int size,
                                                  @RequestParam(defaultValue = "name") String sort,
                                                  @RequestParam(defaultValue = "asc") String dir) {
        return serviceItemService.search(q, category, active, page, size, sort, dir);
    }

    // ---------- Записи ----------

    @GetMapping("/appointments")
    @Operation(summary = "All bookings: search by code/client, status/master/date filters, sorting, paging")
    public PageResponse<AppointmentResponse> appointments(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) AppointmentStatus status,
            @RequestParam(required = false) Long masterId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "startTime") String sort,
            @RequestParam(defaultValue = "desc") String dir) {
        return appointmentService.search(q, status, masterId, from, to, page, size, sort, dir);
    }

    @PatchMapping("/appointments/{id}/cancel")
    @Operation(summary = "Cancel any booking")
    public AppointmentResponse cancelAppointment(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails admin) {
        return appointmentService.cancelByAdmin(id, admin.getId());
    }
}
