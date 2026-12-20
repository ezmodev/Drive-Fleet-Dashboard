package com.drivefleet.api.security;

import com.drivefleet.api.dao.usermanagement.UserDao;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

/**
 * Counts wrong passwords per account. From the {@link #MAX_FAILED}rd in a row the account is locked for a while:
 * 15 minutes, doubling with every further wrong password (at most a day). A temporary lock, not a permanent one:
 * anyone who knows a user name could otherwise lock that user (even the platform admin) out for good. A correct
 * password after the lock ends, an admin unlock or a password reset clears it. Each update commits on its own
 * (REQUIRES_NEW), because the sign-in that triggers it fails with an exception and must not roll the counter back.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoginAttempts {

    public static final int MAX_FAILED = 3;
    static final Duration FIRST_LOCK = Duration.ofMinutes(15);
    static final Duration LONGEST_LOCK = Duration.ofHours(24);
    /** Returned as the error message, so the login page can explain the lock. */
    public static final String LOCKED_MESSAGE = "ACCOUNT_LOCKED";

    private final UserDao userDao;

    /** @return true when this failure locked the account */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean recordFailure(Long userId) {
        return userDao.findById(userId).map(user -> {
            int failures = (user.getFailedLoginAttempts() == null ? 0 : user.getFailedLoginAttempts()) + 1;
            user.setFailedLoginAttempts(failures);
            boolean lock = failures >= MAX_FAILED;
            if (lock) {
                Duration duration = lockDuration(failures);
                user.setLockedUntil(now().plus(duration));
                log.warn("User {} locked for {} minutes after {} wrong passwords", userId, duration.toMinutes(), failures);
            }
            userDao.save(user);
            return lock;
        }).orElse(false);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSuccess(Long userId) {
        userDao.findById(userId)
                .filter(user -> (user.getFailedLoginAttempts() != null && user.getFailedLoginAttempts() > 0)
                        || user.getLockedUntil() != null)
                .ifPresent(user -> {
                    user.setFailedLoginAttempts(0);
                    user.setLockedUntil(null);
                    userDao.save(user);
                });
    }

    /** True while a lock from wrong passwords is running. */
    public static boolean isLocked(java.time.LocalDateTime lockedUntil) {
        return lockedUntil != null && lockedUntil.isAfter(now());
    }

    /** 15 minutes at the 3rd wrong password, then twice as long each time, at most a day. */
    static Duration lockDuration(int failures) {
        int doublings = Math.min(Math.max(0, failures - MAX_FAILED), 10);
        Duration duration = FIRST_LOCK.multipliedBy(1L << doublings);
        return duration.compareTo(LONGEST_LOCK) > 0 ? LONGEST_LOCK : duration;
    }

    static java.time.LocalDateTime now() {
        return java.time.LocalDateTime.now(java.time.ZoneOffset.UTC);
    }
}
