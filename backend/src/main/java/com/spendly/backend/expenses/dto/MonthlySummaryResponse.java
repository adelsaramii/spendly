package com.spendly.backend.expenses.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record MonthlySummaryResponse(
        List<ExpenseResponse> items,
        @JsonProperty("total_minor_units") long totalMinorUnits,
        @JsonProperty("per_category") List<PerCategoryTotal> perCategory
) {
}
