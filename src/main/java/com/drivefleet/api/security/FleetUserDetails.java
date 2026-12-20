package com.drivefleet.api.security;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;

@Getter
@AllArgsConstructor
public class FleetUserDetails implements UserDetails {

    private final Long id;
    private final String username;
    private final String password;
    private final Long companyId;
    private final boolean enabled;
    /** Locked for a while after too many wrong passwords (see {@link LoginAttempts}). */
    private final boolean locked;
    private final Collection<? extends GrantedAuthority> authorities;

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return !locked;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    public FleetPrincipal toPrincipal(Long driverId) {
        return new FleetPrincipal(id, username, companyId, driverId);
    }
}
