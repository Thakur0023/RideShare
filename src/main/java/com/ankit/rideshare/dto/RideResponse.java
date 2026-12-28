package com.ankit.rideshare.dto;

import java.time.Instant;

public record RideResponse(
        Long id,
        Long riderId,
        String riderName,
        Long driverId,
        String driverName,
        String pickupName,
        String dropName,
        Double pickupLat,
        Double pickupLng,
        Double dropLat,
        Double dropLng,
        String status,
        Double estimatedFare,
        Double finalFare,
        Instant requestedAt,
        Instant completedAt,
        String startOtp,
        FareDetails fare
) {}