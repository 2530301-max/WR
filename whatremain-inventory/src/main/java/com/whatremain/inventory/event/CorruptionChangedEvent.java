package com.whatremain.inventory.event;

import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when an entity's arcane/radiation corruption changes.
 */
public record CorruptionChangedEvent(
        EntityId entityId,
        int previousCorruption,
        int newCorruption
) implements GameEvent {
}
