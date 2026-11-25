package com.whatremain.inventory.event;

import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when an entity loots or receives items.
 */
public record ItemAcquiredEvent(
        EntityId entityId,
        String itemId,
        int quantity
) implements GameEvent {
}
