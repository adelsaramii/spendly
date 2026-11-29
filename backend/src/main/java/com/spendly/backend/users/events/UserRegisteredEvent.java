package com.spendly.backend.users.events;

import java.util.UUID;

/**
 * Published by the registration endpoint when a new user account is created.
 * Settings module listens for this event to seed default settings for the new user.
 * <p>
 * This event is user-domain, not settings-domain — the publisher is owned by
 * {@code task_kkibvrbo} (registration) and the listener by {@code task_opljt128}
 * (settings persistence).
 */
public record UserRegisteredEvent(UUID userId) {
}
