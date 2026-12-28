package com.ankit.rideshare.service;

import com.ankit.rideshare.entity.Ride;
import com.ankit.rideshare.entity.RideStatus;
import com.ankit.rideshare.exception.InvalidRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Locale;

@Component
public class RideStartCode {
    private final SecretKeySpec key;

    public RideStartCode(@Value("${jwt.secret}") String secret) {
        key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    // Derive the same code after a restart without storing a readable OTP in the database.
    private String code(Ride ride) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            String input = "rideshare:start:v1:" + ride.getId() + ":" + ride.getRiderId()
                    + ":" + ride.getDriverId();
            int value = ByteBuffer.wrap(mac.doFinal(input.getBytes(StandardCharsets.UTF_8))).getInt();
            return String.format(Locale.ROOT, "%06d", Integer.remainderUnsigned(value, 1_000_000));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Ride verification unavailable", e);
        }
    }

    public String forViewer(Ride ride, Long viewer) {
        if (!ride.getRiderId().equals(viewer) || ride.getDriverId() == null) return null;
        return switch (ride.getStatus()) {
            case ACCEPTED, DRIVER_ARRIVED -> code(ride);
            default -> null;
        };
    }

    public void verify(Ride ride, String input) {
        if (ride.getStatus() != RideStatus.DRIVER_ARRIVED) {
            throw new IllegalStateException("Confirm arrival before starting this ride");
        }
        Instant now = Instant.now();
        if (ride.getStartBlockedUntil() != null && ride.getStartBlockedUntil().isAfter(now)) {
            throw new InvalidRequestException("Too many attempts. Try again in one minute.");
        }
        if (input == null || !input.matches("[0-9]{6}")) {
            throw new InvalidRequestException("Enter the rider's six-digit start code");
        }
        if (!code(ride).equals(input)) {
            int failures = ride.getStartFailures() == null ? 1 : ride.getStartFailures() + 1;
            if (failures >= 5) {
                ride.setStartFailures(0);
                ride.setStartBlockedUntil(now.plusSeconds(60));
                throw new InvalidRequestException("Too many attempts. Try again in one minute.");
            }
            ride.setStartFailures(failures);
            throw new InvalidRequestException("Incorrect start code. Check with the rider.");
        }
        ride.setStartFailures(null);
        ride.setStartBlockedUntil(null);
    }
}
