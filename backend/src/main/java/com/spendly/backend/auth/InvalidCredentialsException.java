package com.spendly.backend.auth;

/**
 * Thrown by {@code AuthService} for any authentication failure that must not be
 * distinguishable by the caller — bad password, unknown email, revoked refresh,
 * expired refresh, malformed refresh. All map to HTTP 401 with an opaque body
 * to prevent user enumeration and token-state probing.
 */
public class InvalidCredentialsException extends RuntimeException {
    public InvalidCredentialsException(String message) {
        super(message);
    }
}
