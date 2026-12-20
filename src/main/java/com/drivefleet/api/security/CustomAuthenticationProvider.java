package com.drivefleet.api.security;

import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Checks the password and the account state, and returns an authentication whose principal is a
 * {@link FleetPrincipal}. The submitted password is not kept in the authentication.
 * Wrong passwords are counted per account; the {@value LoginAttempts#MAX_FAILED}rd in a row locks it.
 */
@RequiredArgsConstructor
public class CustomAuthenticationProvider implements AuthenticationProvider {

    private static final String INVALID_CREDENTIALS = "Invalid username or password";

    private final UserDetailsService userDetailsService;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttempts loginAttempts;

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String login = authentication.getName();
        Object credentials = authentication.getCredentials();
        if (login == null || credentials == null) {
            throw new BadCredentialsException(INVALID_CREDENTIALS);
        }
        FleetUserDetails userDetails;
        try {
            userDetails = (FleetUserDetails) userDetailsService.loadUserByUsername(login);
        } catch (UsernameNotFoundException ex) {
            // same message as a wrong password, so logins can't be used to probe for accounts
            throw new BadCredentialsException(INVALID_CREDENTIALS);
        }
        if (!userDetails.isAccountNonLocked()) {
            throw new LockedException(LoginAttempts.LOCKED_MESSAGE);
        }
        if (!passwordEncoder.matches(credentials.toString(), userDetails.getPassword())) {
            if (loginAttempts.recordFailure(userDetails.getId())) {
                throw new LockedException(LoginAttempts.LOCKED_MESSAGE);
            }
            throw new BadCredentialsException(INVALID_CREDENTIALS);
        }
        if (!userDetails.isEnabled()) {
            throw new DisabledException("This account is disabled");
        }
        loginAttempts.recordSuccess(userDetails.getId());
        return UsernamePasswordAuthenticationToken.authenticated(
                userDetails.toPrincipal(null), null, userDetails.getAuthorities());
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
