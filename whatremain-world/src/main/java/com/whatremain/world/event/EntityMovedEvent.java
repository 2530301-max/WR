package com.whatremain.world.event;

import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.event.GameEvent;
import com.whatremain.world.coord.WorldPos;

/**
 * Emitted when an entity changes its logical world position.
 */
public record EntityMovedEvent(
        EntityId entityId,
        WorldPos from,
        WorldPos to
) implements GameEvent {
}
