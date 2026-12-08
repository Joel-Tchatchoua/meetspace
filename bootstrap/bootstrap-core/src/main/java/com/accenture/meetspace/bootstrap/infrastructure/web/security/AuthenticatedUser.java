package com.accenture.meetspace.bootstrap.infrastructure.web.security;

import org.springframework.security.core.Authentication;

public final class AuthenticatedUser {

    public static final String ID_ATTRIBUTE = "authenticatedUserId";

    private static final String SERVICE_AUTHORITY = "ROLE_SERVICE";

    private AuthenticatedUser() {
    }

    public static boolean isService(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> SERVICE_AUTHORITY.equals(authority.getAuthority()));
    }
}
