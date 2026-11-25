package com.whatremain.dialogue.event;

import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when an active conversation concludes.
 */
public record DialogueEndedEvent(
        EntityId playerId,
        EntityId speakerId
) implements GameEvent {
}
