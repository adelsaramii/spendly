package com.spendly.backend.expenses.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public record ExpenseCreateRequest(
        @JsonProperty("category_id") @NotNull UUID categoryId,
        @JsonProperty("minor_units") @Positive long minorUnits,
        @JsonProperty("currency_code")
        @NotBlank
        @Size(min = 3, max = 3)
        @Pattern(regexp = "^[A-Z]{3}$") String currencyCode,
        @JsonProperty("occurred_on") @NotNull LocalDate occurredOn,
        @Size(max = 500) String note
) {
}
