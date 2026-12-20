package com.drivefleet.api.model.usermanagement;

import java.time.Instant;
import java.util.List;

/**
 * What the browser gets after login/refresh: no token (it travels in an HttpOnly cookie) and only
 * the user fields the UI needs.
 */
public record SessionModel(Instant expiresAt, SessionUser user) {

    /** {@code mustChangePassword}: signed in with a temporary password and must set their own first. */
    public record SessionUser(Long id, String username, String fullName, List<String> roles,
                              Long companyId, String companyName, boolean mustChangePassword) {
    }
}
