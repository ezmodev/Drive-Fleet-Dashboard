package com.drivefleet.api.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LoginRateLimiterTest {

    @Test
    void anAddressIsHeldUpAfterTwentyWrongSignInsInFifteenMinutes() {
        MutableClock clock = new MutableClock();
        LoginRateLimiter limiter = new LoginRateLimiter(clock);

        for (int i = 0; i < LoginRateLimiter.MAX_FAILED_PER_WINDOW - 1; i++) {
            limiter.recordFailure("203.0.113.5");
        }
        assertThat(limiter.blocked("203.0.113.5")).isFalse();
        limiter.recordFailure("203.0.113.5");
        assertThat(limiter.blocked("203.0.113.5")).isTrue();
        // another visitor (or a company's office connection signing in normally) is not affected
        assertThat(limiter.blocked("198.51.100.7")).isFalse();

        clock.now = clock.now.plus(LoginRateLimiter.WINDOW).plusSeconds(1);
        assertThat(limiter.blocked("203.0.113.5")).isFalse();
    }

    private static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-10-17T10:00:00Z");

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
