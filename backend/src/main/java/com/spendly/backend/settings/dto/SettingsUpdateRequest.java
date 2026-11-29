package com.spendly.backend.settings.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SettingsUpdateRequest(
        @JsonProperty("currency_code")
        @NotBlank
        @Size(min = 3, max = 3)
        @Pattern(regexp = "^[A-Z]{3}$") String currencyCode,

        @NotBlank
        @Size(max = 35) String locale,

        @JsonProperty("dark_mode")
        @NotNull Boolean darkMode
) {
}
