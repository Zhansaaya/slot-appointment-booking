package com.appointment.booking.controller;

import com.appointment.booking.dto.*;
import com.appointment.booking.security.AppUserDetails;
import com.appointment.booking.service.AppointmentService;
import com.appointment.booking.service.AvailabilityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/appointments")
@Tag(name = "Appointments", description = "Availability, booking, rescheduling, cancellation, history")
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final AvailabilityService availabilityService;

    public AppointmentController(AppointmentService appointmentService, AvailabilityService availabilityService) {
        this.appointmentService = appointmentService;
        this.availabilityService = availabilityService;
    }

    /** Пример: /api/appointments/available?masterId=1&serviceId=1&date=2026-12-21 */
    @GetMapping("/available")
    @SecurityRequirements
    @Operation(summary = "Day slots: free (available=true) and unavailable with reason")
    public AvailableSlotsResponse available(@RequestParam Long masterId,
                                            @RequestParam Long serviceId,
                                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return availabilityService.getSlots(masterId, serviceId, date);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a booking. 409 — time taken, 400 — schedule rule violated")
    public AppointmentResponse create(@AuthenticationPrincipal AppUserDetails principal,
                                      @Valid @RequestBody AppointmentRequest request) {
        return appointmentService.create(principal.getId(), request);
    }

    @GetMapping("/my")
    @Operation(summary = "My appointments: scope = all | upcoming | history | cancelled")
    public List<AppointmentResponse> my(@AuthenticationPrincipal AppUserDetails principal,
                                        @RequestParam(defaultValue = "all") String scope) {
        return appointmentService.findMine(principal.getId(), scope);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Appointment by id (own only; ADMIN — any)")
    public AppointmentResponse get(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails principal) {
        return appointmentService.getById(id, principal);
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Appointment change history")
    public List<HistoryResponse> history(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails principal) {
        return appointmentService.history(id, principal);
    }

    @PatchMapping("/{id}/reschedule")
    @Operation(summary = "Reschedule your appointment")
    public AppointmentResponse reschedule(@PathVariable Long id,
                                          @AuthenticationPrincipal AppUserDetails principal,
                                          @Valid @RequestBody RescheduleRequest request) {
        return appointmentService.reschedule(id, principal.getId(), request);
    }

    @PatchMapping("/{id}/cancel")
    @Operation(summary = "Cancel your appointment")
    public AppointmentResponse cancel(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails principal) {
        return appointmentService.cancel(id, principal.getId());
    }
}
