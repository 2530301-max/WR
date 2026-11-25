package com.whatremain.inventory.event;

import com.whatremain.inventory.item.ItemEffect;
import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when an entity consumes or equips an item from an inventory slot.
 */
public record ItemUsedEvent(
        EntityId entityId,
        String itemId,
        ItemEffect effect
) implements GameEvent {
}
