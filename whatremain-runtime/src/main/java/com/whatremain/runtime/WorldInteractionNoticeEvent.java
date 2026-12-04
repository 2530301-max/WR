package com.whatremain.runtime;

import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when the player activates a power-up shrine, collects a runic glyph,
 * or inspects a locked portal.
 */
public record WorldInteractionNoticeEvent(
        long playerId,
        String messageEs
) implements GameEvent {
}
