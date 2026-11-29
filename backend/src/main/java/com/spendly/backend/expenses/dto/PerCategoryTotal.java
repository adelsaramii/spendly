package com.spendly.backend.expenses.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.UUID;

public record PerCategoryTotal(
        @JsonProperty("category_id") UUID categoryId,
        @JsonProperty("minor_units") long minorUnits
) {
}
