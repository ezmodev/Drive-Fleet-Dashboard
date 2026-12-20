package com.drivefleet.api.security;

import com.drivefleet.api.entity.usermanagement.Users;
import com.drivefleet.api.enums.UserStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the authorities carried in a user's token: one "ROLE_x" per role, plus
 * {@link #PASSWORD_CHANGE_REQUIRED} while the account still uses its e-mailed temporary password.
 * That marker limits the token to the password-change endpoints (see JWTTokenValidatorFilter).
 */
public final class AccountAuthorities {

    public static final String PASSWORD_CHANGE_REQUIRED = "PASSWORD_CHANGE_REQUIRED";

    private AccountAuthorities() {
    }

    public static List<GrantedAuthority> of(Users user) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        user.getRoles().forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role.getName())));
        if (user.getUserStatus() == UserStatus.NEW_REGISTER) {
            authorities.add(new SimpleGrantedAuthority(PASSWORD_CHANGE_REQUIRED));
        }
        return authorities;
    }

    public static boolean mustChangePassword(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> PASSWORD_CHANGE_REQUIRED.equals(authority.getAuthority()));
    }
}
