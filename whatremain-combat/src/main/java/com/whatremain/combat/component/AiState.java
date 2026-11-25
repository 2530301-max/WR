package com.whatremain.combat.component;

/**
 * Finite state machine states for hostile creatures and raiders.
 */
public enum AiState {
    IDLE,
    CHASE,
    ATTACK,
    RETURN_HOME
}
