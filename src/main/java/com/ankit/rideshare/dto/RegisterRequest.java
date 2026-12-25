package com.ankit.rideshare.dto;

import jakarta.validation.constraints.*;

import com.ankit.rideshare.entity.Role;

public record RegisterRequest(
        @NotBlank @Size(max = 255) String name, @NotBlank @Size(max = 32) String phone,
        @NotBlank @Size(min = 6, max = 72) String password, Role role, @Size(max = 255) String vehicleType) {}