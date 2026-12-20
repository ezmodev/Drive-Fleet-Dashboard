package com.drivefleet.api.controller.usermanagement;

import com.drivefleet.api.config.ClientIpResolver;
import com.drivefleet.api.exception.TooManyRequestsException;
import com.drivefleet.api.model.driverapp.DriverAppModels.LoginRequest;
import com.drivefleet.api.model.driverapp.DriverAppModels.RefreshRequest;
import com.drivefleet.api.model.driverapp.DriverAppModels.TokenResponse;
import com.drivefleet.api.security.LoginRateLimiter;
import com.drivefleet.api.service.usermanagement.DriverAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Driver-app sign-in: user name and password the manager created; Bearer tokens instead of a cookie. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth/driver")
public class DriverAuthController {

    private final DriverAuthService driverAuthService;
    private final LoginRateLimiter loginRateLimiter;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        String clientIp = clientIpResolver.resolve(http);
        if (loginRateLimiter.blocked(clientIp)) {
            throw new TooManyRequestsException(AuthController.TOO_MANY_ATTEMPTS);
        }
        try {
            return driverAuthService.login(request);
        } catch (AuthenticationException ex) {
            loginRateLimiter.recordFailure(clientIp);
            throw ex;
        }
    }

    /** Swaps a refresh token for a new pair. Each refresh token works once. */
    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return driverAuthService.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request) {
        driverAuthService.logout(request.refreshToken());
    }
}
