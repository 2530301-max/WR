package com.whatremain.javafx.iso;

/**
 * Pure-Java fixed-timestep accumulator clock ({@code FIXED_DT = 1/60s}) with spiral-of-death protection
 * and sub-frame render interpolation {@code alpha}. Free of {@code javafx.*} dependencies.
 */
public final class FixedStepClock {

    public static final double FIXED_DT = 1.0 / 60.0;
    public static final double MAX_FRAME_DELTA = 0.25;
    public static final int MAX_STEPS_PER_FRAME = 5;

    public record StepResult(
            boolean initialPulse,
            int stepsToExecute,
            double fixedDt,
            double clampedFrameDeltaSeconds,
            double interpolationAlpha,
            boolean spiralClamped
    ) {
    }

    private long lastTimeNanos = -1L;
    private double accumulatorSeconds;

    public StepResult onPulse(long nowNanos) {
        if (lastTimeNanos < 0L) {
            lastTimeNanos = nowNanos;
            return new StepResult(true, 0, FIXED_DT, 0.0, 0.0, false);
        }

        double rawDeltaSeconds = (nowNanos - lastTimeNanos) * 1e-9;
        lastTimeNanos = nowNanos;
        double clampedDelta = Math.min(Math.max(rawDeltaSeconds, 0.0), MAX_FRAME_DELTA);
        accumulatorSeconds += clampedDelta;

        int steps = 0;
        while (accumulatorSeconds >= FIXED_DT && steps < MAX_STEPS_PER_FRAME) {
            accumulatorSeconds -= FIXED_DT;
            steps++;
        }

        boolean spiralClamped = false;
        if (steps == MAX_STEPS_PER_FRAME && accumulatorSeconds >= FIXED_DT) {
            accumulatorSeconds = 0.0;
            spiralClamped = true;
        }

        double alpha = accumulatorSeconds / FIXED_DT;
        return new StepResult(false, steps, FIXED_DT, clampedDelta, alpha, spiralClamped);
    }

    public void reset() {
        lastTimeNanos = -1L;
        accumulatorSeconds = 0.0;
    }
}
