package com.whatremain.combat.component;

import com.whatremain.kernel.ecs.Component;
import com.whatremain.kernel.ecs.EntityId;

import java.util.Objects;

/**
 * Tracks active combat/interaction posture, animation state duration, and queued target entity.
 */
public final class CombatActionComponent implements Component {

    private CombatPosture posture = CombatPosture.IDLE;
    private double postureTimerSeconds;
    private EntityId desiredAttackTarget;
    private EntityId desiredInteractTarget;

    public CombatPosture posture() {
        return posture;
    }

    public void setPosture(CombatPosture posture, double holdSeconds) {
        this.posture = Objects.requireNonNull(posture, "posture");
        this.postureTimerSeconds = Math.max(0.0, holdSeconds);
    }

    public double postureTimerSeconds() {
        return postureTimerSeconds;
    }

    public void tickTimer(double deltaSeconds) {
        if (posture == CombatPosture.DEAD) {
            return;
        }
        if (postureTimerSeconds > 0.0) {
            postureTimerSeconds = Math.max(0.0, postureTimerSeconds - deltaSeconds);
            if (postureTimerSeconds == 0.0 && (posture == CombatPosture.ATTACKING || posture == CombatPosture.INTERACTING)) {
                posture = CombatPosture.IDLE;
            }
        }
    }

    public EntityId desiredAttackTarget() {
        return desiredAttackTarget;
    }

    public void setDesiredAttackTarget(EntityId target) {
        this.desiredAttackTarget = target;
        if (target != null) {
            this.desiredInteractTarget = null;
        }
    }

    public EntityId desiredInteractTarget() {
        return desiredInteractTarget;
    }

    public void setDesiredInteractTarget(EntityId target) {
        this.desiredInteractTarget = target;
        if (target != null) {
            this.desiredAttackTarget = null;
        }
    }

    public void clearTargets() {
        this.desiredAttackTarget = null;
        this.desiredInteractTarget = null;
    }
}
