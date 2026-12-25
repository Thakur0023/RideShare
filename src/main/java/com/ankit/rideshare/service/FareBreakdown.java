package com.ankit.rideshare.service;

public record FareBreakdown(
        double baseFare,
        double distanceKm,
        double perKmRate,
        double surgeMultiplier,
        double total
) {}