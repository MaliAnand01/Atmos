package com.itvedant.atmos.Service;

import com.itvedant.atmos.Entity.User;
import com.itvedant.atmos.Repo.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final com.itvedant.atmos.Repo.BookingRepository bookingRepository;
    private final com.itvedant.atmos.Repo.EventRepository eventRepository;
    private final NotificationService notificationService;
    private final OTPService otpService;
    private final EmailService emailService;
    private final EventService eventService;
    private final BookingService bookingService;
    private final com.itvedant.atmos.Repo.WishlistRepository wishlistRepository;
    private final com.itvedant.atmos.Repo.NotificationRepository notificationRepository;

    public com.itvedant.atmos.DTO.UserResponseDTO mapToResponse(User user) {
        com.itvedant.atmos.DTO.UserResponseDTO dto = new com.itvedant.atmos.DTO.UserResponseDTO();
        dto.setId(user.getId());
        dto.setUsername(user.getUsername());
        dto.setEmail(user.getEmail());
        dto.setRole(user.getRole());
        dto.setPhone(user.getPhone());
        dto.setOrganizationName(user.getOrganizationName());
        dto.setPanGstin(user.getPanGstin());
        dto.setOrganizerStatus(user.getOrganizerStatus());
        dto.setVerified(user.getVerified());
        return dto;
    }

    // Saves the user with an encoded password
    public User registerUser(User user) {
        if (user == null) {
            throw new RuntimeException("User data must not be null");
        }
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        if (user.getRole() == null || user.getRole().isBlank()) {
            user.setRole("ROLE_USER");
        }
        return userRepository.save(Objects.requireNonNull(user));
    }

    public boolean emailTaken(String email) {
        return userRepository.findByEmail(email).isPresent();
    }

    // The account already exists at this point, so a failed email must not look like a failed sign-up
    public boolean trySendOtp(User user) {
        try {
            otpService.generateAndSendOTP(user, false);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public boolean verifyOtp(Long userId, String otp) {
        if (userId == null) throw new RuntimeException("User ID must not be null");
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        boolean newAccount = !Boolean.TRUE.equals(user.getVerified());
        if (!otpService.verifyOTP(user, otp)) return false;
        if (newAccount && "PENDING".equals(user.getOrganizerStatus())) {
            String name = user.getOrganizationName() == null || user.getOrganizationName().isBlank()
                    ? user.getUsername() : user.getOrganizationName();
            userRepository.findByRole("ROLE_ADMIN").forEach(admin -> notificationService.createNotification(
                    admin.getId(), name + " wants to become an organizer.", "REQUEST"));
        }
        return true;
    }

    public void resendOtp(Long userId) {
        if (userId == null) throw new RuntimeException("User ID must not be null");
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        otpService.generateAndSendOTP(user, false);
    }

    public void sendPasswordResetOtp(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Email not found."));
        otpService.generateAndSendOTP(user, true);
    }

    public void resetPassword(String email, String otp, String newPassword) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Email not found."));
        if (!otpService.verifyOTP(user, otp)) {
            throw new RuntimeException("Invalid or expired OTP.");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    // Authenticates by email and bcrypt password match; returns null on failure
    public User login(String email, String password) {
        Optional<User> userOpt = userRepository.findByEmail(email);
        if (userOpt.isEmpty())
            return null;
        User user = userOpt.get();
        if (!passwordEncoder.matches(password, user.getPassword()))
            return null;
        return user;
    }

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    public Optional<User> getUserById(Long id) {
        if (id == null)
            return Optional.empty();
        return userRepository.findById(id);
    }

    // Applies partial field updates; requires current password when changing password
    public User updateUser(Long id, User updates) {
        if (id == null) {
            throw new RuntimeException("User ID must not be null");
        }
        User existing = userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (updates.getUsername() != null && !updates.getUsername().isBlank()) {
            existing.setUsername(updates.getUsername());
        }
        if (updates.getEmail() != null && !updates.getEmail().isBlank()) {
            if (!updates.getEmail().equals(existing.getEmail()) && emailTaken(updates.getEmail())) {
                throw new RuntimeException("This email already has an account.");
            }
            existing.setEmail(updates.getEmail());
        }
        if (updates.getPassword() != null && !updates.getPassword().isBlank()) {
            if (updates.getCurrentPassword() == null || !passwordEncoder.matches(updates.getCurrentPassword(), existing.getPassword())) {
                throw new RuntimeException("Current password provided is incorrect.");
            }
            existing.setPassword(passwordEncoder.encode(updates.getPassword()));
        }
        if (updates.getPhone() != null) {
            existing.setPhone(updates.getPhone());
        }
        if (updates.getOrganizationName() != null) {
            existing.setOrganizationName(updates.getOrganizationName());
        }
        if (updates.getPanGstin() != null) {
            existing.setPanGstin(updates.getPanGstin());
        }
        boolean approved = "APPROVED".equals(updates.getOrganizerStatus())
                && "ROLE_ORGANIZER".equals(existing.getRole()) && !"APPROVED".equals(existing.getOrganizerStatus());
        if (updates.getOrganizerStatus() != null) {
            existing.setOrganizerStatus(updates.getOrganizerStatus());
        }
        User saved = userRepository.save(Objects.requireNonNull(existing));
        if (approved) announceApproval(saved);
        return saved;
    }

    // Approves an organizer and sends them an in-app notification
    public User approveOrganizer(Long id) {
        if (id == null) throw new RuntimeException("ID must not be null");
        User user = userRepository.findById(Objects.requireNonNull(id))
                .orElseThrow(() -> new RuntimeException("User not found"));
        if (!"ROLE_ORGANIZER".equals(user.getRole())) {
            throw new RuntimeException("User is not an organizer");
        }
        if ("APPROVED".equals(user.getOrganizerStatus())) return user;
        user.setOrganizerStatus("APPROVED");
        User saved = userRepository.save(user);
        announceApproval(saved);
        return saved;
    }

    private void announceApproval(User user) {
        notificationService.createNotification(user.getId(),
            "Your organizer account is approved. You can now create events.", "APPROVAL");
        emailService.sendOrganizerApprovedEmail(user.getEmail(), user.getUsername());
    }

    // Deletes everything that belongs to the user before removing the account
    @org.springframework.transaction.annotation.Transactional
    public void deleteUser(Long id) {
        if (id == null) return;
        bookingService.cancelAllForUser(id);
        bookingRepository.deleteByUserId(id);
        wishlistRepository.deleteByUserId(id);
        notificationRepository.deleteByUserId(id);
        eventRepository.findByOrganizerId(id).forEach(event -> eventService.deleteEvent(event.getId()));
        userRepository.deleteById(Objects.requireNonNull(id));
    }
}