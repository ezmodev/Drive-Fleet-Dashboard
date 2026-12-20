package com.drivefleet.api.util;

import com.drivefleet.api.security.FleetPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenUtilTest {

    private static final SecretKey KEY = Keys.hmacShaKeyFor(
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
    private static final SecretKey OTHER_KEY = Keys.hmacShaKeyFor(
            "fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8));

    private final JwtTokenUtil util = new JwtTokenUtil(KEY, 60_000);

    private static Authentication authentication() {
        return UsernamePasswordAuthenticationToken.authenticated(
                new FleetPrincipal(7L, "ali", 3L, 11L), null,
                List.of(new SimpleGrantedAuthority("ROLE_DRIVER")));
    }

    @Test
    void tokenRoundTripKeepsUserCompanyDriverAndRoles() {
        String token = util.generateJWTToken(authentication());

        Claims claims = util.parseClaims(token);
        Authentication restored = util.toAuthentication(claims);

        assertThat(restored.getName()).isEqualTo("ali");
        assertThat(restored.getPrincipal()).isEqualTo(new FleetPrincipal(7L, "ali", 3L, 11L));
        assertThat(restored.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_DRIVER");
        assertThat(util.isTokenExpired(token)).isFalse();
    }

    @Test
    void aNewDeploymentEndsTheSessionsOfThePreviousOne() {
        JwtTokenUtil v1 = new JwtTokenUtil(KEY, 60_000, "commit-aaa");
        JwtTokenUtil v1Restarted = new JwtTokenUtil(KEY, 60_000, "commit-aaa");
        JwtTokenUtil v2 = new JwtTokenUtil(KEY, 60_000, "commit-bbb");
        String token = v1.generateJWTToken(authentication());

        assertThat(v1Restarted.isCurrentDeployment(v1Restarted.parseClaims(token))).isTrue();
        assertThat(v2.isCurrentDeployment(v2.parseClaims(token))).isFalse();
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String foreignToken = new JwtTokenUtil(OTHER_KEY, 60_000).generateJWTToken(authentication());

        assertThatThrownBy(() -> util.parseClaims(foreignToken)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsReportedAsExpired() throws InterruptedException {
        JwtTokenUtil shortLived = new JwtTokenUtil(KEY, 1);
        String token = shortLived.generateJWTToken(authentication());
        Thread.sleep(1_100); // JWT expiry has one-second precision

        assertThat(shortLived.isTokenExpired(token)).isTrue();
        assertThatThrownBy(() -> shortLived.parseClaims(token)).isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void unauthenticatedPrincipalCannotGetAToken() {
        Authentication anonymous = UsernamePasswordAuthenticationToken.unauthenticated("someone", "secret");

        assertThatThrownBy(() -> util.generateJWTToken(anonymous)).isInstanceOf(IllegalArgumentException.class);
    }
}
