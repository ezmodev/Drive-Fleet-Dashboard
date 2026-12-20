package com.drivefleet.api.security;

import org.springframework.security.core.AuthenticatedPrincipal;

import java.io.Serializable;

/**
 * The authenticated user as carried in the JWT: user id, user name (the token subject), the company (tenant)
 * the user belongs to ({@code null} for platform administrators) and, in driver-app tokens, the driver id.
 */
public record FleetPrincipal(Long id, String username, Long companyId, Long driverId)
        implements AuthenticatedPrincipal, Serializable {

    @Override
    public String getName() {
        return username;
    }
}
