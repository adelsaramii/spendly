package com.spendly.backend.auth;

/**
 * Thrown by auth endpoints when the per-IP or per-email quota in
 * {@link AuthRateLimiter} has been exhausted. Carries the {@code Retry-After}
 * seconds that the handler should emit on the 429 response.
 */
public class RateLimitExceededException extends RuntimeException {

    private final long retryAfterSeconds;

    public RateLimitExceededException(long retryAfterSeconds) {
        super("rate limit exceeded");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
