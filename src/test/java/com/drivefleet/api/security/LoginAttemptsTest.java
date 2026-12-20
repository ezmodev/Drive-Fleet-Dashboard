package com.drivefleet.api.security;

import com.drivefleet.api.dao.usermanagement.UserDao;
import com.drivefleet.api.entity.usermanagement.Users;
import com.drivefleet.api.enums.UserStatus;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoginAttemptsTest {

    private final UserDao userDao = mock(UserDao.class);
    private final LoginAttempts attempts = new LoginAttempts(userDao);
    private final Users user = new Users();

    LoginAttemptsTest() {
        user.setId(7L);
        user.setUserStatus(UserStatus.ACTIVE);
        when(userDao.findById(7L)).thenReturn(Optional.of(user));
    }

    @Test
    void theThirdWrongPasswordLocksForAWhileNotForGood() {
        assertThat(attempts.recordFailure(7L)).isFalse();
        assertThat(attempts.recordFailure(7L)).isFalse();
        assertThat(attempts.recordFailure(7L)).isTrue();

        // not the permanent LOCKED status any more: anyone knowing the user name could lock the owner out for good
        assertThat(user.getUserStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(LoginAttempts.isLocked(user.getLockedUntil())).isTrue();
        assertThat(Duration.between(LocalDateTime.now(java.time.ZoneOffset.UTC), user.getLockedUntil()))
                .isBetween(Duration.ofMinutes(14), Duration.ofMinutes(15));
    }

    @Test
    void eachFurtherWrongPasswordDoublesTheLockUpToADay() {
        assertThat(LoginAttempts.lockDuration(3)).isEqualTo(Duration.ofMinutes(15));
        assertThat(LoginAttempts.lockDuration(4)).isEqualTo(Duration.ofMinutes(30));
        assertThat(LoginAttempts.lockDuration(5)).isEqualTo(Duration.ofHours(1));
        assertThat(LoginAttempts.lockDuration(9)).isEqualTo(Duration.ofHours(16));
        assertThat(LoginAttempts.lockDuration(10)).isEqualTo(Duration.ofHours(24));
        assertThat(LoginAttempts.lockDuration(50)).isEqualTo(Duration.ofHours(24));
    }

    @Test
    void aCorrectPasswordAfterTheLockClearsIt() {
        user.setFailedLoginAttempts(3);
        user.setLockedUntil(LocalDateTime.now(java.time.ZoneOffset.UTC).minusMinutes(1)); // lock already over

        attempts.recordSuccess(7L);

        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLockedUntil()).isNull();
    }

    @Test
    void anExpiredLockNoLongerCounts() {
        assertThat(LoginAttempts.isLocked(null)).isFalse();
        assertThat(LoginAttempts.isLocked(LocalDateTime.now(java.time.ZoneOffset.UTC).minusSeconds(1))).isFalse();
        assertThat(LoginAttempts.isLocked(LocalDateTime.now(java.time.ZoneOffset.UTC).plusMinutes(5))).isTrue();
    }
}
