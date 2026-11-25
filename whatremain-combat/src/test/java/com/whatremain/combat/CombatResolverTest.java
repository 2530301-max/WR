package com.whatremain.combat;

import com.whatremain.combat.component.CombatActionComponent;
import com.whatremain.combat.component.CombatPosture;
import com.whatremain.combat.component.CombatStatsComponent;
import com.whatremain.combat.component.HealthComponent;
import com.whatremain.combat.damage.CombatResolver;
import com.whatremain.combat.damage.DamagePacket;
import com.whatremain.combat.damage.DamageResolution;
import com.whatremain.combat.damage.DamageType;
import com.whatremain.combat.damage.ResistanceProfile;
import com.whatremain.kernel.ecs.EntityId;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class CombatResolverTest {

    @Test
    public void physicalDamageAppliesArmorThresholdPenetrationAndResistance() {
        CombatResolver resolver = new CombatResolver(new Random(1L));
        HealthComponent defender = new HealthComponent(50, 50, 25);
        ResistanceProfile profile = new ResistanceProfile(6, Map.of(DamageType.PHYSICAL, 0.25));

        // Raw 20 physical, armorPen 2 -> effective armor 4 -> post-armor 16 -> 25% resist -> 12 final damage
        DamagePacket packet = new DamagePacket(new EntityId(1), DamageType.PHYSICAL, 20, 2, 0.0, 1.5);
        DamageResolution res = resolver.resolveAndApply(packet, profile, defender);

        assertEquals(12, res.finalDamage());
        assertFalse(res.critical());
        assertFalse(res.lethal());
        assertEquals(38, defender.hp());
    }

    @Test
    public void guaranteedCriticalAndVulnerabilityAmplifiesArcaneDamageAndKillsTarget() {
        CombatResolver resolver = new CombatResolver(new Random(7L));
        HealthComponent defender = new HealthComponent(30, 30, 40);
        // -0.50 resistance = +50% damage vulnerability
        ResistanceProfile vulnerable = new ResistanceProfile(10, Map.of(DamageType.ARCANE_BLIGHT, -0.80));

        // Raw 15 * 2.0 crit = 30; arcane ignores physical armor; clamped -0.50 resist -> 30 * 1.5 = 45 >= 30 HP
        DamagePacket packet = new DamagePacket(new EntityId(1), DamageType.ARCANE_BLIGHT, 15, 0, 1.0, 2.0);
        DamageResolution res = resolver.resolveAndApply(packet, vulnerable, defender);

        assertEquals(45, res.finalDamage());
        assertTrue(res.critical());
        assertTrue(res.lethal());
        assertEquals(0, defender.hp());
        assertFalse(defender.alive());
    }

    @Test
    public void cooldownAndPostureTimersAdvanceDeterministically() {
        CombatStatsComponent stats = new CombatStatsComponent(
                12, DamageType.PHYSICAL, 1.5, 0.80, 0.1, 1.5, 0, ResistanceProfile.none());
        assertTrue(stats.isReadyToAttack());
        stats.triggerCooldown();
        assertFalse(stats.isReadyToAttack());
        stats.tickCooldown(0.50);
        assertFalse(stats.isReadyToAttack());
        stats.tickCooldown(0.35);
        assertTrue(stats.isReadyToAttack());

        CombatActionComponent action = new CombatActionComponent();
        action.setPosture(CombatPosture.ATTACKING, 0.30);
        assertEquals(CombatPosture.ATTACKING, action.posture());
        action.tickTimer(0.35);
        assertEquals(CombatPosture.IDLE, action.posture());
    }
}
