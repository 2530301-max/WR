package com.whatremain.combat.damage;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Fallout-inspired flat Damage Threshold ({@code armor}) combined with Diablo-inspired
 * percentage resistances per {@link DamageType} (clamped to {@code [-0.50, 0.85]}).
 */
public final class ResistanceProfile {

    public static final double MIN_RESISTANCE = -0.50;
    public static final double MAX_RESISTANCE = 0.85;

    private final int armor;
    private final Map<DamageType, Double> resistances;

    public ResistanceProfile(int armor, Map<DamageType, Double> resistances) {
        this.armor = Math.max(0, armor);
        EnumMap<DamageType, Double> copy = new EnumMap<>(DamageType.class);
        if (resistances != null) {
            for (Map.Entry<DamageType, Double> entry : resistances.entrySet()) {
                double clamped = Math.max(MIN_RESISTANCE, Math.min(MAX_RESISTANCE, entry.getValue()));
                copy.put(Objects.requireNonNull(entry.getKey()), clamped);
            }
        }
        this.resistances = Map.copyOf(copy);
    }

    public static ResistanceProfile none() {
        return new ResistanceProfile(0, Map.of());
    }

    public int armor() {
        return armor;
    }

    public double resistanceFor(DamageType type) {
        return resistances.getOrDefault(type, 0.0);
    }

    public ResistanceProfile withBonusArmor(int bonusArmor) {
        return new ResistanceProfile(Math.max(0, this.armor + bonusArmor), this.resistances);
    }
}
