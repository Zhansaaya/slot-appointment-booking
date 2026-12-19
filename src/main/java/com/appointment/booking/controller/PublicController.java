package com.appointment.booking.controller;

import com.appointment.booking.dto.PublicStatsResponse;
import com.appointment.booking.service.StatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public")
@Tag(name = "Public", description = "Figures for the home page")
@SecurityRequirements
public class PublicController {

    private final StatsService statsService;

    public PublicController(StatsService statsService) {
        this.statsService = statsService;
    }

    @GetMapping("/stats")
    @Operation(summary = "Number of masters, services, clients and completed visits")
    public PublicStatsResponse stats() {
        return statsService.publicStats();
    }
}
