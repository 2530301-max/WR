package com.whatremain.combat.damage;

/**
 * Post-mitigation result produced by {@link CombatResolver}.
 */
public record DamageResolution(
        int finalDamage,
        boolean critical,
        boolean lethal,
        DamageType type
) {
}
