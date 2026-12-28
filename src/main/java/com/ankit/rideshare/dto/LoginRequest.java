package com.ankit.rideshare.dto;

import jakarta.validation.constraints.*;

public record LoginRequest(@NotBlank @Size(max = 32) String phone,
        @NotBlank @Size(max = 72) String password, Boolean sms) {}