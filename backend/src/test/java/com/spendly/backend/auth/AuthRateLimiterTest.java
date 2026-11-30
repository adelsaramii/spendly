package com.spendly.backend.auth;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link AuthRateLimiter}. Focus is on the invariants callers
 * depend on:
 *   - the first {@code limit} acquisitions succeed within a window
 *   - the {@code limit+1}th acquisition fails
 *   - distinct keys do not share a bucket
 *   - {@link AuthRateLimiter#retryAfterSeconds(String, long)} returns a positive
 *     number so the 429 response can emit a meaningful Retry-After
 */
class AuthRateLimiterTest {

    @Test
    void allowsUpToLimitThenRejects() {
        AuthRateLimiter limiter = new AuthRateLimiter();
        int limit = 3;
        long window = 60L;

        assertThat(limiter.tryAcquire("k", limit, window)).isTrue();
        assertThat(limiter.tryAcquire("k", limit, window)).isTrue();
        assertThat(limiter.tryAcquire("k", limit, window)).isTrue();
        assertThat(limiter.tryAcquire("k", limit, window)).isFalse();
    }

    @Test
    void distinctKeysHaveSeparateBuckets() {
        AuthRateLimiter limiter = new AuthRateLimiter();
        int limit = 1;
        long window = 60L;

        assertThat(limiter.tryAcquire("a", limit, window)).isTrue();
        assertThat(limiter.tryAcquire("b", limit, window)).isTrue();
        // Both buckets at capacity now.
        assertThat(limiter.tryAcquire("a", limit, window)).isFalse();
        assertThat(limiter.tryAcquire("b", limit, window)).isFalse();
    }

    @Test
    void retryAfterIsPositiveWhenBucketExists() {
        AuthRateLimiter limiter = new AuthRateLimiter();
        limiter.tryAcquire("k", 1, 60L);
        assertThat(limiter.retryAfterSeconds("k", 60L))
                .isGreaterThanOrEqualTo(1L)
                .isLessThanOrEqualTo(60L);
    }

    @Test
    void retryAfterDefaultsToWindowWhenKeyUnknown() {
        AuthRateLimiter limiter = new AuthRateLimiter();
        assertThat(limiter.retryAfterSeconds("unknown", 42L)).isEqualTo(42L);
    }
}
