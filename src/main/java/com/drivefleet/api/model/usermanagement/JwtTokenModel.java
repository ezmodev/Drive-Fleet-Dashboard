package com.drivefleet.api.model.usermanagement;

import java.time.Instant;

/** Internal login/refresh result; the controller turns it into an HttpOnly cookie plus a {@link SessionModel}. */
public record JwtTokenModel(String token, Instant expiresAt, Long userId) {
}
