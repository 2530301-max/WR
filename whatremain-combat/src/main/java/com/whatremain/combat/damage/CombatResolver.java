package com.whatremain.combat.damage;

import com.whatremain.combat.component.HealthComponent;

import java.util.Objects;
import java.util.random.RandomGenerator;

/**
 * Deterministic combat damage pipeline:
 * <ol>
 *   <li>Critical strike roll via injected {@link RandomGenerator}.</li>
 *   <li>Flat armor threshold reduction (for {@link DamageType#PHYSICAL}) with armor penetration.</li>
 *   <li>Percentage resistance multiplier per {@link DamageType}.</li>
 *   <li>Minimum 1 damage guarantee when {@code rawAmount > 0}.</li>
 * </ol>
 */
public final class CombatResolver {

    private final RandomGenerator rng;

    public CombatResolver(RandomGenerator rng) {
        this.rng = Objects.requireNonNull(rng, "rng");
    }

    public DamageResolution resolveAndApply(
            DamagePacket packet,
            ResistanceProfile defenderProfile,
            HealthComponent defenderHealth
    ) {
        Objects.requireNonNull(packet, "packet");
        Objects.requireNonNull(defenderProfile, "defenderProfile");
        Objects.requireNonNull(defenderHealth, "defenderHealth");

        if (packet.rawAmount() == 0 || !defenderHealth.alive()) {
            return new DamageResolution(0, false, false, packet.type());
        }

        boolean critical = packet.critChance() > 0.0 && rng.nextDouble() < packet.critChance();
        double scaled = critical ? packet.rawAmount() * packet.critMultiplier() : packet.rawAmount();

        if (packet.type() == DamageType.PHYSICAL) {
            int effectiveArmor = Math.max(0, defenderProfile.armor() - packet.armorPenetration());
            scaled = Math.max(1.0, scaled - effectiveArmor);
        }

        double resistance = defenderProfile.resistanceFor(packet.type());
        int finalDamage = Math.max(1, (int) Math.round(scaled * (1.0 - resistance)));

        defenderHealth.damage(finalDamage);
        boolean lethal = !defenderHealth.alive();
        return new DamageResolution(finalDamage, critical, lethal, packet.type());
    }
}
