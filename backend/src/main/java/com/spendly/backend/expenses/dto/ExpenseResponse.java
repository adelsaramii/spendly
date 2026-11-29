package com.spendly.backend.expenses.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.spendly.backend.expenses.ExpenseEntity;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ExpenseResponse(
        UUID id,
        @JsonProperty("category_id") UUID categoryId,
        @JsonProperty("minor_units") long minorUnits,
        @JsonProperty("currency_code") String currencyCode,
        @JsonProperty("occurred_on") LocalDate occurredOn,
        String note,
        @JsonProperty("created_at") OffsetDateTime createdAt
) {
    public static ExpenseResponse from(ExpenseEntity entity) {
        return new ExpenseResponse(
                entity.getId(),
                entity.getCategoryId(),
                entity.getMinorUnits(),
                entity.getCurrencyCode(),
                entity.getOccurredOn(),
                entity.getNote(),
                entity.getCreatedAt()
        );
    }
}
