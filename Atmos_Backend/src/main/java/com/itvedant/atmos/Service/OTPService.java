package com.itvedant.atmos.Service;

import com.itvedant.atmos.Entity.User;
import com.itvedant.atmos.Repo.UserRepository;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDateTime;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OTPService {

    private static final int VALID_MINUTES = 10;
    private static final int MAX_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;

    private final EmailService emailService;

    // Throws if the email could not be sent, so the caller can tell the user
    public void generateAndSendOTP(User user, boolean passwordReset) {
        LocalDateTime now = LocalDateTime.now();
        // One code a minute per account, so nobody can use up the daily email limit
        if (user.getOtpExpiry() != null && user.getOtpExpiry().isAfter(now.plusMinutes(VALID_MINUTES - 1))) {
            throw new RuntimeException("Please wait a minute before asking for another code.");
        }

        String otp = String.format("%06d", RANDOM.nextInt(1_000_000));
        user.setOtp(otp);
        user.setOtpExpiry(now.plusMinutes(VALID_MINUTES));
        user.setOtpAttempts(0);
        userRepository.save(user);

        try {
            emailService.sendOtpEmail(user.getEmail(), otp, passwordReset);
        } catch (RuntimeException e) {
            clear(user);
            throw e;
        }
    }

    public boolean verifyOTP(User user, String inputOtp) {
        if (user.getOtp() == null || user.getOtpExpiry() == null || user.getOtpExpiry().isBefore(LocalDateTime.now())) {
            return false;
        }
        if (!user.getOtp().equals(inputOtp)) {
            int attempts = (user.getOtpAttempts() == null ? 0 : user.getOtpAttempts()) + 1;
            user.setOtpAttempts(attempts);
            // Too many wrong guesses: this code stops working and a new one is needed
            if (attempts >= MAX_ATTEMPTS) user.setOtp(null);
            userRepository.save(user);
            return false;
        }
        user.setVerified(true);
        clear(user);
        return true;
    }

    private void clear(User user) {
        user.setOtp(null);
        user.setOtpExpiry(null);
        user.setOtpAttempts(0);
        userRepository.save(user);
    }
}
