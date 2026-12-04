package com.whatremain.runtime;

import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when the player crosses an active runic portal into the next campaign level
 * or completes the final level of the campaign.
 */
public record LevelTransitionedEvent(
        int previousLevel,
        int newLevel,
        String levelTitle,
        boolean campaignCompleted
) implements GameEvent {
}
