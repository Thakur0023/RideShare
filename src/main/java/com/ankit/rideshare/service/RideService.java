package com.ankit.rideshare.service;

import com.ankit.rideshare.entity.DriverProfile;
import com.ankit.rideshare.entity.Ride;
import com.ankit.rideshare.entity.RideStatus;
import com.ankit.rideshare.entity.RideStatusHistory;
import com.ankit.rideshare.exception.ForbiddenActionException;
import com.ankit.rideshare.exception.RideNotFoundException;
import com.ankit.rideshare.repository.DriverProfileRepository;
import com.ankit.rideshare.repository.RideRepository;
import com.ankit.rideshare.repository.RideStatusHistoryRepository;
import com.ankit.rideshare.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class RideService {

    private final RideRepository rideRepository;
    private final RideStatusHistoryRepository historyRepository;
    private final RideMatchingService matchingService;
    private final PricingService pricingService;
    private final DriverProfileRepository driverProfileRepository;

    private final UserRepository userRepository;

    private final RideStartCode startCode;

    public RideService(UserRepository userRepository, RideStartCode startCode,
                       RideRepository rideRepository,
                       RideStatusHistoryRepository historyRepository,
                       RideMatchingService matchingService,
                       PricingService pricingService,
                       DriverProfileRepository driverProfileRepository) {
        this.startCode = startCode;
        this.userRepository = userRepository;
        this.rideRepository = rideRepository;
        this.historyRepository = historyRepository;
        this.matchingService = matchingService;
        this.pricingService = pricingService;
        this.driverProfileRepository = driverProfileRepository;
    }

    private void changeStatus(Ride ride, RideStatus target) {
        if (!ride.getStatus().canTransitionTo(target)) {
            throw new IllegalStateException("Cannot move ride from " + ride.getStatus() + " to " + target);
        }
        ride.setStatus(target);
        rideRepository.save(ride);
        historyRepository.save(RideStatusHistory.builder()
                .rideId(ride.getId())
                .status(target)
                .build());
    }

    @Transactional
    public Ride requestRide(Long riderId, double pickupLat, double pickupLng,
                            double dropLat, double dropLng,
                            String pickupName, String dropName) {
        // Serialize bookings for this rider before reading their active trip.
        userRepository.findLockedById(riderId).orElseThrow(() -> new ForbiddenActionException("Unknown rider"));
        if (rideRepository.findFirstByRiderIdAndStatusInOrderByRequestedAtDesc(riderId, ACTIVE_STATUSES).isPresent()) {
            throw new IllegalStateException("Finish or cancel your current ride first");
        }
        FareBreakdown fare = pricingService.breakdown(pickupLat, pickupLng, dropLat, dropLng);

        Ride ride = Ride.builder()
                .riderId(riderId)
                .pickupLat(pickupLat)
                .pickupLng(pickupLng)
                .dropLat(dropLat)
                .dropLng(dropLng)
                .pickupName(clean(pickupName))
                .dropName(clean(dropName))
                .estimatedFare(fare.total())
                .baseFare(fare.baseFare())
                .distanceKm(fare.distanceKm())
                .perKmRate(fare.perKmRate())
                .surgeMultiplier(fare.surgeMultiplier())
                .status(RideStatus.REQUESTED)
                .build();
        ride = rideRepository.save(ride);

        historyRepository.save(RideStatusHistory.builder()
                .rideId(ride.getId())
                .status(RideStatus.REQUESTED)
                .build());

        Optional<DriverProfile> driver = matchingService.assignNearestDriver(pickupLat, pickupLng);

        if (driver.isPresent()) {
            ride.setDriverId(driver.get().getUserId());
            changeStatus(ride, RideStatus.ACCEPTED);
        } else {
            changeStatus(ride, RideStatus.NO_DRIVER_FOUND);
        }
        return ride;
    }

    private String clean(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String trimmed = name.trim();
        return trimmed.length() > 255 ? trimmed.substring(0, 255) : trimmed;
    }

    // Persist the failed attempt counter even when a start code is rejected.
    @Transactional(noRollbackFor = com.ankit.rideshare.exception.InvalidRequestException.class)
    public Ride updateStatus(Long rideId, RideStatus target, Long userId, String otp) {
        Ride ride = rideRepository.findLockedById(rideId)
                .orElseThrow(() -> new RideNotFoundException(rideId));

        boolean isRider = ride.getRiderId().equals(userId);
        boolean isDriver = ride.getDriverId() != null && ride.getDriverId().equals(userId);

        if(!isRider && !isDriver) {
            throw new ForbiddenActionException("You are not part of this ride");
        }
        if(target != RideStatus.CANCELLED && !isDriver) {
            throw new ForbiddenActionException("Only the assigned driver can set status " + target);
        }
        if (target == RideStatus.IN_PROGRESS) startCode.verify(ride, otp);
        changeStatus(ride, target);

        if (target == RideStatus.COMPLETED) {
            ride.setCompletedAt(Instant.now());
            ride.setFinalFare(ride.getEstimatedFare());
            rideRepository.save(ride);
        }
        if ((target == RideStatus.COMPLETED || target == RideStatus.CANCELLED) && ride.getDriverId() != null) {
            driverProfileRepository.releaseDriver(ride.getDriverId());
        }
        return ride;
    }

    private static final List<RideStatus> ACTIVE_STATUSES =
            List.of(RideStatus.ACCEPTED, RideStatus.DRIVER_ARRIVED, RideStatus.IN_PROGRESS);

    @Transactional(readOnly = true)
    public Ride getRide(Long rideId, Long userId) {
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new RideNotFoundException(rideId));
        boolean isRider = userId.equals(ride.getRiderId());
        boolean isDriver = userId.equals(ride.getDriverId());
        if (!isRider && !isDriver) {
            throw new ForbiddenActionException("You are not part of this ride");
        }
        return ride;
    }

    @Transactional(readOnly = true)
    public Optional<Ride> getActiveRide(Long userId) {
        Optional<Ride> asRider =
                rideRepository.findFirstByRiderIdAndStatusInOrderByRequestedAtDesc(userId, ACTIVE_STATUSES);
        if (asRider.isPresent()) {
            return asRider;
        }
        return rideRepository.findFirstByDriverIdAndStatusInOrderByRequestedAtDesc(userId, ACTIVE_STATUSES);
    }
}