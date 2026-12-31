package com.bfhotel.hotel.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Slows down password guessing. Failures are counted per username and address, so a stranger cannot
 * easily lock staff out, plus a higher limit per username for guessing spread over many addresses.
 * Counts live in memory: they reset on restart and are not shared between API instances.
 */
@Service
public class LoginAttemptService {
    private static final int MAX_TRACKED = 10_000;
    public static final int LOCK_MINUTES = 15;
    private static final long LOCK_MILLIS = Duration.ofMinutes(LOCK_MINUTES).toMillis();

    private record Attempts(int failures, long expiresAt) {}

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final Clock clock;
    private final int maxPerAddress;
    private final int maxPerUser;

    public LoginAttemptService(Clock clock,
                               @Value("${app.login.max-failures:5}") int maxPerAddress,
                               @Value("${app.login.max-failures-per-user:50}") int maxPerUser) {
        this.clock = clock;
        this.maxPerAddress = maxPerAddress;
        this.maxPerUser = maxPerUser;
    }

    public boolean isBlocked(String username, String address) {
        return count(addressKey(username, address)) >= maxPerAddress || count(userKey(username)) >= maxPerUser;
    }

    /** Returns true when this failure is the one that starts a block. */
    public boolean recordFailure(String username, String address) {
        if (attempts.size() >= MAX_TRACKED) {
            long now = clock.millis();
            attempts.values().removeIf(a -> a.expiresAt() <= now);
        }
        int perAddress = increment(addressKey(username, address));
        int perUser = increment(userKey(username));
        return perAddress == maxPerAddress || perUser == maxPerUser;
    }

    public void recordSuccess(String username, String address) {
        attempts.remove(addressKey(username, address));
    }

    private int increment(String key) {
        long now = clock.millis();
        return attempts.compute(key, (k, old) -> old == null || old.expiresAt() <= now
                ? new Attempts(1, now + LOCK_MILLIS)
                : new Attempts(old.failures() + 1, now + LOCK_MILLIS)).failures();
    }

    private int count(String key) {
        Attempts a = attempts.get(key);
        return a == null || a.expiresAt() <= clock.millis() ? 0 : a.failures();
    }

    private static String userKey(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }

    private static String addressKey(String username, String address) {
        return userKey(username) + "\n" + address;
    }
}
