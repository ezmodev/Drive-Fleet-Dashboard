package com.drivefleet.api.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Multi-tenant access: every company-owned record is read and written through the company id in the caller's
 * token, never one sent in the request, so one company can never reach another company's data.
 */
@Component
public class TenantService {

    public FleetPrincipal principal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof FleetPrincipal principal)) {
            throw new AccessDeniedException("Not authenticated");
        }
        return principal;
    }

    public boolean hasRole(String role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> ("ROLE_" + role).equals(authority.getAuthority()));
    }

    /** The caller's company. Platform admins have none and cannot use company endpoints. */
    public Long companyId() {
        Long companyId = principal().companyId();
        if (companyId == null) {
            throw new AccessDeniedException("No company");
        }
        return companyId;
    }

    /** The driver record of a driver-app caller. */
    public Long driverId() {
        Long driverId = principal().driverId();
        if (driverId == null) {
            throw new AccessDeniedException("Not a driver");
        }
        return driverId;
    }
}
