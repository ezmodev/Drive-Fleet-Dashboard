package com.drivefleet.api.security.filter;

import com.drivefleet.api.security.AccountAuthorities;
import com.drivefleet.api.security.AuthCookies;
import com.drivefleet.api.security.ErrorResponseModel;
import com.drivefleet.api.security.FleetPrincipal;
import com.drivefleet.api.util.FleetConstant;
import com.drivefleet.api.util.JwtTokenUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * Authenticates requests carrying "Authorization: Bearer &lt;jwt&gt;" (driver app, Swagger) or the dashboard's
 * HttpOnly cookie. Requests without a token continue unauthenticated (protected endpoints then get 401 from the
 * entry point); a present but invalid or expired token is rejected immediately with 401. A token issued for a
 * temporary password only reaches {@link #PASSWORD_CHANGE_PATHS}; anything else gets 403 PASSWORD_CHANGE_REQUIRED.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JWTTokenValidatorFilter extends OncePerRequestFilter {

    public static final String TOKEN_EXPIRED_MESSAGE = "JWT token has expired.";
    public static final String SESSION_ENDED_BY_UPDATE = "SESSION_ENDED_BY_UPDATE";
    public static final String PASSWORD_CHANGE_REQUIRED_MESSAGE = "PASSWORD_CHANGE_REQUIRED";

    /** All a user with a temporary password may call until they set their own password. */
    private static final Set<String> PASSWORD_CHANGE_PATHS = Set.of(
            "/api/v1/auth/me", "/api/v1/auth/change-password", "/api/v1/auth/refresh");

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    /** Public auth endpoints ignore any (possibly stale) token. */
    private static final Set<String> UNFILTERED_PATHS = Set.of(
            "/api/v1/auth/login", "/api/v1/auth/logout", "/api/v1/auth/register",
            "/api/v1/auth/driver/login", "/api/v1/auth/driver/refresh");

    private final JwtTokenUtil jwtTokenUtil;
    private final ObjectMapper objectMapper;
    private final AuthCookies authCookies;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(FleetConstant.JWT_HEADER);
        String jwt;
        boolean fromCookie = false;
        if (StringUtils.hasText(header) && header.startsWith(FleetConstant.BEARER_PREFIX)) {
            jwt = header.substring(FleetConstant.BEARER_PREFIX.length()).trim();
        } else {
            jwt = authCookies.read(request).orElse(null);
            if (jwt == null) {
                filterChain.doFilter(request, response);
                return;
            }
            fromCookie = true;
            // CSRF guard: a cookie-authenticated write must carry a custom header, which other
            // sites cannot add without passing the CORS check.
            if (!SAFE_METHODS.contains(request.getMethod()) && !StringUtils.hasText(request.getHeader(AuthCookies.CSRF_HEADER))) {
                writeError(request, response, HttpStatus.FORBIDDEN, "Missing " + AuthCookies.CSRF_HEADER + " header");
                return;
            }
        }
        try {
            Claims claims = jwtTokenUtil.parseClaims(jwt);
            if (!StringUtils.hasText(claims.getSubject())) {
                writeError(request, response, HttpStatus.UNAUTHORIZED, "JWT token does not contain a valid subject.");
                return;
            }
            // A new version signs dashboard users out. Driver apps keep going: they renew with their refresh token.
            if (fromCookie && !jwtTokenUtil.isCurrentDeployment(claims)) {
                writeError(request, response, HttpStatus.UNAUTHORIZED, SESSION_ENDED_BY_UPDATE);
                return;
            }
            Authentication authentication = jwtTokenUtil.toAuthentication(claims);
            if (AccountAuthorities.mustChangePassword(authentication)
                    && !PASSWORD_CHANGE_PATHS.contains(request.getServletPath())) {
                writeError(request, response, HttpStatus.FORBIDDEN, PASSWORD_CHANGE_REQUIRED_MESSAGE);
                return;
            }
            if (!(authentication.getPrincipal() instanceof FleetPrincipal)) {
                writeError(request, response, HttpStatus.UNAUTHORIZED, FleetConstant.INVALID_JWT_TOKEN);
                return;
            }
            ((AbstractAuthenticationToken) authentication)
                    .setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (ExpiredJwtException ex) {
            SecurityContextHolder.clearContext();
            writeError(request, response, HttpStatus.UNAUTHORIZED, TOKEN_EXPIRED_MESSAGE);
            return;
        } catch (JwtException | IllegalArgumentException ex) {
            SecurityContextHolder.clearContext();
            log.debug("Invalid JWT token: {}", ex.getMessage());
            writeError(request, response, HttpStatus.UNAUTHORIZED, FleetConstant.INVALID_JWT_TOKEN);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private void writeError(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String message)
            throws IOException {
        ErrorResponseModel body = new ErrorResponseModel(status.value(), status.getReasonPhrase(), message, request.getRequestURI());
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), body);
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return UNFILTERED_PATHS.contains(request.getServletPath());
    }
}
