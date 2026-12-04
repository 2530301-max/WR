package com.whatremain.runtime;

import com.whatremain.kernel.event.GameEvent;

import java.util.Objects;

/**
 * Pure domain event emitted when the player is buried in molten gold by Sofocación Dorada
 * or breaks free once the entombment duration expires.
 */
public record PlayerBuriedStatusEvent(
        boolean buried,
        double remainingSeconds,
        String sourceAbilityEs
) implements GameEvent {

    public PlayerBuriedStatusEvent {
        remainingSeconds = Math.max(0.0, remainingSeconds);
        sourceAbilityEs = Objects.requireNonNull(sourceAbilityEs, "sourceAbilityEs");
    }
}
