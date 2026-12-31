package com.bfhotel.hotel.security;

import org.springframework.security.core.Authentication;

public final class StaffRoles {
    private StaffRoles() {}

    public static boolean isManager(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_MANAGER".equals(a.getAuthority()));
    }
}
