package com.whatremain.combat.event;

import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when an entity's HP reaches zero.
 */
public record EntityDiedEvent(
        EntityId entityId,
        EntityId killerId,
        int xpReward
) implements GameEvent {
}
