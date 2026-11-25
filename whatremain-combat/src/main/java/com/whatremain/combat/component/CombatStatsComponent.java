package com.whatremain.combat.component;

import com.whatremain.combat.damage.DamageType;
import com.whatremain.combat.damage.ResistanceProfile;
import com.whatremain.kernel.ecs.Component;

import java.util.Objects;

/**
 * Offensive, range, cooldown, and defensive combat attributes for an entity.
 */
public final class CombatStatsComponent implements Component {

    private int baseAttackDamage;
    private final DamageType damageType;
    private final double attackRange;
    private final double attackCooldownSeconds;
    private double remainingCooldownSeconds;
    private final double critChance;
    private final double critMultiplier;
    private final int armorPenetration;
    private ResistanceProfile resistances;

    public CombatStatsComponent(
            int baseAttackDamage,
            DamageType damageType,
            double attackRange,
            double attackCooldownSeconds,
            double critChance,
            double critMultiplier,
            int armorPenetration,
            ResistanceProfile resistances
    ) {
        this.baseAttackDamage = Math.max(0, baseAttackDamage);
        this.damageType = Objects.requireNonNull(damageType, "damageType");
        this.attackRange = Math.max(0.5, attackRange);
        this.attackCooldownSeconds = Math.max(0.05, attackCooldownSeconds);
        this.critChance = Math.max(0.0, Math.min(1.0, critChance));
        this.critMultiplier = Math.max(1.0, critMultiplier);
        this.armorPenetration = Math.max(0, armorPenetration);
        this.resistances = Objects.requireNonNull(resistances, "resistances");
    }

    public int baseAttackDamage() {
        return baseAttackDamage;
    }

    public void setBaseAttackDamage(int baseAttackDamage) {
        this.baseAttackDamage = Math.max(0, baseAttackDamage);
    }

    public DamageType damageType() {
        return damageType;
    }

    public double attackRange() {
        return attackRange;
    }

    public double attackCooldownSeconds() {
        return attackCooldownSeconds;
    }

    public double remainingCooldownSeconds() {
        return remainingCooldownSeconds;
    }

    public void tickCooldown(double deltaSeconds) {
        if (remainingCooldownSeconds > 0.0 && deltaSeconds > 0.0) {
            remainingCooldownSeconds = Math.max(0.0, remainingCooldownSeconds - deltaSeconds);
        }
    }

    public boolean isReadyToAttack() {
        return remainingCooldownSeconds <= 1e-6;
    }

    public void triggerCooldown() {
        this.remainingCooldownSeconds = attackCooldownSeconds;
    }

    public double critChance() {
        return critChance;
    }

    public double critMultiplier() {
        return critMultiplier;
    }

    public int armorPenetration() {
        return armorPenetration;
    }

    public ResistanceProfile resistances() {
        return resistances;
    }

    public void setResistances(ResistanceProfile resistances) {
        this.resistances = Objects.requireNonNull(resistances, "resistances");
    }
}
