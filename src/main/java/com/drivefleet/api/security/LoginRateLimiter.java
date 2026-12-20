package com.drivefleet.api.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limits wrong sign-ins per client IP (sliding window, in memory: enough for a single server). Stops one address
 * from trying passwords on many accounts, which the per-account lock ({@link LoginAttempts}) cannot see. Only failed
 * sign-ins count, so a company whose staff all sign in from one office connection is never held up.
 */
@Component
public class LoginRateLimiter {

    static final int MAX_FAILED_PER_WINDOW = 20;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginRateLimiter() {
        this(Clock.systemUTC());
    }

    LoginRateLimiter(Clock clock) {
        this.clock = clock;
    }

    /** True when this address made too many wrong sign-ins in the window: refuse before checking any password. */
    public boolean blocked(String clientIp) {
        Deque<Instant> times = failures.get(key(clientIp));
        if (times == null) {
            return false;
        }
        synchronized (times) {
            prune(times, clock.instant().minus(WINDOW));
            return times.size() >= MAX_FAILED_PER_WINDOW;
        }
    }

    /** A wrong sign-in from this address. */
    public void recordFailure(String clientIp) {
        Instant now = clock.instant();
        Instant from = now.minus(WINDOW);
        Deque<Instant> times = failures.computeIfAbsent(key(clientIp), k -> new ArrayDeque<>());
        synchronized (times) {
            prune(times, from);
            times.addLast(now);
        }
        if (failures.size() > 10_000) {
            // drop addresses with no recent failures so the map cannot grow without bound
            failures.entrySet().removeIf(e -> {
                synchronized (e.getValue()) {
                    return e.getValue().isEmpty() || e.getValue().peekLast().isBefore(from);
                }
            });
        }
    }

    private static void prune(Deque<Instant> times, Instant from) {
        while (!times.isEmpty() && times.peekFirst().isBefore(from)) {
            times.pollFirst();
        }
    }

    private static String key(String clientIp) {
        return clientIp == null ? "unknown" : clientIp;
    }
}
