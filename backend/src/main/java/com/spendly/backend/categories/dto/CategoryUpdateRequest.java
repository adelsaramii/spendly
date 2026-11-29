package com.spendly.backend.categories.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoryUpdateRequest(
        @NotBlank @Size(max = 80) String name,
        @JsonProperty("color_token") @NotBlank @Size(max = 32) String colorToken
) {
}
