package com.spendly.backend.auth;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * In-memory sliding-window rate limiter for the public auth endpoints
 * (CWE-307 defence). Keyed on arbitrary strings so callers can mix remote
 * address with email or token id.
 *
 * <p>Deliberately minimal: a {@link ConcurrentHashMap} of fixed windows with
 * opportunistic eviction when the map grows past {@link #MAX_BUCKETS}. Not a
 * token bucket, not Redis-backed — enough to raise the floor on bruteforce
 * from "unlimited" to "O(limit) per window" per key, and enough to give
 * legitimate clients a {@code Retry-After} to back off on.
 *
 * <p>Per-process state means a horizontally-scaled deployment will allow
 * {@code N * limit} attempts in aggregate. Acceptable for the MVP; a Redis
 * backend is the natural follow-up when multiple instances run.
 */
@Component
public class AuthRateLimiter {

    /** Hard cap on retained buckets. When reached, a sweep removes all expired entries. */
    private static final int MAX_BUCKETS = 10_000;

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    /**
     * Try to acquire a slot for {@code key} in a fixed {@code windowSeconds} window
     * allowing at most {@code limit} acquisitions. Returns {@code true} if allowed
     * and increments the counter; {@code false} if the caller should be rejected.
     */
    public boolean tryAcquire(String key, int limit, long windowSeconds) {
        long now = System.nanoTime();
        long windowNs = TimeUnit.SECONDS.toNanos(windowSeconds);
        if (buckets.size() >= MAX_BUCKETS) {
            sweep(now, windowNs);
        }
        Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket(now));
        synchronized (bucket) {
            if (now - bucket.windowStartNs > windowNs) {
                bucket.windowStartNs = now;
                bucket.count.set(0);
            }
            if (bucket.count.get() >= limit) {
                return false;
            }
            bucket.count.incrementAndGet();
            return true;
        }
    }

    /**
     * Seconds until the current window closes for {@code key}. Returns {@code windowSeconds}
     * if the bucket is unknown (e.g. after eviction). Guaranteed &gt;= 1 so callers can
     * populate a {@code Retry-After} header without emitting zero.
     */
    public long retryAfterSeconds(String key, long windowSeconds) {
        Bucket bucket = buckets.get(key);
        if (bucket == null) {
            return windowSeconds;
        }
        long elapsedSeconds = TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - bucket.windowStartNs);
        return Math.max(1L, windowSeconds - elapsedSeconds);
    }

    private void sweep(long now, long windowNs) {
        buckets.entrySet().removeIf(e -> now - e.getValue().windowStartNs > windowNs);
    }

    private static final class Bucket {
        final AtomicInteger count = new AtomicInteger(0);
        volatile long windowStartNs;

        Bucket(long windowStartNs) {
            this.windowStartNs = windowStartNs;
        }
    }
}
