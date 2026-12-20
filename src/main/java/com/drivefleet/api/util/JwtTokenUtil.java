package com.drivefleet.api.util;

import com.drivefleet.api.exception.GenerationJWTException;
import com.drivefleet.api.security.FleetPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * Issues and parses the API's JWTs. Tokens carry the user name (subject), user id, company id, roles and,
 * for the driver app, the driver id, so requests can be authorized without a database lookup.
 */
@Slf4j
@Component
public class JwtTokenUtil {

    /** Claim with the deployment the token was issued by: a new deployment signs dashboard users out. */
    public static final String CLAIM_DEPLOYMENT = "dep";

    private final SecretKey secretKey;
    private final long expirationTime;
    private final String deploymentId;

    public JwtTokenUtil(SecretKey jwtSecretKey, long expirationTime) {
        this(jwtSecretKey, expirationTime, null);
    }

    /**
     * deploymentId: the deployed version (e.g. the git commit), so a restart of the same version keeps sessions;
     * without one, every start of the server counts as a new deployment.
     */
    @Autowired
    public JwtTokenUtil(SecretKey jwtSecretKey, @Value("${expiration.time}") long expirationTime,
                        @Value("${app.session.deployment-id:}") String deploymentId) {
        if (expirationTime <= 0) {
            throw new IllegalStateException("JWT expiration time must be greater than zero.");
        }
        this.secretKey = jwtSecretKey;
        this.expirationTime = expirationTime;
        this.deploymentId = StringUtils.hasText(deploymentId) ? deploymentId.trim()
                : "start-" + java.util.UUID.randomUUID();
    }

    public long expirationMillis() {
        return expirationTime;
    }

    /** Whether the token was issued by this deployment. */
    public boolean isCurrentDeployment(Claims claims) {
        return deploymentId.equals(claims.get(CLAIM_DEPLOYMENT, String.class));
    }

    public String generateJWTToken(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof FleetPrincipal principal)) {
            throw new IllegalArgumentException("An authenticated FleetPrincipal is required to issue a token.");
        }
        Instant issuedAt = Instant.now();
        List<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(Objects::nonNull)
                .toList();
        try {
            var builder = Jwts.builder()
                    .setIssuer(FleetConstant.ISSUER)
                    .setSubject(principal.username())
                    .claim(FleetConstant.CLAIM_USER_ID, principal.id())
                    .claim(FleetConstant.CLAIM_COMPANY_ID, principal.companyId())
                    .claim(FleetConstant.ROLES, roles)
                    .claim(CLAIM_DEPLOYMENT, deploymentId)
                    .setIssuedAt(Date.from(issuedAt))
                    .setExpiration(Date.from(issuedAt.plusMillis(expirationTime)));
            if (principal.driverId() != null) {
                builder.claim(FleetConstant.CLAIM_DRIVER_ID, principal.driverId());
            }
            return builder.signWith(secretKey, SignatureAlgorithm.HS256).compact();
        } catch (JwtException ex) {
            throw new GenerationJWTException(FleetConstant.ERROR_GENERATING_JWT_TOKEN, ex);
        }
    }

    /** Parses and verifies a token; throws {@link JwtException} (incl. expired) if it is not valid. */
    public Claims parseClaims(String token) {
        if (!StringUtils.hasText(token)) {
            throw new IllegalArgumentException("JWT token must not be empty.");
        }
        return Jwts.parserBuilder()
                .setSigningKey(secretKey)
                .requireIssuer(FleetConstant.ISSUER)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    /** Rebuilds the authentication from verified claims. */
    public Authentication toAuthentication(Claims claims) {
        Long userId = toLong(claims.get(FleetConstant.CLAIM_USER_ID));
        Long companyId = toLong(claims.get(FleetConstant.CLAIM_COMPANY_ID));
        Long driverId = toLong(claims.get(FleetConstant.CLAIM_DRIVER_ID));
        Object rawRoles = claims.get(FleetConstant.ROLES);
        Collection<SimpleGrantedAuthority> authorities = rawRoles instanceof Collection<?> roles
                ? roles.stream().filter(Objects::nonNull).map(Object::toString)
                    .filter(StringUtils::hasText).map(SimpleGrantedAuthority::new).toList()
                : List.of();
        FleetPrincipal principal = new FleetPrincipal(userId, claims.getSubject(), companyId, driverId);
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities);
    }

    public boolean isTokenExpired(String token) {
        try {
            return parseClaims(token).getExpiration().before(new Date());
        } catch (ExpiredJwtException ex) {
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug(FleetConstant.ERROR_WHILE_CHECKING_TOKEN_EXPIRATION, ex.getMessage());
            throw new IllegalArgumentException(FleetConstant.INVALID_JWT_TOKEN, ex);
        }
    }

    private static Long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }
}
