package com.whatremain.combat.event;

import com.whatremain.combat.damage.DamageResolution;
import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted whenever an attack connects and resolves damage.
 */
public record AttackExecutedEvent(
        EntityId attackerId,
        EntityId targetId,
        DamageResolution resolution,
        int remainingTargetHp
) implements GameEvent {
}
