package com.ankit.rideshare.controller;

import com.ankit.rideshare.dto.RideRequestDto;
import com.ankit.rideshare.dto.RideResponse;
import com.ankit.rideshare.entity.Ride;
import com.ankit.rideshare.entity.RideStatus;
import com.ankit.rideshare.service.RideMapper;
import com.ankit.rideshare.service.RideService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@RestController
@RequestMapping("/api/rides")
public class RideController {

    private final com.ankit.rideshare.service.PricingService pricingService;
    private final RideService rideService;
    private final RideMapper rideMapper;

    public RideController(RideService rideService, RideMapper rideMapper, com.ankit.rideshare.service.PricingService pricingService) {
        this.pricingService = pricingService;
        this.rideService = rideService;
        this.rideMapper = rideMapper;
    }

    @PostMapping("/estimate")
    public com.ankit.rideshare.service.FareBreakdown estimate(@jakarta.validation.Valid @RequestBody RideRequestDto request) {
        return pricingService.breakdown(request.pickupLat(), request.pickupLng(), request.dropLat(), request.dropLng());
    }

    @PostMapping
    public RideResponse requestRide(@AuthenticationPrincipal Long riderId,
                                    @jakarta.validation.Valid @RequestBody RideRequestDto request) {
        Ride ride = rideService.requestRide(
                riderId,
                request.pickupLat(),
                request.pickupLng(),
                request.dropLat(),
                request.dropLng(),
                request.pickupName(),
                request.dropName()
        );
        return rideMapper.toResponse(ride, riderId);
    }

    public record StartRequest(String otp) {}

    @PatchMapping("/{rideId}/status")
    public RideResponse updateStatus(@AuthenticationPrincipal Long userId,
                                     @PathVariable Long rideId,
                                     @RequestParam RideStatus target,
                                     @RequestBody(required = false) StartRequest request) {
        return rideMapper.toResponse(rideService.updateStatus(rideId, target, userId,
                request == null ? null : request.otp()), userId);
    }

    @GetMapping("/active")
    public ResponseEntity<RideResponse> getActiveRide(@AuthenticationPrincipal Long userId) {
        Optional<Ride> ride = rideService.getActiveRide(userId);
        if (ride.isPresent()) {
            return ResponseEntity.ok(rideMapper.toResponse(ride.get(), userId));
        }
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{rideId}")
    public RideResponse getRide(@AuthenticationPrincipal Long userId, @PathVariable Long rideId) {
        return rideMapper.toResponse(rideService.getRide(rideId, userId), userId);
    }
}