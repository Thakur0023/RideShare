package com.ankit.rideshare.dto;

public record FareDetails(
        double baseFare,
        double distanceKm,
        double perKmRate,
        double surgeMultiplier,
        double distanceCharge,
        double total
) {}