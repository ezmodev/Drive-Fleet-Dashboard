package com.drivefleet.api.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;

/**
 * The JWT is kept in an HttpOnly, SameSite=Strict cookie: JavaScript (and therefore an XSS
 * payload) cannot read it, and other sites cannot make the browser send it.
 */
@Component
public class AuthCookies {

    public static final String COOKIE_NAME = "fleet_token";
    /** Required on state-changing requests authenticated by the cookie (CSRF guard). */
    public static final String CSRF_HEADER = "X-Requested-With";

    private final boolean secure;

    public AuthCookies(@Value("${fleet.auth.cookie-secure:false}") boolean secure) {
        this.secure = secure;
    }

    public ResponseCookie issue(String token, Instant expiresAt) {
        long seconds = Math.max(Duration.between(Instant.now(), expiresAt).getSeconds(), 0);
        return base(token).maxAge(seconds).build();
    }

    public ResponseCookie clear() {
        return base("").maxAge(0).build();
    }

    public Optional<String> read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> COOKIE_NAME.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> !value.isBlank())
                .findFirst();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path("/api");
    }
}
