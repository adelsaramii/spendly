package com.spendly.backend.auth;

/**
 * Thrown by {@code AuthService#register} when the submitted email already has a user row.
 * Mapped to HTTP 409 by {@link com.spendly.backend.common.GlobalExceptionHandler}.
 */
public class EmailAlreadyRegisteredException extends RuntimeException {
    public EmailAlreadyRegisteredException(String message) {
        super(message);
    }
}
