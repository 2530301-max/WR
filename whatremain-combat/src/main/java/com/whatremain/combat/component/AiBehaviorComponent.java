package com.whatremain.combat.component;

import com.whatremain.kernel.ecs.Component;
import com.whatremain.world.coord.GridCoord;

import java.util.Objects;

/**
 * Tactical AI configuration and runtime state for wasteland enemies.
 */
public final class AiBehaviorComponent implements Component {

    private AiState state = AiState.IDLE;
    private final double aggroRange;
    private final double leashRange;
    private final GridCoord homeTile;
    private double repathCooldownSeconds;

    public AiBehaviorComponent(double aggroRange, double leashRange, GridCoord homeTile) {
        this.aggroRange = Math.max(1.0, aggroRange);
        this.leashRange = Math.max(this.aggroRange, leashRange);
        this.homeTile = Objects.requireNonNull(homeTile, "homeTile");
    }

    public AiState state() {
        return state;
    }

    public void setState(AiState state) {
        this.state = Objects.requireNonNull(state, "state");
    }

    public double aggroRange() {
        return aggroRange;
    }

    public double leashRange() {
        return leashRange;
    }

    public GridCoord homeTile() {
        return homeTile;
    }

    public boolean canRepath() {
        return repathCooldownSeconds <= 1e-6;
    }

    public void triggerRepathCooldown(double seconds) {
        this.repathCooldownSeconds = Math.max(0.0, seconds);
    }

    public void tickCooldown(double deltaSeconds) {
        if (repathCooldownSeconds > 0.0) {
            repathCooldownSeconds = Math.max(0.0, repathCooldownSeconds - deltaSeconds);
        }
    }
}
