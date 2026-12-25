package com.ankit.rideshare.repository;

import com.ankit.rideshare.entity.Ride;
import com.ankit.rideshare.entity.RideStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RideRepository extends JpaRepository<Ride, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    java.util.Optional<Ride> findLockedById(Long id);


    List<Ride> findByRiderIdOrderByRequestedAtDesc(Long riderId);

    Optional<Ride> findFirstByRiderIdAndStatusInOrderByRequestedAtDesc(Long riderId, Collection<RideStatus> statuses);
    Optional<Ride> findFirstByDriverIdAndStatusInOrderByRequestedAtDesc(Long driverId, Collection<RideStatus> statuses);
}

