package com.itvedant.atmos.Entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "users")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Username is required")
    @Column(nullable = false) // a full name, so two people may share it
    private String username;

    @Email
    @NotBlank(message = "Email is required")
    @Column(unique = true, nullable = false)
    private String email;

    @NotBlank(message = "Password is required")
    @Column(nullable = false)
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    private String password;

    private String role;
    
    private String phone;
    private String organizationName;
    private String panGstin;

    @Builder.Default
    @Column(nullable = false)
    private String organizerStatus = "APPROVED"; 

    // Never sent to the browser: bookings include the user, and organizers can read those
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String otp;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private LocalDateTime otpExpiry;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Integer otpAttempts;
    @Builder.Default
    private Boolean verified = false;

    @Transient
    private String currentPassword;
}