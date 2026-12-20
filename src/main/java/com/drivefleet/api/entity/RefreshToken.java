package com.drivefleet.api.entity;

import com.drivefleet.api.base.BasicAuditing;
import com.drivefleet.api.entity.usermanagement.Users;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** Driver-app refresh token. Only its SHA-256 is stored; each use replaces it with a new one. */
@Setter
@Getter
@Entity
@Table(name = "REFRESH_TOKEN")
public class RefreshToken extends BasicAuditing<Long> {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "USER_ID", nullable = false)
    private Users user;

    @Column(name = "TOKEN_HASH", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "EXPIRES_AT", nullable = false)
    private Instant expiresAt;

    @Column(name = "REVOKED_AT")
    private Instant revokedAt;
}
