package com.appointment.booking.controller;

import com.appointment.booking.dto.ChangePasswordRequest;
import com.appointment.booking.dto.UpdateProfileRequest;
import com.appointment.booking.dto.UserResponse;
import com.appointment.booking.security.AppUserDetails;
import com.appointment.booking.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users/me")
@Tag(name = "Users", description = "Current user's profile")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /** @AuthenticationPrincipal — Spring подставляет пользователя, которого JwtAuthenticationFilter положил в контекст. */
    @GetMapping
    @Operation(summary = "My profile")
    public UserResponse me(@AuthenticationPrincipal AppUserDetails principal) {
        return userService.getProfile(principal.getId());
    }

    @PutMapping
    @Operation(summary = "Update personal details")
    public UserResponse update(@AuthenticationPrincipal AppUserDetails principal,
                               @Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(principal.getId(), request);
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Change password")
    public void changePassword(@AuthenticationPrincipal AppUserDetails principal,
                               @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(principal.getId(), request);
    }
}
