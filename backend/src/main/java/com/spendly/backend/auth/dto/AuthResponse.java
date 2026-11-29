package com.spendly.backend.auth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Response body for /register and /login. Includes the newly-issued token pair,
 * the access-token TTL in seconds, and the identified user.
 */
public record AuthResponse(
        @JsonProperty("access_token") String accessToken,
        @JsonProperty("refresh_token") String refreshToken,
        @JsonProperty("expires_in") long expiresIn,
        UserDto user
) {
}
