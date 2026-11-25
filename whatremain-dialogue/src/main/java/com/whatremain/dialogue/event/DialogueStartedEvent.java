package com.whatremain.dialogue.event;

import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when a conversation begins between the player and an NPC.
 */
public record DialogueStartedEvent(
        EntityId playerId,
        EntityId speakerId,
        String treeId,
        String nodeId
) implements GameEvent {
}
