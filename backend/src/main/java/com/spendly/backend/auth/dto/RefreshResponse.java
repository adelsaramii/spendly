package com.spendly.backend.auth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Response body for /refresh. Same as {@link AuthResponse} minus the user payload,
 * since the client already has the user from register/login.
 */
public record RefreshResponse(
        @JsonProperty("access_token") String accessToken,
        @JsonProperty("refresh_token") String refreshToken,
        @JsonProperty("expires_in") long expiresIn
) {
}
