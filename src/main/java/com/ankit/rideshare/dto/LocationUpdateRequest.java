package com.ankit.rideshare.dto;

import jakarta.validation.constraints.*;

public record LocationUpdateRequest(@NotNull @Min(-90) @Max(90) Double lat, @NotNull @Min(-180) @Max(180) Double lng) {}