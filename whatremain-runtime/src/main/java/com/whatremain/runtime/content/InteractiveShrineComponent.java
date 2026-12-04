package com.whatremain.runtime.content;

import com.whatremain.kernel.ecs.Component;

import java.util.Objects;

/**
 * Single-use interactive shrine granting permanent stat power-ups or full purification.
 */
public final class InteractiveShrineComponent implements Component {

    public enum BlessingKind {
        VITALITY,
        MIGHT,
        PURITY
    }

    private final BlessingKind blessingKind;
    private final int magnitude;
    private boolean consumed;

    public InteractiveShrineComponent(BlessingKind blessingKind, int magnitude) {
        this.blessingKind = Objects.requireNonNull(blessingKind, "blessingKind");
        this.magnitude = Math.max(1, magnitude);
    }

    public BlessingKind blessingKind() {
        return blessingKind;
    }

    public int magnitude() {
        return magnitude;
    }

    public boolean consumed() {
        return consumed;
    }

    public void markConsumed() {
        this.consumed = true;
    }
}
