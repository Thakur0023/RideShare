package com.ankit.rideshare.dto;

public record DriverStatusResponse(
        String name,
        String vehicleType,
        boolean available,
        Double lat,
        Double lng
) {}