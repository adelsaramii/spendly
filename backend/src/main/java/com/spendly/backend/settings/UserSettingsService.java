package com.spendly.backend.settings;

import com.spendly.backend.settings.dto.SettingsResponse;
import com.spendly.backend.settings.dto.SettingsUpdateRequest;
import com.spendly.backend.users.events.UserRegisteredEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
@Transactional
public class UserSettingsService {

    static final String DEFAULT_CURRENCY = "USD";
    static final String DEFAULT_LOCALE = "en-US";
    static final boolean DEFAULT_DARK_MODE = false;

    private final UserSettingsRepository repository;

    public UserSettingsService(UserSettingsRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public SettingsResponse getOrDefault(UUID userId) {
        return repository.findById(userId)
                .map(SettingsResponse::from)
                .orElseGet(() -> new SettingsResponse(DEFAULT_CURRENCY, DEFAULT_LOCALE, DEFAULT_DARK_MODE));
    }

    public SettingsResponse upsert(UUID userId, SettingsUpdateRequest req) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        UserSettingsEntity entity = repository.findById(userId).orElse(null);
        if (entity == null) {
            entity = new UserSettingsEntity(userId, req.currencyCode(), req.locale(), req.darkMode(), now);
        } else {
            entity.setCurrencyCode(req.currencyCode());
            entity.setLocale(req.locale());
            entity.setDarkMode(req.darkMode());
            entity.setUpdatedAt(now);
        }
        return SettingsResponse.from(repository.saveAndFlush(entity));
    }

    /**
     * Seed a default settings row for a freshly-registered user.
     * Idempotent: if a row already exists for {@code userId}, returns silently.
     * <p>
     * Called by {@link #onUserRegistered(UserRegisteredEvent)} and directly by tests.
     */
    public void seedDefaults(UUID userId) {
        if (repository.existsById(userId)) {
            return;
        }
        repository.saveAndFlush(new UserSettingsEntity(
                userId,
                DEFAULT_CURRENCY,
                DEFAULT_LOCALE,
                DEFAULT_DARK_MODE,
                OffsetDateTime.now(ZoneOffset.UTC)));
    }

    @EventListener
    public void onUserRegistered(UserRegisteredEvent event) {
        seedDefaults(event.userId());
    }
}
