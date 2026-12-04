package com.whatremain.inventory.event;

import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when a player tries to equip or activate an item incompatible with their class
 * or lacking the required vigor/stamina.
 */
public record ItemUseRejectedEvent(
        EntityId entityId,
        String itemId,
        String reason
) implements GameEvent {
}
