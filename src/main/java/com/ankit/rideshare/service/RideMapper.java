package com.ankit.rideshare.service;

import com.ankit.rideshare.dto.FareDetails;
import com.ankit.rideshare.dto.RideResponse;
import com.ankit.rideshare.entity.Ride;
import com.ankit.rideshare.entity.User;
import com.ankit.rideshare.repository.UserRepository;
import org.springframework.stereotype.Component;

@Component
public class RideMapper {

    private final UserRepository userRepository;

    private final RideStartCode startCode;

    public RideMapper(UserRepository userRepository, RideStartCode startCode) {
        this.startCode = startCode;
        this.userRepository = userRepository;
    }

    public RideResponse toResponse(Ride ride, Long viewer) {
        return new RideResponse(
                ride.getId(),
                ride.getRiderId(),
                nameOf(ride.getRiderId()),
                ride.getDriverId(),
                nameOf(ride.getDriverId()),
                ride.getPickupName(),
                ride.getDropName(),
                ride.getPickupLat(),
                ride.getPickupLng(),
                ride.getDropLat(),
                ride.getDropLng(),
                ride.getStatus().name(),
                ride.getEstimatedFare(),
                ride.getFinalFare(),
                ride.getRequestedAt(),
                ride.getCompletedAt(),
                startCode.forViewer(ride, viewer),
                fareOf(ride)
        );
    }

    private FareDetails fareOf(Ride ride) {
        // rides booked before this feature have no breakdown
        if (ride.getBaseFare() == null || ride.getDistanceKm() == null
                || ride.getPerKmRate() == null || ride.getSurgeMultiplier() == null
                || ride.getEstimatedFare() == null) {
            return null;
        }
        double total = ride.getFinalFare() != null ? ride.getFinalFare() : ride.getEstimatedFare();
        double distanceCharge = Math.round((total - ride.getBaseFare()) * 100.0) / 100.0;
        return new FareDetails(
                ride.getBaseFare(),
                ride.getDistanceKm(),
                ride.getPerKmRate(),
                ride.getSurgeMultiplier(),
                distanceCharge,
                total
        );
    }

    private String nameOf(Long userId) {
        if (userId == null) {
            return null;
        }
        return userRepository.findById(userId).map(User::getName).orElse(null);
    }
}