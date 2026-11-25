package com.whatremain.javafx;

import com.whatremain.javafx.iso.FixedStepClock;
import com.whatremain.kernel.event.GameEvent;
import com.whatremain.runtime.GameSession;
import com.whatremain.runtime.snapshot.WorldSnapshot;
import javafx.animation.AnimationTimer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Fixed-timestep accumulator loop built on {@link AnimationTimer} and {@link FixedStepClock}.
 *
 * <p>Advances {@link GameSession#tick(double)} in deterministic {@code FIXED_DT = 1/60s} increments with
 * spiral-of-death clamping and passes {@code (previousSnapshot, currentSnapshot, alpha, frameDelta, events)}
 * to the presentation layer on every JavaFX render pulse.
 */
public final class FixedStepGameLoop extends AnimationTimer {

    public static final double FIXED_DT = FixedStepClock.FIXED_DT;
    public static final double MAX_FRAME_DELTA = FixedStepClock.MAX_FRAME_DELTA;
    public static final int MAX_STEPS_PER_FRAME = FixedStepClock.MAX_STEPS_PER_FRAME;

    @FunctionalInterface
    public interface FrameConsumer {
        void onRenderFrame(
                WorldSnapshot previousSnapshot,
                WorldSnapshot currentSnapshot,
                double interpolationAlpha,
                double frameDeltaSeconds,
                List<GameEvent> drainedEvents);
    }

    private final GameSession session;
    private final Runnable preTickInputPoller;
    private final FrameConsumer frameConsumer;
    private final FixedStepClock clock = new FixedStepClock();

    private WorldSnapshot previousSnapshot;
    private WorldSnapshot currentSnapshot;

    public FixedStepGameLoop(
            GameSession session,
            Runnable preTickInputPoller,
            FrameConsumer frameConsumer) {
        this.session = Objects.requireNonNull(session, "session");
        this.preTickInputPoller = preTickInputPoller != null ? preTickInputPoller : () -> { };
        this.frameConsumer = Objects.requireNonNull(frameConsumer, "frameConsumer");
    }

    @Override
    public void handle(long nowNanos) {
        FixedStepClock.StepResult step = clock.onPulse(nowNanos);
        if (step.initialPulse()) {
            currentSnapshot = session.snapshot();
            previousSnapshot = currentSnapshot;
            frameConsumer.onRenderFrame(
                    previousSnapshot, currentSnapshot, 0.0, 0.0, session.drainEvents());
            return;
        }

        List<GameEvent> frameEvents = new ArrayList<>();
        for (int i = 0; i < step.stepsToExecute(); i++) {
            previousSnapshot = currentSnapshot;
            preTickInputPoller.run();
            session.tick(step.fixedDt());
            currentSnapshot = session.snapshot();
            frameEvents.addAll(session.drainEvents());
        }

        frameConsumer.onRenderFrame(
                previousSnapshot,
                currentSnapshot,
                step.interpolationAlpha(),
                step.clampedFrameDeltaSeconds(),
                frameEvents);
    }
}
