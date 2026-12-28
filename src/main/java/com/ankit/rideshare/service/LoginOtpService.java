package com.ankit.rideshare.service;

import com.ankit.rideshare.dto.LoginResponse;
import com.ankit.rideshare.dto.UserResponse;
import com.ankit.rideshare.dto.VerifyRequest;
import com.ankit.rideshare.entity.User;
import com.ankit.rideshare.exception.InvalidCredentialsException;
import com.ankit.rideshare.exception.InvalidRequestException;
import com.ankit.rideshare.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class LoginOtpService {
    private static final int RESEND_SECONDS = 300;
    private final SecureRandom random = new SecureRandom();
    private final UserRepository users;
    private final LoginSms sms;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public record Challenge(String challengeId, long retryAfterSeconds, String maskedPhone) {}

    public LoginOtpService(UserRepository users, LoginSms sms, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.sms = sms;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @Transactional
    public Challenge send(long userId) {
        User user = users.findLockedById(userId).orElseThrow(InvalidCredentialsException::new);
        String number = LoginSms.destination(user.getPhone());
        String mask = "****" + number.substring(number.length() - 4);
        Instant now = Instant.now();
        if (user.getResendAt() != null && user.getResendAt().isAfter(now)) {
            long remaining = (Duration.between(now, user.getResendAt()).toMillis() + 999) / 1000;
            if (user.getChallengeId() == null) {
                throw new InvalidRequestException("Please wait " + remaining + " seconds before requesting another code");
            }
            return new Challenge(user.getChallengeId(), remaining, mask);
        }
        String otp = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        String id = UUID.randomUUID().toString();
        user.setChallengeId(id);
        user.setOtpHash(encoder.encode(id + otp));
        user.setOtpFailures(0);
        sms.send(number, otp);
        user.setResendAt(Instant.now().plusSeconds(RESEND_SECONDS));
        return new Challenge(id, RESEND_SECONDS, mask);
    }

    @Transactional(noRollbackFor = InvalidRequestException.class)
    public LoginResponse verify(VerifyRequest request) {
        User user = users.findLockedByChallengeId(request.challengeId())
                .orElseThrow(() -> new InvalidRequestException("Invalid or expired login code"));
        if (!user.getResendAt().isAfter(Instant.now())) {
            throw new InvalidRequestException("Code expired. Request a new code.");
        }
        if (user.getOtpFailures() >= 5) {
            throw new InvalidRequestException("Too many attempts. Wait for a new code.");
        }
        if (!encoder.matches(request.challengeId() + request.otp(), user.getOtpHash())) {
            user.setOtpFailures(user.getOtpFailures() + 1);
            throw new InvalidRequestException("Incorrect login code");
        }
        user.setOtpHash(null);
        user.setChallengeId(null);
        user.setOtpFailures(null);
        return new LoginResponse(jwt.generateToken(user), UserResponse.from(user));
    }
}
