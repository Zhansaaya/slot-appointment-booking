package com.appointment.booking.dto;

import java.util.List;

public record DashboardResponse(long totalUsers, long totalAppointments, long activeAppointments,
                                long cancelledAppointments, long completedVisits,
                                List<NameCount> popularServices, List<MasterLoad> masterLoad,
                                List<AppointmentResponse> latestAppointments) {
}
