package com.whatremain.runtime;

import com.whatremain.kernel.event.GameEvent;

import java.util.Objects;

/**
 * Pure domain event emitted when Herebos Fiel reaches half health and shifts to Phase 2.
 */
public record HerebosPhaseChangedEvent(
        int newPhase,
        int currentHp,
        int maxHp,
        String announcementEs
) implements GameEvent {

    public HerebosPhaseChangedEvent {
        newPhase = Math.max(1, newPhase);
        announcementEs = Objects.requireNonNull(announcementEs, "announcementEs");
    }
}
