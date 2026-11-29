package com.spendly.backend.categories.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.spendly.backend.categories.CategoryEntity;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CategoryResponse(
        UUID id,
        String name,
        @JsonProperty("color_token") String colorToken,
        @JsonProperty("created_at") OffsetDateTime createdAt
) {
    public static CategoryResponse from(CategoryEntity entity) {
        return new CategoryResponse(
                entity.getId(),
                entity.getName(),
                entity.getColorToken(),
                entity.getCreatedAt()
        );
    }
}
