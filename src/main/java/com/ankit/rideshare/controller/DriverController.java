package com.ankit.rideshare.controller;

import com.ankit.rideshare.dto.DriverStatusResponse;
import com.ankit.rideshare.dto.LocationUpdateRequest;
import com.ankit.rideshare.service.DriverService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/drivers")
public class DriverController {

    private final DriverService driverService;

    public DriverController(DriverService driverService) {
        this.driverService = driverService;
    }

    @GetMapping("/me")
    public DriverStatusResponse me(@AuthenticationPrincipal Long driverId) {
        return driverService.getStatus(driverId);
    }

    @PatchMapping("/me/availability")
    public ResponseEntity<Void> setAvailability(@AuthenticationPrincipal Long driverId,
                                                @RequestParam boolean available) {
        driverService.setAvailability(driverId, available);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/me/location")
    public ResponseEntity<Void> updateLocation(@AuthenticationPrincipal Long driverId,
                                               @jakarta.validation.Valid @RequestBody LocationUpdateRequest request) {
        driverService.updateLocation(driverId, request.lat(), request.lng());
        return ResponseEntity.noContent().build();
    }
}