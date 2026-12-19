package com.appointment.booking.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @NotBlank(message = "Enter your email") @Email(message = "Invalid email") @Size(max = 120) String email,
        @Size(max = 120, message = "Name: max 120 characters") String fullName,
        @Pattern(regexp = "^$|^[+0-9 ()-]{6,30}$", message = "Invalid phone number") String phone
) {
}
