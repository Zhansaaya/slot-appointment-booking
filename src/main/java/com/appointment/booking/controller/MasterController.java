package com.appointment.booking.controller;

import com.appointment.booking.dto.DayAvailability;
import com.appointment.booking.dto.MasterResponse;
import com.appointment.booking.service.AvailabilityService;
import com.appointment.booking.service.MasterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/masters")
@Tag(name = "Masters", description = "Masters, their services, schedules and availability calendar")
@SecurityRequirements
public class MasterController {

    private final MasterService masterService;
    private final AvailabilityService availabilityService;

    public MasterController(MasterService masterService, AvailabilityService availabilityService) {
        this.masterService = masterService;
        this.availabilityService = availabilityService;
    }

    @GetMapping
    @Operation(summary = "Active masters (serviceId — only those offering the service)")
    public List<MasterResponse> list(@RequestParam(required = false) Long serviceId) {
        return masterService.listActive(serviceId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Master card with services and schedule")
    public MasterResponse get(@PathVariable Long id) {
        return masterService.get(id, false);
    }

    /** Пример: /api/masters/1/calendar?serviceId=2&from=2026-12-21&days=35 */
    @GetMapping("/{id}/calendar")
    @Operation(summary = "Calendar: working days and free slot count per date")
    public List<DayAvailability> calendar(@PathVariable Long id,
                                          @RequestParam Long serviceId,
                                          @RequestParam(required = false)
                                          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                          @RequestParam(defaultValue = "35") int days) {
        return availabilityService.getCalendar(id, serviceId, from, days);
    }
}
