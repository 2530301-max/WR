package com.whatremain.inventory.event;

import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when an entity levels up after accumulating XP.
 */
public record LevelUpEvent(
        EntityId entityId,
        int newLevel
) implements GameEvent {
}
