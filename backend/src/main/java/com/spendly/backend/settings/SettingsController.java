package com.spendly.backend.settings;

import com.spendly.backend.config.CurrentUser;
import com.spendly.backend.settings.dto.SettingsResponse;
import com.spendly.backend.settings.dto.SettingsUpdateRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/settings")
public class SettingsController {

    private final UserSettingsService service;

    public SettingsController(UserSettingsService service) {
        this.service = service;
    }

    @GetMapping
    public SettingsResponse get(@CurrentUser UUID userId) {
        return service.getOrDefault(userId);
    }

    @PutMapping
    public SettingsResponse put(@CurrentUser UUID userId,
                                @Valid @RequestBody SettingsUpdateRequest req) {
        return service.upsert(userId, req);
    }
}
