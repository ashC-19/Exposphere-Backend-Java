package com.nasrotech.exposphere.utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory per-address limits for enquiries (3.3): by default 5 per 10 minutes and 20 per day. Addresses are never
 * kept: each is replaced by a salted SHA-256 hash, the salt is random per process and never stored, and entries are
 * dropped once they are older than the longer window. A hard ceiling on tracked addresses keeps memory bounded.
 * Per backend instance: several instances would each count separately (noted for Phase 7).
 */
public class EnquiryRateLimiter {

    static final int DEFAULT_MAX_TRACKED = 100_000;

    private final Clock clock;
    private final int shortLimit;
    private final Duration shortWindow;
    private final int longLimit;
    private final Duration longWindow;
    private final int maxTracked;
    private final byte[] salt = new byte[16];
    private final Map<String, Deque<Instant>> hits = new ConcurrentHashMap<>();

    public EnquiryRateLimiter(Clock clock, int shortLimit, Duration shortWindow, int longLimit, Duration longWindow) {
        this(clock, shortLimit, shortWindow, longLimit, longWindow, DEFAULT_MAX_TRACKED);
    }

    EnquiryRateLimiter(Clock clock, int shortLimit, Duration shortWindow, int longLimit, Duration longWindow,
            int maxTracked) {
        this.clock = clock;
        this.shortLimit = shortLimit;
        this.shortWindow = shortWindow;
        this.longLimit = longLimit;
        this.longWindow = longWindow;
        this.maxTracked = maxTracked;
        new SecureRandom().nextBytes(salt);
    }

    /** Empty when the address may send now; otherwise how long until it may. */
    public Optional<Duration> retryAfter(String address) {
        Instant now = clock.instant();
        Deque<Instant> times = hits.get(key(address));
        if (times == null) {
            return Optional.empty();
        }
        synchronized (times) {
            prune(times, now);
            Duration wait = Duration.ZERO;
            wait = max(wait, waitFor(times, now, shortLimit, shortWindow));
            wait = max(wait, waitFor(times, now, longLimit, longWindow));
            return wait.isZero() ? Optional.empty() : Optional.of(wait);
        }
    }

    /** Counts one enquiry (or spam attempt) from the address. */
    public void record(String address) {
        Instant now = clock.instant();
        cleanUp(now);
        Deque<Instant> times = hits.computeIfAbsent(key(address), k -> new ArrayDeque<>());
        synchronized (times) {
            times.addLast(now);
        }
    }

    /** The hashed keys currently tracked (for tests and monitoring); never addresses. */
    Set<String> trackedKeys() {
        return Set.copyOf(hits.keySet());
    }

    private Duration waitFor(Deque<Instant> times, Instant now, int limit, Duration window) {
        Instant windowStart = now.minus(window);
        long inWindow = times.stream().filter(t -> t.isAfter(windowStart)).count();
        if (inWindow < limit) {
            return Duration.ZERO;
        }
        // The oldest hit that must leave the window before another is allowed
        Instant blocking = times.stream().filter(t -> t.isAfter(windowStart))
                .skip(inWindow - limit).findFirst().orElseThrow();
        return Duration.between(now, blocking.plus(window));
    }

    private void prune(Deque<Instant> times, Instant now) {
        Instant oldest = now.minus(longWindow);
        while (!times.isEmpty() && !times.peekFirst().isAfter(oldest)) {
            times.pollFirst();
        }
    }

    private void cleanUp(Instant now) {
        hits.entrySet().removeIf(entry -> {
            Deque<Instant> times = entry.getValue();
            synchronized (times) {
                prune(times, now);
                return times.isEmpty();
            }
        });
        if (hits.size() >= maxTracked) {
            // Under a flood from many addresses: forget the least recent ones rather than grow without limit.
            hits.entrySet().stream()
                    .sorted((a, b) -> last(a.getValue()).compareTo(last(b.getValue())))
                    .limit(hits.size() - maxTracked + 1L)
                    .map(Map.Entry::getKey)
                    .toList()
                    .forEach(hits::remove);
        }
    }

    private static Instant last(Deque<Instant> times) {
        synchronized (times) {
            return times.isEmpty() ? Instant.MIN : times.peekLast();
        }
    }

    private static Duration max(Duration a, Duration b) {
        return a.compareTo(b) >= 0 ? a : b;
    }

    private String key(String address) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt);
            return HexFormat.of().formatHex(digest.digest(String.valueOf(address).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
