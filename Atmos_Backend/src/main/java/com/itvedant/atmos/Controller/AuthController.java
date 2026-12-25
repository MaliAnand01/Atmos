package com.itvedant.atmos.Controller;

import com.itvedant.atmos.Entity.User;
import com.itvedant.atmos.Service.UserService;
import com.itvedant.atmos.DTO.UserRequestDTO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import com.itvedant.atmos.security.JwtUtil;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;
    private final JwtUtil jwtUtil;

    // Registers a new user and sends an email OTP for verification
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody UserRequestDTO body) {
        try {
            String role = body.getRole() != null ? body.getRole() : "ROLE_USER";

            // Only these two roles can be chosen at sign-up; admin cannot
            if (!"ROLE_ORGANIZER".equals(role)) {
                role = "ROLE_USER";
            }

            if (body.getUsername() == null || body.getEmail() == null || body.getPassword() == null) {
                return ResponseEntity.badRequest().body(Map.of("error", "Username, email and password are required."));
            }

            User user = new User();
            user.setUsername(body.getUsername());
            user.setEmail(body.getEmail());
            user.setPassword(body.getPassword());
            user.setRole(role);
            user.setPhone(body.getPhone());
            user.setOrganizationName(body.getOrganizationName());
            user.setPanGstin(body.getPanGstin());

            if ("ROLE_ORGANIZER".equalsIgnoreCase(role)) {
                user.setOrganizerStatus("PENDING");
            }

            if (userService.emailTaken(body.getEmail())) {
                return ResponseEntity.status(409).body(Map.of("error", "This email already has an account. Please log in."));
            }

            // No token yet: that comes with the first login after the email is verified
            User saved = userService.registerUser(user);
            boolean emailSent = userService.trySendOtp(saved);
            com.itvedant.atmos.DTO.UserResponseDTO response = userService.mapToResponse(saved);
            response.setEmailSent(emailSent);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            String msg = e.getMessage();
            return ResponseEntity.badRequest().body(Map.of("error", msg != null ? msg : "Registration failed."));
        }
    }

    // Validates credentials and returns a JWT
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body) {
        String email    = body.get("email");
        String password = body.get("password");

        if (email == null || password == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Email and password are required."));
        }

        User user = userService.login(email, password);
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Invalid email or password."));
        }

        com.itvedant.atmos.DTO.UserResponseDTO response = userService.mapToResponse(user);
        if (!Boolean.FALSE.equals(user.getVerified())) {
            response.setToken(jwtUtil.generateToken(user.getEmail(), user.getRole(), user.getId()));
        }
        return ResponseEntity.ok(response);
    }

    // Verifies the email OTP and marks account as verified
    @PostMapping("/verify-otp")
    public ResponseEntity<?> verifyOtp(@RequestBody Map<String, String> body) {
        try {
            Long userId = Long.parseLong(body.get("userId"));
            String otp = body.get("otp");
            boolean success = userService.verifyOtp(userId, otp);
            if (success) {
                return ResponseEntity.ok(Map.of("message", "Account verified successfully."));
            } else {
                return ResponseEntity.status(400).body(Map.of("error", "Invalid or expired OTP."));
            }
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // Sends a fresh OTP to the user's email
    @PostMapping("/resend-otp")
    public ResponseEntity<?> resendOtp(@RequestBody Map<String, String> body) {
        try {
            Long userId = Long.parseLong(body.get("userId"));
            userService.resendOtp(userId);
            return ResponseEntity.ok(Map.of("message", "New OTP sent to your email."));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // Sends a password-reset OTP to the given email
    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@RequestBody Map<String, String> body) {
        try {
            userService.sendPasswordResetOtp(body.get("email"));
            return ResponseEntity.ok(Map.of("message", "Password reset OTP sent to email."));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // Resets the password after OTP verification
    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody Map<String, String> body) {
        try {
            userService.resetPassword(body.get("email"), body.get("otp"), body.get("newPassword"));
            return ResponseEntity.ok(Map.of("message", "Password reset successfully."));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
