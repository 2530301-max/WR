package com.whatremain.dialogue.event;

import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when the player selects an available dialogue option.
 */
public record DialogueOptionSelectedEvent(
        EntityId playerId,
        EntityId speakerId,
        String optionId,
        String nextNodeId
) implements GameEvent {
}
