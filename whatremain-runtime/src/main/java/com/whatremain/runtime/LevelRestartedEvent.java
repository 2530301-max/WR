package com.whatremain.runtime;

import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when the player dies and the current campaign level is restarted from its entry checkpoint.
 */
public record LevelRestartedEvent(
        int levelNumber,
        String levelTitle
) implements GameEvent {
}
