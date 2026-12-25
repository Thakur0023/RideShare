package com.ankit.rideshare.dto;

import jakarta.validation.constraints.*;

public record RideRequestDto(
        @NotNull @Min(-90) @Max(90) Double pickupLat,
        @NotNull @Min(-180) @Max(180) Double pickupLng,
        @NotNull @Min(-90) @Max(90) Double dropLat,
        @NotNull @Min(-180) @Max(180) Double dropLng,
        String pickupName,
        String dropName
) {
    @AssertTrue(message = "Choose different pickup and destination points")
    public boolean isRouteValid() {
        return pickupLat == null || pickupLng == null
                || !pickupLat.equals(dropLat) || !pickupLng.equals(dropLng);
    }
}
