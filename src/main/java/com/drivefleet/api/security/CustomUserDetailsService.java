package com.drivefleet.api.security;

import com.drivefleet.api.dao.usermanagement.UserDao;
import com.drivefleet.api.entity.usermanagement.Users;
import com.drivefleet.api.enums.UserStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Loads users by email or username. Soft-deleted users are treated as unknown; disabled or
 * inactive users are returned as not enabled so the provider rejects them. NEW_REGISTER users may
 * sign in, but only to replace their temporary password.
 */
@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserDao userDao;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String login) throws UsernameNotFoundException {
        Users user = userDao.findFirstByEmailIgnoreCaseOrUsernameIgnoreCase(login, login)
                .filter(u -> !u.isSoftDeleted())
                .orElseThrow(() -> new UsernameNotFoundException(login));
        List<GrantedAuthority> authorities = AccountAuthorities.of(user);
        boolean enabled = !user.isDisabled() && user.getUserStatus().canSignIn();
        boolean locked = user.getUserStatus() == UserStatus.LOCKED || LoginAttempts.isLocked(user.getLockedUntil());
        Long companyId = user.getCompany() == null ? null : user.getCompany().getId();
        return new FleetUserDetails(user.getId(), user.getUsername(), user.getPassword(), companyId, enabled, locked, authorities);
    }
}
