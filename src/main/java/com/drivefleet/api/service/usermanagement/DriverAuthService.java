package com.drivefleet.api.service.usermanagement;

import com.drivefleet.api.dao.DeviceDao;
import com.drivefleet.api.dao.DriverDao;
import com.drivefleet.api.dao.RefreshTokenDao;
import com.drivefleet.api.dao.usermanagement.UserDao;
import com.drivefleet.api.entity.Device;
import com.drivefleet.api.entity.Driver;
import com.drivefleet.api.entity.RefreshToken;
import com.drivefleet.api.entity.usermanagement.Users;
import com.drivefleet.api.enums.DriverStatus;
import com.drivefleet.api.exception.ForbiddenException;
import com.drivefleet.api.exception.ValidationException;
import com.drivefleet.api.model.driverapp.DriverAppModels.DeviceInfo;
import com.drivefleet.api.model.driverapp.DriverAppModels.DriverRef;
import com.drivefleet.api.model.driverapp.DriverAppModels.LoginRequest;
import com.drivefleet.api.model.driverapp.DriverAppModels.TokenResponse;
import com.drivefleet.api.security.AccountAuthorities;
import com.drivefleet.api.security.FleetPrincipal;
import com.drivefleet.api.util.JwtTokenUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Driver-app sign-in. The app gets a short access token (Bearer, same JWT as the dashboard plus the driver id)
 * and a long refresh token that is replaced on every use. A refresh token used twice means it was copied, so
 * every session of that driver is ended.
 */
@Service
@RequiredArgsConstructor
public class DriverAuthService {

    public static final String DRIVER_DISABLED = "DRIVER_DISABLED";
    public static final String NOT_A_DRIVER = "NOT_A_DRIVER";
    public static final String INVALID_REFRESH_TOKEN = "INVALID_REFRESH_TOKEN";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AuthenticationManager authenticationManager;
    private final JwtTokenUtil jwtTokenUtil;
    private final DriverDao driverDao;
    private final UserDao userDao;
    private final DeviceDao deviceDao;
    private final RefreshTokenDao refreshTokenDao;

    @Value("${fleet.driver.refresh-days:30}")
    private int refreshDays;

    @Transactional
    public TokenResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.username().trim(), request.password()));
        FleetPrincipal principal = (FleetPrincipal) authentication.getPrincipal();
        Driver driver = driverDao.findByUserId(principal.id()).orElseThrow(() -> new ForbiddenException(NOT_A_DRIVER));
        if (driver.getStatus() != DriverStatus.ACTIVE) {
            throw new ForbiddenException(DRIVER_DISABLED);
        }
        if (request.device() != null) {
            recordDevice(driver, request.device());
        }
        return issue(driver.getUser(), driver);
    }

    /** Not one transaction with the caller: the revoke-all after a replayed token must stay even though we answer 401. */
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = BadCredentialsException.class)
    public TokenResponse refresh(String refreshToken) {
        RefreshToken stored = refreshTokenDao.findByTokenHash(hash(refreshToken))
                .orElseThrow(() -> new BadCredentialsException(INVALID_REFRESH_TOKEN));
        Instant now = Instant.now();
        Users user = stored.getUser();
        if (stored.getRevokedAt() != null) {
            refreshTokenDao.revokeAll(user.getId(), now);
            throw new BadCredentialsException(INVALID_REFRESH_TOKEN);
        }
        stored.setRevokedAt(now);
        refreshTokenDao.save(stored);
        if (stored.getExpiresAt().isBefore(now)) {
            throw new BadCredentialsException(INVALID_REFRESH_TOKEN);
        }
        Driver driver = driverDao.findByUserId(user.getId()).orElseThrow(() -> new ForbiddenException(NOT_A_DRIVER));
        if (driver.getStatus() != DriverStatus.ACTIVE || user.isDisabled() || user.isSoftDeleted()) {
            throw new ForbiddenException(DRIVER_DISABLED);
        }
        return issue(user, driver);
    }

    @Transactional
    public void logout(String refreshToken) {
        refreshTokenDao.findByTokenHash(hash(refreshToken)).filter(t -> t.getRevokedAt() == null).ifPresent(t -> {
            t.setRevokedAt(Instant.now());
            refreshTokenDao.save(t);
        });
    }

    private TokenResponse issue(Users user, Driver driver) {
        FleetPrincipal principal = new FleetPrincipal(user.getId(), user.getUsername(), driver.getCompany().getId(), driver.getId());
        String access = jwtTokenUtil.generateJWTToken(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, AccountAuthorities.of(user)));

        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        RefreshToken token = new RefreshToken();
        token.setUser(user);
        token.setTokenHash(hash(refresh));
        token.setExpiresAt(Instant.now().plus(Duration.ofDays(refreshDays)));
        refreshTokenDao.save(token);

        return new TokenResponse(access, refresh, jwtTokenUtil.expirationMillis() / 1000,
                new DriverRef(driver.getId(), driver.getName()));
    }

    private void recordDevice(Driver driver, DeviceInfo info) {
        UUID id;
        try {
            id = UUID.fromString(info.id());
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("device.id must be a UUID");
        }
        Device device = deviceDao.findById(id).orElseGet(() -> {
            Device d = new Device();
            d.setId(id);
            return d;
        });
        device.setCompany(driver.getCompany());
        device.setDriver(driver);
        device.setModel(info.model());
        device.setOs(info.os());
        device.setAppVersion(info.appVersion());
        device.setLastSeenAt(Instant.now());
        deviceDao.save(device);
    }

    static String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
