package com.example.Mech_App.configs;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory brute-force protection for the login endpoints: counts FAILED attempts per account
 * (email / phone) and per client IP inside a sliding window. A successful login clears the
 * account's counter. One backend instance is assumed (the VPS setup); counters reset on restart.
 */
@Component
public class LoginRateLimiter {

    private final Duration window;
    private final int maxPerAccount;
    private final int maxPerIp;
    private final Clock clock;

    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    @Autowired
    public LoginRateLimiter(@Value("${app.login-rate-limit.window-minutes:15}") long windowMinutes,
                            @Value("${app.login-rate-limit.max-failures-per-account:5}") int maxPerAccount,
                            @Value("${app.login-rate-limit.max-failures-per-ip:30}") int maxPerIp) {
        this(Duration.ofMinutes(windowMinutes), maxPerAccount, maxPerIp, Clock.systemUTC());
    }

    LoginRateLimiter(Duration window, int maxPerAccount, int maxPerIp, Clock clock) {
        this.window = window;
        this.maxPerAccount = maxPerAccount;
        this.maxPerIp = maxPerIp;
        this.clock = clock;
    }

    /** Throws 429 if the account or the IP already used up its failed attempts. */
    public void checkAllowed(String account, String ip) {
        long waitAccount = account == null ? 0 : retryAfterSeconds(accountKey(account), maxPerAccount);
        long waitIp = retryAfterSeconds(ipKey(ip), maxPerIp);
        long wait = Math.max(waitAccount, waitIp);
        if (wait > 0) {
            long minutes = Math.max(1, (wait + 59) / 60);
            throw new CustomResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Prea multe încercări eșuate. Încearcă din nou peste " + minutes + " minute.");
        }
    }

    public void recordFailure(String account, String ip) {
        if (account != null) add(accountKey(account));
        add(ipKey(ip));
    }

    public void recordSuccess(String account) {
        if (account != null) failures.remove(accountKey(account));
    }

    private static String accountKey(String account) {
        return "acc:" + account.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    private static String ipKey(String ip) {
        return "ip:" + (ip == null ? "unknown" : ip);
    }

    private void add(String key) {
        Instant now = clock.instant();
        Deque<Instant> q = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            prune(q, now);
            q.addLast(now);
        }
    }

    /** 0 if allowed, otherwise seconds until the oldest failure leaves the window. */
    private long retryAfterSeconds(String key, int max) {
        Deque<Instant> q = failures.get(key);
        if (q == null) return 0;
        Instant now = clock.instant();
        synchronized (q) {
            prune(q, now);
            if (q.isEmpty()) {
                failures.remove(key, q);
                return 0;
            }
            if (q.size() < max) return 0;
            return Math.max(1, Duration.between(now, q.peekFirst().plus(window)).toSeconds());
        }
    }

    private void prune(Deque<Instant> q, Instant now) {
        Instant limit = now.minus(window);
        while (!q.isEmpty() && q.peekFirst().isBefore(limit)) {
            q.pollFirst();
        }
    }
}
