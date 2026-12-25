package com.itvedant.atmos.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

// The signed-in user, as set by JwtAuthenticationFilter
public final class CurrentUser {

    private CurrentUser() {}

    public static Long id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Number id)) {
            throw new AccessDeniedException("Please log in first.");
        }
        return id.longValue();
    }

    public static boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    // Allows the owner of a record, or an admin
    public static void requireOwner(Long ownerId) {
        if (!id().equals(ownerId) && !isAdmin()) {
            throw new AccessDeniedException("You do not have permission to do this.");
        }
    }
}
