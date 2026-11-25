package com.whatremain.combat.component;

/**
 * High-level logical action state of an actor, mapped outbound to {@code ActionState}.
 */
public enum CombatPosture {
    IDLE,
    MOVING,
    ATTACKING,
    INTERACTING,
    DEAD
}
