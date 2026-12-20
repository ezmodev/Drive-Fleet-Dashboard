package com.drivefleet.api.config;

import com.drivefleet.api.security.FleetPrincipal;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/**
 * Fills CREATED_BY / MODIFIED_BY with the id of the user making the request. The id comes from
 * the JWT, so no database lookup happens inside the persistence flush.
 */
public class AuditorAwareImp implements AuditorAware<Long> {

    @Override
    public Optional<Long> getCurrentAuditor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof FleetPrincipal principal) {
            return Optional.ofNullable(principal.id());
        }
        return Optional.empty();
    }
}
