package com.whatremain.combat.damage;

import com.whatremain.kernel.ecs.EntityId;

import java.util.Objects;

/**
 * Pre-mitigation attack payload entering the combat resolution pipeline.
 */
public record DamagePacket(
        EntityId attackerId,
        DamageType type,
        int rawAmount,
        int armorPenetration,
        double critChance,
        double critMultiplier
) {
    public DamagePacket {
        Objects.requireNonNull(type, "type");
        if (rawAmount < 0) {
            throw new IllegalArgumentException("rawAmount must be >= 0");
        }
        if (armorPenetration < 0) {
            throw new IllegalArgumentException("armorPenetration must be >= 0");
        }
        if (critChance < 0.0 || critChance > 1.0) {
            throw new IllegalArgumentException("critChance must be within [0.0, 1.0]");
        }
        if (critMultiplier < 1.0) {
            throw new IllegalArgumentException("critMultiplier must be >= 1.0");
        }
    }
}
