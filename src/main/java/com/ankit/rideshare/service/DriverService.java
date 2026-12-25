package com.ankit.rideshare.service;

import com.ankit.rideshare.dto.DriverStatusResponse;
import com.ankit.rideshare.entity.DriverProfile;
import com.ankit.rideshare.entity.RideStatus;
import com.ankit.rideshare.entity.User;
import com.ankit.rideshare.exception.DriverNotFoundException;
import com.ankit.rideshare.repository.DriverProfileRepository;
import com.ankit.rideshare.repository.RideRepository;
import com.ankit.rideshare.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class DriverService {

    private static final List<RideStatus> ACTIVE_STATUSES =
            List.of(RideStatus.ACCEPTED, RideStatus.DRIVER_ARRIVED, RideStatus.IN_PROGRESS);

    private final DriverProfileRepository driverProfileRepository;
    private final UserRepository userRepository;
    private final RideRepository rideRepository;

    public DriverService(DriverProfileRepository driverProfileRepository,
                         UserRepository userRepository,
                         RideRepository rideRepository) {
        this.driverProfileRepository = driverProfileRepository;
        this.userRepository = userRepository;
        this.rideRepository = rideRepository;
    }

    @Transactional
    public void updateLocation(Long driverId, double lat, double lng) {
        int updated = driverProfileRepository.updateLocation(driverId, lat, lng, Instant.now());
        if (updated == 0) {
            throw new DriverNotFoundException(driverId);
        }
    }

    @Transactional(readOnly = true)
    public DriverStatusResponse getStatus(Long driverId) {
        DriverProfile profile = driverProfileRepository.findById(driverId)
                .orElseThrow(() -> new DriverNotFoundException(driverId));
        String name = userRepository.findById(driverId).map(User::getName).orElse(null);
        return new DriverStatusResponse(
                name,
                profile.getVehicleType(),
                profile.isAvailable(),
                profile.getCurrentLat(),
                profile.getCurrentLng()
        );
    }

    @Transactional
    public void setAvailability(Long driverId, boolean available) {
        if (driverProfileRepository.findLockedByUserId(driverId).isEmpty()) {
            throw new DriverNotFoundException(driverId);
        }
        boolean onRide = rideRepository
                .findFirstByDriverIdAndStatusInOrderByRequestedAtDesc(driverId, ACTIVE_STATUSES)
                .isPresent();
        if (onRide) {
            // otherwise the driver could be matched to a second ride while on this one
            throw new IllegalStateException("Finish your current ride first");
        }
        driverProfileRepository.setAvailability(driverId, available);
    }
}