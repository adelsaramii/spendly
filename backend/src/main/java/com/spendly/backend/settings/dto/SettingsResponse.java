package com.spendly.backend.settings.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.spendly.backend.settings.UserSettingsEntity;

public record SettingsResponse(
        @JsonProperty("currency_code") String currencyCode,
        String locale,
        @JsonProperty("dark_mode") boolean darkMode
) {
    public static SettingsResponse from(UserSettingsEntity entity) {
        return new SettingsResponse(entity.getCurrencyCode(), entity.getLocale(), entity.isDarkMode());
    }
}
