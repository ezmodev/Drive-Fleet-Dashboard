package com.drivefleet.api.controller.usermanagement;

import com.drivefleet.api.config.ClientIpResolver;
import com.drivefleet.api.exception.TooManyRequestsException;
import com.drivefleet.api.model.usermanagement.ChangePasswordRequest;
import com.drivefleet.api.model.usermanagement.JwtTokenModel;
import com.drivefleet.api.model.usermanagement.LoginRequestModel;
import com.drivefleet.api.model.usermanagement.RegisterCompanyRequest;
import com.drivefleet.api.model.usermanagement.SessionModel;
import com.drivefleet.api.security.AuthCookies;
import com.drivefleet.api.security.LoginRateLimiter;
import com.drivefleet.api.service.usermanagement.UserManagementBusiness;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dashboard login, refresh, logout, company sign-up and the signed-in user's own profile.
 * The JWT is only ever sent as an HttpOnly cookie - never in a body or header JavaScript can read.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
public class AuthController {

    /** Too many wrong sign-ins from one address: refused before any password is checked. */
    public static final String TOO_MANY_ATTEMPTS = "TOO_MANY_ATTEMPTS";

    private final UserManagementBusiness service;
    private final AuthCookies authCookies;
    private final LoginRateLimiter loginRateLimiter;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/login")
    public ResponseEntity<SessionModel> login(@Valid @RequestBody LoginRequestModel request, HttpServletRequest http) {
        String clientIp = clientIpResolver.resolve(http);
        if (loginRateLimiter.blocked(clientIp)) {
            throw new TooManyRequestsException(TOO_MANY_ATTEMPTS);
        }
        try {
            return withCookie(service.login(request), HttpStatus.OK);
        } catch (AuthenticationException ex) {
            loginRateLimiter.recordFailure(clientIp);
            throw ex;
        }
    }

    /** Public company sign-up; the new manager is signed in straight away. */
    @PostMapping("/register")
    public ResponseEntity<SessionModel> register(@Valid @RequestBody RegisterCompanyRequest request) {
        return withCookie(service.register(request), HttpStatus.CREATED);
    }

    @PostMapping("/refresh")
    public ResponseEntity<SessionModel> refresh() {
        return withCookie(service.refresh(), HttpStatus.OK);
    }

    /** Public: clears the auth cookie (works even if the session already expired). */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, authCookies.clear().toString()).build();
    }

    @GetMapping("/me")
    public SessionModel.SessionUser me() {
        return service.currentSessionUser();
    }

    @PostMapping("/change-password")
    public ResponseEntity<SessionModel> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        return withCookie(service.changePassword(request), HttpStatus.OK);
    }

    private ResponseEntity<SessionModel> withCookie(JwtTokenModel token, HttpStatus status) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, authCookies.issue(token.token(), token.expiresAt()).toString())
                .body(new SessionModel(token.expiresAt(), service.toSessionUser(token.userId())));
    }
}
